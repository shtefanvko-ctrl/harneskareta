//! Operator-only private LAN serving. No listener without preflight-signed envelope and approval.
use crate::{catalog_manifest::{Manifest,ManifestCheckpoint},catalog_snapshot::CatalogSnapshot,catalog_transport::{CatalogNode,CatalogServeError},
 device::DeviceIdentity,lan_trial::{ipv4,peer_id}};
use ed25519_dalek::Signature;
use rustix::{fs::{open,flock,FlockOperation,Mode,OFlags},process::geteuid};
use std::{fs::File,io::{self,Read,Write},net::SocketAddr,os::unix::fs::MetadataExt,path::Path,time::{Duration,Instant}};
const MAX_ENVELOPE:usize=2*8192+512;
const MAX_WINDOW:Duration=Duration::from_secs(600);
// A complete 543 MB catalog uses about 70 successful 127-chunk sessions.
// Retryable failures are independently capped; the absolute window never extends.
const MAX_RETRYABLE_FAILURES:usize=64;
const RETRY_PAUSE:Duration=Duration::from_millis(100);
#[derive(Default)]struct RetryBudget{failures:usize}
impl RetryBudget{
 fn record(&mut self,error:CatalogServeError)->io::Result<Duration>{
  match error{
   CatalogServeError::Idle=>Ok(Duration::ZERO),
   CatalogServeError::Fatal(e)=>Err(e),
   CatalogServeError::Retryable(e)=>{
    self.failures=self.failures.saturating_add(1);
    if self.failures>=MAX_RETRYABLE_FAILURES{return Err(io::Error::new(io::ErrorKind::ConnectionAborted,format!("catalog retry budget exhausted: {e}")));}
    Ok(RETRY_PAUSE)
   }
  }
 }
}
const CHECKPOINT:&str="catalog-serving-v1";
const LOCK:&str="catalog-serving-v1.lock";
const MAGIC:&[u8;8]=b"MCCAT1\0\0";
fn invalid()->io::Error{io::Error::new(io::ErrorKind::InvalidData,"invalid catalog operator state or envelope")}
fn denied()->io::Error{io::Error::new(io::ErrorKind::PermissionDenied,"catalog approval or generation changed")}
fn private(file:&File)->io::Result<()>{
 let m=file.metadata()?;
 if !m.is_file()||m.nlink()!=1||m.uid()!=geteuid().as_raw()||(m.mode()&0o7777)!=0o600{return Err(denied());}Ok(())
}
fn state_dir(path:&Path)->io::Result<File>{
 let d=File::from(open(path,OFlags::RDONLY|OFlags::DIRECTORY|OFlags::NOFOLLOW|OFlags::CLOEXEC,Mode::empty())?);
 let m=d.metadata()?;if m.uid()!=geteuid().as_raw()||(m.mode()&0o7777)!=0o700{return Err(denied());}Ok(d)
}
fn read_private(path:&Path,max:usize)->io::Result<Vec<u8>>{
 let file=File::from(open(path,OFlags::RDONLY|OFlags::NOFOLLOW|OFlags::NONBLOCK|OFlags::CLOEXEC,Mode::empty())?);
 private(&file)?;let m=file.metadata()?;
 let mut data=Vec::new();file.take((max+1) as u64).read_to_end(&mut data)?;
 if data.len()>max||m.len()!=data.len() as u64{return Err(invalid());}Ok(data)
}
fn approved(state:&Path)->io::Result<iroh::EndpointId>{
 let bytes=read_private(&state.join("lab-paired-peer"),64)?;
 if bytes.len()!=64{return Err(denied());}
 peer_id(std::str::from_utf8(&bytes).map_err(|_|denied())?)
}
fn decode_hex(s:&str,max:usize)->io::Result<Vec<u8>>{
 if s.is_empty()||s.len()%2!=0||s.len()>max*2||!s.bytes().all(|b|b.is_ascii_digit()||(b'a'..=b'f').contains(&b)){return Err(invalid());}
 (0..s.len()).step_by(2).map(|i|u8::from_str_radix(&s[i..i+2],16).map_err(|_|invalid())).collect()
}
fn envelope(path:&Path)->io::Result<([u8;32],Manifest,Signature)>{
 let raw=read_private(path,MAX_ENVELOPE)?;
 let data=std::str::from_utf8(&raw).map_err(|_|invalid())?;
 let mut lines=data.lines();
 let owner: [u8;32]=decode_hex(lines.next().and_then(|s|s.strip_prefix("owner=")).ok_or_else(invalid)?,32)?.try_into().map_err(|_|invalid())?;
 let raw=decode_hex(lines.next().and_then(|s|s.strip_prefix("manifest=")).ok_or_else(invalid)?,8192)?;
 let sig: [u8;64]=decode_hex(lines.next().and_then(|s|s.strip_prefix("signature=")).ok_or_else(invalid)?,64)?.try_into().map_err(|_|invalid())?;
 if lines.next().is_some(){return Err(invalid());}
 let manifest=Manifest::decode(&raw).ok_or_else(invalid)?;
 if manifest.generation()>i64::MAX as u64||manifest.encode()!=raw{return Err(invalid());}
 Ok((owner,manifest,Signature::from_bytes(&sig)))
}
fn encode(owner:&[u8;32],cp:ManifestCheckpoint)->Vec<u8>{
 let mut bytes=MAGIC.to_vec();bytes.extend_from_slice(owner);bytes.extend_from_slice(&cp.generation.to_be_bytes());bytes.extend_from_slice(&cp.digest);bytes
}
fn checkpoint(state:&Path,owner:&[u8;32])->io::Result<Option<ManifestCheckpoint>>{
 let bytes=match read_private(&state.join(CHECKPOINT),80){
  Ok(v)=>v,Err(e) if e.kind()==io::ErrorKind::NotFound=>return Ok(None),Err(e)=>return Err(e)
 };
 if bytes.len()!=80||&bytes[..8]!=MAGIC||&bytes[8..40]!=owner{return Err(invalid());}
 let generation=u64::from_be_bytes(bytes[40..48].try_into().map_err(|_|invalid())?);
 let digest=bytes[48..80].try_into().map_err(|_|invalid())?;
 if generation==0||generation>i64::MAX as u64||digest==[0;32]{return Err(invalid());}Ok(Some(ManifestCheckpoint{generation,digest}))
}
// Lock held for full bounded operator window; no concurrent publication of another generation.
fn lock_generation(state:&Path,owner:&[u8;32],next:ManifestCheckpoint)->io::Result<File>{
 if next.generation==0||next.generation>i64::MAX as u64||next.digest==[0;32]{return Err(invalid());}
 let dir=state_dir(state)?;
 let lock=File::from(open(state.join(LOCK),OFlags::CREATE|OFlags::RDWR|OFlags::NOFOLLOW|OFlags::NONBLOCK|OFlags::CLOEXEC,Mode::RUSR|Mode::WUSR)?);
 private(&lock)?;flock(&lock,FlockOperation::NonBlockingLockExclusive)?;
 let old=checkpoint(state,owner)?;
 if old.is_some_and(|x|next.generation<x.generation||(next.generation==x.generation&&next.digest!=x.digest)){return Err(denied());}
 if old!=Some(next){
  let mut tmp=tempfile::NamedTempFile::new_in(state)?;private(tmp.as_file())?;
  tmp.write_all(&encode(owner,next))?;tmp.as_file().sync_all()?;
  tmp.persist(state.join(CHECKPOINT)).map_err(|e|e.error)?;
 }
 // Retry durability even after interrupted sync; exact readback before opening listener.
 dir.sync_all()?;
 if checkpoint(state,owner)?!=Some(next){return Err(invalid());}
 Ok(lock)
}
pub struct CatalogServingReport{pub sessions:usize,pub requests:usize}
/// Operator assigns one immutable release and opens a bounded private LAN window.
/// Every connection is authenticated by existing pairing; no implicit keys, relay or arbitrary peer.
pub async fn serve_paired_window(state:&Path,root:&Path,bind:&str,signed_envelope:&Path,seconds:u64)->io::Result<CatalogServingReport>{
 serve_window_at(state,root,SocketAddr::V4(ipv4(bind)?),signed_envelope,seconds,|_|Ok(())).await
}
async fn serve_window_at<F>(state:&Path,root:&Path,address:SocketAddr,signed_envelope:&Path,seconds:u64,on_bound:F)->io::Result<CatalogServingReport>
where F:FnOnce(SocketAddr)->io::Result<()>{
 if seconds==0||Duration::from_secs(seconds)>MAX_WINDOW{return Err(invalid());}
 let identity=DeviceIdentity::load_existing(state)?;
 let peer=approved(state)?;
 let (owner,manifest,signature)=envelope(signed_envelope)?;
 if identity.public_key().as_bytes()!=&owner||peer.as_bytes()==&owner{return Err(denied());}
 let cp=manifest.checkpoint();
 // Verify complete signed content before making a durable publication checkpoint.
 let snapshot=CatalogSnapshot::open(root,manifest,&identity.public_key(),&signature,None)?;
 let _lock=lock_generation(state,&owner,cp)?;
 let guard=||->io::Result<()>{
   if approved(state)?!=peer||DeviceIdentity::load_existing(state)?.public_key().as_bytes()!=&owner||checkpoint(state,&owner)?!=Some(cp){return Err(denied());}
   Ok(())
 };
 guard()?;
 let mut node=CatalogNode::bind(&identity,address,vec![peer],None).await?;
 let bound=node.sockets().into_iter().next();
 if let Err(e)=bound.ok_or_else(invalid).and_then(on_bound){node.close().await;return Err(e);}
 let end=Instant::now()+Duration::from_secs(seconds);
 let mut report=CatalogServingReport{sessions:0,requests:0};
 let mut retries=RetryBudget::default();
 let result=loop{
  if let Err(e)=guard(){break Err(e);}
  if Instant::now()>=end{break Ok(report);}
  let budget=end.saturating_duration_since(Instant::now());
  // Explicitly close endpoint if approval is removed while waiting on a connection
  // or a stream; per-response guard independently prevents new bytes after revocation.
  let monitor=async{loop{tokio::time::sleep(Duration::from_millis(250)).await;if let Err(e)=guard(){return e;}}};
  let served=tokio::select!{
    r=tokio::time::timeout(budget,node.serve_snapshot_classified(&snapshot,&signature,&guard))=>r,
    e=monitor=>{break Err(e);}
  };
  match served{
   Ok(Ok(n))=>{report.sessions+=1;report.requests+=n;}
   Ok(Err(e))=>{
    // Fatal errors stop immediately; idle does not spend a peer-failure slot.
    let delay=match retries.record(e){Ok(d)=>d,Err(e)=>break Err(e)};
    if let Err(e)=guard(){break Err(e);}
    if !delay.is_zero(){tokio::time::sleep(delay.min(end.saturating_duration_since(Instant::now()))).await;}
   }
   Err(_)=>break Ok(report),
  }
 };
 node.close().await;result
}
#[cfg(test)]
mod tests{
 use super::*;use std::{fs,os::unix::fs::PermissionsExt};
 #[test]fn retry_budget_is_bounded_and_idle_free(){
  let mut b=RetryBudget::default();
  let peer=||CatalogServeError::Retryable(io::Error::new(io::ErrorKind::ConnectionReset,"peer disconnected"));
  for _ in 0..MAX_RETRYABLE_FAILURES-1{
   assert_eq!(b.record(CatalogServeError::Idle).unwrap(),Duration::ZERO);
   assert_eq!(b.record(peer()).unwrap(),RETRY_PAUSE);
  }
  assert_eq!(b.failures,MAX_RETRYABLE_FAILURES-1);
  let e=b.record(peer()).unwrap_err();assert_eq!(e.kind(),io::ErrorKind::ConnectionAborted);
  let mut fresh=RetryBudget::default();
  assert_eq!(fresh.record(CatalogServeError::Fatal(denied())).unwrap_err().kind(),io::ErrorKind::PermissionDenied);
  assert_eq!(fresh.failures,0);
 }
 fn cp(g:u64,d:u8)->ManifestCheckpoint{ManifestCheckpoint{generation:g,digest:[d;32]}}
 #[test]fn checkpoint_monotonic_and_window_lock(){
  let dir=tempfile::tempdir().unwrap();fs::set_permissions(dir.path(),fs::Permissions::from_mode(0o700)).unwrap();
  let owner=[7;32];let first=lock_generation(dir.path(),&owner,cp(4,1)).unwrap();
  assert_eq!(checkpoint(dir.path(),&owner).unwrap(),Some(cp(4,1)));
  assert!(lock_generation(dir.path(),&owner,cp(5,2)).is_err());drop(first);
  assert!(lock_generation(dir.path(),&owner,cp(3,1)).is_err());
  assert!(lock_generation(dir.path(),&owner,cp(4,2)).is_err());
  assert!(lock_generation(dir.path(),&[8;32],cp(5,2)).is_err());
  drop(lock_generation(dir.path(),&owner,cp(4,1)).unwrap());
  drop(lock_generation(dir.path(),&owner,cp(5,2)).unwrap());
  assert_eq!(checkpoint(dir.path(),&owner).unwrap(),Some(cp(5,2)));
  fs::write(dir.path().join(CHECKPOINT),b"bad").unwrap();
  assert!(lock_generation(dir.path(),&owner,cp(6,3)).is_err());
 }
 #[test]fn peer_and_envelope_require_existing_protected_files(){
  let dir=tempfile::tempdir().unwrap();fs::set_permissions(dir.path(),fs::Permissions::from_mode(0o700)).unwrap();
  let state=dir.path();assert!(approved(state).is_err());
  let id=DeviceIdentity::load_or_create(state).unwrap();
  let peer=state.join("lab-paired-peer");let text=id.public_key().as_bytes().iter().map(|b|format!("{b:02x}")).collect::<Vec<_>>().join("");
  fs::write(&peer,text).unwrap();fs::set_permissions(&peer,fs::Permissions::from_mode(0o600)).unwrap();
  assert_eq!(approved(state).unwrap().as_bytes(),id.public_key().as_bytes());
  fs::set_permissions(&peer,fs::Permissions::from_mode(0o644)).unwrap();assert!(approved(state).is_err());
  fs::remove_file(&peer).unwrap();assert!(approved(state).is_err());
  assert!(envelope(&state.join("absent")).is_err());
 }
 #[tokio::test]async fn paired_operator_window_revocation_and_checkpoint(){
  use crate::{catalog_source::{CatalogSource,DATASET_IDS,COMPANIONS},catalog_chunk::ChunkRequest};
  use iroh::{EndpointAddr,EndpointId};
  let dir=tempfile::tempdir().unwrap();let state=dir.path().join("owner");let phone=dir.path().join("phone");
  let owner=DeviceIdentity::load_or_create(&state).unwrap();let peer=DeviceIdentity::load_or_create(&phone).unwrap();
  let owner_key=owner.public_key();let owner_id=EndpointId::from_bytes(owner_key.as_bytes()).unwrap();
  let peer_id=EndpointId::from_bytes(peer.public_key().as_bytes()).unwrap();
  let hex=|b:&[u8]|b.iter().map(|x|format!("{x:02x}")).collect::<Vec<_>>().join("");
  let paired=state.join("lab-paired-peer");
  // Fixture for the exact private pairing record written by the existing pairing code.
  fs::write(&paired,hex(peer_id.as_bytes())).unwrap();fs::set_permissions(&paired,fs::Permissions::from_mode(0o600)).unwrap();
  let root=dir.path().join("catalog");fs::create_dir(&root).unwrap();
  for id in DATASET_IDS{let db=rusqlite::Connection::open(root.join(format!("{id}.sqlite"))).unwrap();db.execute("CREATE TABLE fixture(v INTEGER)",[]).unwrap();}
  for (_,name,_) in COMPANIONS{fs::write(root.join(name),b"fixture").unwrap();}
  let m=CatalogSource::open(&root).unwrap().manifest(2).unwrap();let sig=owner.sign_catalog_manifest(&m);
  let path=dir.path().join("public-envelope");
  fs::write(&path,format!("owner={}\nmanifest={}\nsignature={}\n",hex(owner_key.as_bytes()),hex(&m.encode()),hex(&sig.to_bytes()))).unwrap();
  fs::set_permissions(&path,fs::Permissions::from_mode(0o600)).unwrap();
  // A public wrapper does not accept loopback or a public address.
  assert!(serve_paired_window(&state,&root,"127.0.0.1:9933",&path,1).await.is_err());
  assert!(serve_paired_window(&state,&root,"8.8.8.8:9933",&path,1).await.is_err());
  assert!(checkpoint(&state,owner_key.as_bytes()).unwrap().is_none());
  let (tx,rx)=tokio::sync::oneshot::channel();
  let serve=serve_window_at(&state,&root,"127.0.0.1:0".parse().unwrap(),&path,60,move|addr|tx.send(addr).map_err(|_|invalid()));
  let mut client=CatalogNode::bind(&peer,"127.0.0.1:0".parse().unwrap(),vec![owner_id],None).await.unwrap();
  let read=async{
   let addr=rx.await.unwrap();
   let route=EndpointAddr::new(owner_id).with_ip_addr(addr);
   let stranger=DeviceIdentity::load_or_create(&dir.path().join("stranger")).unwrap();
   let mut stranger_node=CatalogNode::bind(&stranger,"127.0.0.1:0".parse().unwrap(),vec![owner_id],None).await.unwrap();
   if let Ok(mut s)=stranger_node.connect(route.clone(),owner_key).await {assert!(s.manifest(None).await.is_err());}
   stranger_node.close().await;
   let mut interrupted=client.connect(route.clone(),owner_key).await.unwrap();
   assert_eq!(interrupted.manifest(None).await.unwrap().0,m);
   interrupted.abort_for_test();
   let mut session=client.connect(route,owner_key).await.unwrap();
   let(received,_)=session.manifest(None).await.unwrap();assert_eq!(received,m);
   let e=m.entries().iter().find(|e|e.id()=="kareta-offline-seed").unwrap();
   assert_eq!(session.chunk(&ChunkRequest::new(2,e,0,7).unwrap()).await.unwrap().as_slice(),b"fixture");
   fs::remove_file(&paired).unwrap();
   assert!(session.chunk(&ChunkRequest::new(2,e,0,1).unwrap()).await.is_err());
   session.close();
  };
  let(result,())=tokio::join!(serve,read);assert!(result.is_err());client.close().await;
  assert_eq!(checkpoint(&state,owner_key.as_bytes()).unwrap(),Some(m.checkpoint()));
 }

}
