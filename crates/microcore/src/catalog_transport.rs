//! H2 staged bounded Iroh catalog session, not a production listener.
use crate::{catalog_chunk::{ChunkRequest,decode_response},catalog_manifest::{Manifest,ManifestCheckpoint},device::DeviceIdentity,transport::{failure,ProbeNode,RelayUrl,EXCHANGE_TIMEOUT}};
use ed25519_dalek::{Signature,VerifyingKey};
use iroh::{endpoint::{Connection,ConnectionError,VarInt},EndpointAddr,EndpointId};
use std::{io,net::SocketAddr,time::{Duration,Instant}};
use tokio::time::timeout;
#[cfg(target_os="linux")] use crate::{catalog_snapshot::CatalogSnapshot,transport::CatalogAcceptError};
pub(crate) const ALPN:&[u8]=b"microcore/catalog/1";
const MANIFEST_REQUEST:&[u8]=b"microcore:catalog-manifest-request:v1\0";
const MANIFEST_REPLY:&[u8]=b"microcore:catalog-signed:v1\0";
const MAX_WIRE:usize=8192;const MAX_REQUEST:usize=256;const MAX_REPLY:usize=66*1024;const SESSION_LIMIT:usize=128;
const SESSION_TIMEOUT:Duration=Duration::from_secs(120);
fn invalid()->io::Error{io::Error::new(io::ErrorKind::InvalidData,"invalid catalog exchange")}
fn encode_manifest(m:&Manifest,sig:&Signature)->io::Result<Vec<u8>>{
 let wire=m.encode();if wire.is_empty()||wire.len()>MAX_WIRE{return Err(invalid());}
 let mut out=MANIFEST_REPLY.to_vec();out.extend_from_slice(&(wire.len() as u16).to_be_bytes());out.extend_from_slice(&wire);out.extend_from_slice(&sig.to_bytes());Ok(out)
}
fn decode_manifest(raw:&[u8],owner:&VerifyingKey,previous:Option<ManifestCheckpoint>)->io::Result<(Manifest,Signature)>{
 let body=raw.strip_prefix(MANIFEST_REPLY).ok_or_else(invalid)?;if body.len()<66{return Err(invalid());}
 let n=u16::from_be_bytes(body[..2].try_into().map_err(|_|invalid())?) as usize;
 if n==0||n>MAX_WIRE||body.len()!=2+n+64{return Err(invalid());}
 let m=Manifest::decode(&body[2..2+n]).ok_or_else(invalid)?;
 let sig=Signature::from_bytes(body[2+n..].try_into().map_err(|_|invalid())?);
 if m.generation()>i64::MAX as u64||m.encode()!=body[2..2+n]||!m.verify_trusted(owner,&sig,previous){return Err(invalid());}Ok((m,sig))
}
// The retry decision belongs to the typed failure boundary, not the io::Error kind
// returned by business guards or the pinned source.
#[cfg(target_os="linux")]
pub(crate) enum CatalogServeError{Idle,Retryable(io::Error),Fatal(io::Error)}
#[cfg(target_os="linux")]
impl CatalogServeError{
 fn into_io(self)->io::Error{match self{Self::Idle=>io::Error::new(io::ErrorKind::TimedOut,"catalog listener idle"),Self::Retryable(e)|Self::Fatal(e)=>e}}
}
pub struct CatalogNode(ProbeNode);
pub struct CatalogSession{conn:Connection,owner:VerifyingKey,manifest:Option<Manifest>,remaining:usize,deadline:Instant,failed:bool}
impl CatalogNode{
 pub async fn bind(device:&DeviceIdentity,addr:SocketAddr,allowed:Vec<EndpointId>,relay:Option<RelayUrl>)->io::Result<Self>{
  Ok(Self(ProbeNode::bind_for(device,addr,allowed,relay,ALPN).await?))
 }
 pub fn id(&self)->EndpointId{self.0.id()}
 pub fn sockets(&self)->Vec<SocketAddr>{self.0.sockets()}
 pub async fn close(self){self.0.close().await;}
 pub async fn connect(&mut self,route:EndpointAddr,pinned:VerifyingKey)->io::Result<CatalogSession>{
  if route.id.as_bytes()!=pinned.as_bytes(){return Err(io::Error::new(io::ErrorKind::PermissionDenied,"catalog owner differs from route"));}
  let conn=self.0.connect_authorized(route,ALPN).await?;
  if conn.remote_id().as_bytes()!=pinned.as_bytes(){conn.close(1u32.into(),b"owner mismatch");return Err(invalid());}
  Ok(CatalogSession{conn,owner:pinned,manifest:None,remaining:SESSION_LIMIT-1,deadline:Instant::now()+SESSION_TIMEOUT,failed:false})
 }
 #[cfg(target_os="linux")]
 pub async fn serve_snapshot(&mut self,snapshot:&CatalogSnapshot,signature:&Signature)->io::Result<usize>{
  self.serve_snapshot_checked(snapshot,signature,||Ok(())).await
 }
 #[cfg(target_os="linux")]
 pub(crate) async fn serve_snapshot_checked<F>(&mut self,snapshot:&CatalogSnapshot,signature:&Signature,check:F)->io::Result<usize>
 where F:Fn()->io::Result<()> {
  self.serve_snapshot_classified(snapshot,signature,check).await.map_err(CatalogServeError::into_io)
 }
 #[cfg(target_os="linux")]
 pub(crate) async fn serve_snapshot_classified<F>(&mut self,snapshot:&CatalogSnapshot,signature:&Signature,check:F)->Result<usize,CatalogServeError>
 where F:Fn()->io::Result<()> {
  use CatalogServeError::{Fatal,Retryable};
  check().map_err(Fatal)?;snapshot.require_unchanged().map_err(Fatal)?;
  let owner=VerifyingKey::from_bytes(self.id().as_bytes()).map_err(|e|Fatal(failure(e)))?;
  if !snapshot.manifest().verify_trusted(&owner,signature,None){return Err(Fatal(invalid()));}
  let manifest_reply=encode_manifest(snapshot.manifest(),signature).map_err(Fatal)?;
  let conn=self.0.accept_catalog().await.map_err(|e|match e{
   CatalogAcceptError::Idle=>CatalogServeError::Idle,
   CatalogAcceptError::Peer(e)=>Retryable(e),
   CatalogAcceptError::Closed(e)=>Fatal(e),
  })?;
  let result=timeout(SESSION_TIMEOUT,async{
   let mut served=0;
   for i in 0..SESSION_LIMIT{
    check().map_err(Fatal)?;
    let (mut send,mut recv)=match timeout(EXCHANGE_TIMEOUT,conn.accept_bi()).await.map_err(|e|Retryable(e.into()))?{
      Ok(s)=>s,Err(ConnectionError::ApplicationClosed(c)) if served>0&&c.error_code==VarInt::from_u32(0)=>return Ok(served),
      Err(e)=>return Err(Retryable(failure(e))),
    };
    timeout(EXCHANGE_TIMEOUT,async{
      let req=recv.read_to_end(MAX_REQUEST).await.map_err(|e|Retryable(failure(e)))?;
      check().map_err(Fatal)?;snapshot.require_unchanged().map_err(Fatal)?;
      let answer=if i==0{if req!=MANIFEST_REQUEST{return Err(Retryable(invalid()));}manifest_reply.clone()}
      else{
       let request=ChunkRequest::decode(&req).ok_or_else(||Retryable(invalid()))?;
       if request.matching_entry(snapshot.manifest()).is_none(){return Err(Retryable(invalid()));}
       // Only a valid request reaches the pinned source. Source failure must
       // terminate the window, including metadata changes, missing assets or I/O.
       snapshot.read_chunk(&request).map_err(Fatal)?
      };
      if answer.len()>MAX_REPLY{return Err(Fatal(invalid()));}
      check().map_err(Fatal)?;snapshot.require_unchanged().map_err(Fatal)?;
      send.write_all(&answer).await.map_err(|e|Retryable(failure(e)))?;
      send.finish().map_err(|e|Retryable(failure(e)))?;Ok::<(),CatalogServeError>(())
    }).await.map_err(|e|Retryable(e.into()))??;served+=1;
   }
   match timeout(EXCHANGE_TIMEOUT,conn.closed()).await.map_err(|e|Retryable(e.into()))?{
    ConnectionError::ApplicationClosed(c) if c.error_code==VarInt::from_u32(0)=>Ok(served),e=>Err(Retryable(failure(e))),
   }
  }).await;
  match result{Ok(Ok(n))=>Ok(n),Ok(Err(e))=>{conn.close(2u32.into(),b"catalog refused");Err(e)},Err(e)=>{conn.close(2u32.into(),b"catalog timeout");Err(Retryable(e.into()))}}
 }
}
impl CatalogSession{
 async fn exchange(&mut self,req:&[u8])->io::Result<Vec<u8>>{
  if self.failed||req.is_empty()||req.len()>MAX_REQUEST{return Err(invalid());}
  let budget=self.deadline.saturating_duration_since(Instant::now()).min(EXCHANGE_TIMEOUT);
  if budget.is_zero(){self.failed=true;self.conn.close(2u32.into(),b"catalog timeout");return Err(invalid());}
  let result=timeout(budget,async{
   let (mut send,mut recv)=self.conn.open_bi().await.map_err(failure)?;
   send.write_all(req).await.map_err(failure)?;send.finish().map_err(failure)?;
   recv.read_to_end(MAX_REPLY).await.map_err(failure)
  }).await;
  match result{Ok(Ok(v))=>Ok(v),Ok(Err(e))=>{self.failed=true;self.conn.close(2u32.into(),b"catalog exchange failed");Err(e)},Err(e)=>{self.failed=true;self.conn.close(2u32.into(),b"catalog timeout");Err(e.into())}}
 }
 pub async fn manifest(&mut self,previous:Option<ManifestCheckpoint>)->io::Result<(Manifest,Signature)>{
  if self.manifest.is_some(){return Err(invalid());}
  let bytes=self.exchange(MANIFEST_REQUEST).await?;let (m,sig)=match decode_manifest(&bytes,&self.owner,previous){Ok(v)=>v,Err(e)=>{self.failed=true;self.conn.close(2u32.into(),b"catalog manifest refused");return Err(e);}};
  self.manifest=Some(m.clone());Ok((m,sig))
 }
 pub async fn chunk(&mut self,req:&ChunkRequest)->io::Result<Vec<u8>>{
  let m=self.manifest.as_ref().ok_or_else(invalid)?;
  if self.remaining==0||req.matching_entry(m).is_none(){return Err(invalid());}
  self.remaining-=1;let bytes=self.exchange(&req.encode()).await?;
  match decode_response(req,&bytes){Some(b)=>Ok(b.to_vec()),None=>{self.failed=true;self.conn.close(2u32.into(),b"catalog chunk refused");Err(invalid())}}
 }
 #[cfg(all(test,target_os="linux"))]
 pub(crate) fn abort_for_test(self){self.conn.close(9u32.into(),b"test interrupted session");}
 pub fn close(self){if !self.failed{self.conn.close(0u32.into(),b"catalog session closed");}}
}
#[cfg(all(test,target_os="linux"))]
mod tests{
 use super::*;use crate::{catalog_source::{CatalogSource,DATASET_IDS,COMPANIONS},Identity};use std::fs;use rusqlite::Connection;
 #[test]fn manifest_envelope_rejects_wrong_owner(){
  let e=crate::catalog_manifest::CatalogEntry::from_reader("table",1,&b"x"[..]).unwrap();let m=Manifest::new(1,vec![e.clone()]).unwrap();let newer=Manifest::new(2,vec![e]).unwrap();
  let id=Identity::generate();let mut raw=encode_manifest(&m,&m.sign(&id)).unwrap();
  assert!(decode_manifest(&raw,&id.public_key(),None).is_ok());assert!(decode_manifest(&raw,&Identity::generate().public_key(),None).is_err());
  assert!(decode_manifest(&raw,&id.public_key(),Some(newer.checkpoint())).is_err());raw.push(0);assert!(decode_manifest(&raw,&id.public_key(),None).is_err());
 }
 #[tokio::test]async fn authenticated_loopback_reads_manifest_and_multi_chunk(){
  let tmp=tempfile::tempdir().unwrap();let root=tmp.path().join("catalog");fs::create_dir(&root).unwrap();
  for id in DATASET_IDS{let db=Connection::open(root.join(format!("{id}.sqlite"))).unwrap();db.execute("CREATE TABLE fixture(v INTEGER)",[]).unwrap();}
  for (_,name,_) in COMPANIONS{fs::write(root.join(name),if name=="kareta-offline-seed.json"{vec![3;90000]}else{b"fixture".to_vec()}).unwrap();}
  let owner=DeviceIdentity::load_or_create(&tmp.path().join("owner")).unwrap();let phone=DeviceIdentity::load_or_create(&tmp.path().join("phone")).unwrap();
  let owner_key=owner.public_key();let m=CatalogSource::open(&root).unwrap().manifest(1).unwrap();let sig=owner.sign_catalog_manifest(&m);
  let snapshot=CatalogSnapshot::open(&root,m.clone(),&owner_key,&sig,None).unwrap();
  let oid=EndpointId::from_bytes(owner_key.as_bytes()).unwrap();let pid=EndpointId::from_bytes(phone.public_key().as_bytes()).unwrap();
  let mut server=CatalogNode::bind(&owner,"127.0.0.1:0".parse().unwrap(),vec![pid],None).await.unwrap();
  let mut client=CatalogNode::bind(&phone,"127.0.0.1:0".parse().unwrap(),vec![oid],None).await.unwrap();
  let route=EndpointAddr::new(server.id()).with_ip_addr(server.sockets()[0]);
  assert!(client.connect(route.clone(),Identity::generate().public_key()).await.is_err());
  let e=m.entries().iter().find(|e|e.id()=="kareta-offline-seed").unwrap();
  let serve=server.serve_snapshot(&snapshot,&sig);
  let read=async{let mut c=client.connect(route.clone(),owner_key).await.unwrap();let(received,_)=c.manifest(None).await.unwrap();assert_eq!(received,m);
   let b=c.chunk(&ChunkRequest::new(1,e,0,65536).unwrap()).await.unwrap();c.close();b};
  let(sent,mut data)=tokio::join!(serve,read);assert_eq!(sent.unwrap(),2);
  let serve=server.serve_snapshot(&snapshot,&sig);
  let read=async{let mut c=client.connect(route.clone(),owner_key).await.unwrap();let(received,_)=c.manifest(Some(m.checkpoint())).await.unwrap();assert_eq!(received,m);
   let b=c.chunk(&ChunkRequest::new(1,e,65536,24464).unwrap()).await.unwrap();c.close();b};
  let(sent,tail)=tokio::join!(serve,read);assert_eq!(sent.unwrap(),2);data.extend(tail);
  assert!(e.matches(data.as_slice()).unwrap());
  // Revocation between manifest and chunk prevents release in the same session.
  let allowed=std::sync::atomic::AtomicBool::new(true);
  use std::sync::atomic::Ordering;
  let serve=server.serve_snapshot_classified(&snapshot,&sig,||if allowed.load(Ordering::SeqCst){Ok(())}else{Err(io::Error::new(io::ErrorKind::PermissionDenied,"revoked"))});
  let read=async{let mut c=client.connect(route.clone(),owner_key).await.unwrap();c.manifest(Some(m.checkpoint())).await.unwrap();
   allowed.store(false,Ordering::SeqCst);assert!(c.chunk(&ChunkRequest::new(1,e,0,1).unwrap()).await.is_err());c.close();};
  let(sent,_)=tokio::join!(serve,read);assert!(matches!(sent,Err(CatalogServeError::Fatal(_))));
  // After the source changes, a fresh authorized connection can fetch only the signed descriptor, never changed bytes.
  fs::write(root.join("kareta-offline-seed.json"),vec![4;90000]).unwrap();
  let serve=server.serve_snapshot_classified(&snapshot,&sig,||Ok(()));
  let read=async{let mut c=client.connect(route,owner_key).await.unwrap();c.manifest(Some(m.checkpoint())).await.unwrap();
   assert!(c.chunk(&ChunkRequest::new(1,e,0,1).unwrap()).await.is_err());c.close();};
  let(sent,_)=tokio::join!(serve,read);assert!(matches!(sent,Err(CatalogServeError::Fatal(_))));client.close().await;server.close().await;
 }
}
