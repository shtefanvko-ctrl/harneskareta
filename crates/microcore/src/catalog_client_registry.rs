//! H3B candidate, in microcore on Android/Linux. No automatic activation.
//! One process-global session; native binding proof supplied by narrow JNI bridge.
//! Caller must be the dedicated :catalog process; approved catalog route must be
//! separately authenticated, not inferred from the existing pairing port.
use crate::{catalog_chunk::ChunkRequest,catalog_manifest::{Manifest,ManifestCheckpoint},
 catalog_transport::{CatalogNode,CatalogSession},device::DeviceIdentity,lan_trial::{ipv4,peer_id}};
use ed25519_dalek::VerifyingKey;
use iroh::EndpointAddr;
use std::{io,net::{Ipv4Addr,SocketAddrV4},path::{Path,PathBuf},
 sync::{Mutex,OnceLock,atomic::{AtomicU64,Ordering}},time::Duration,future::Future};
const WAIT:Duration=Duration::from_secs(12);
const CHECK:Duration=Duration::from_millis(100);
type Bound=fn(u64)->bool;
fn denied()->io::Error{io::Error::new(io::ErrorKind::PermissionDenied,"catalog client lease refused")}
fn unavailable()->io::Error{io::Error::other("catalog client session unavailable")}
fn hex(b:&[u8])->String{b.iter().map(|v|format!("{v:02x}")).collect::<Vec<_>>().join("")}
fn hex32(s:&str)->io::Result<[u8;32]>{
 if s.len()!=64||!s.bytes().all(|b|b.is_ascii_digit()||(b'a'..=b'f').contains(&b)){return Err(denied());}
 let mut out=[0;32];for (i,v) in out.iter_mut().enumerate(){*v=u8::from_str_radix(&s[2*i..2*i+2],16).map_err(|_|denied())?;}
 if out==[0;32]{return Err(denied());}Ok(out)
}
#[derive(Default)]
struct Control{word:AtomicU64}
impl Control{
 fn start(&self,h:u64){self.word.store(h<<1,Ordering::SeqCst);}
 fn authorized(&self,h:u64)->bool{h>0&&self.word.load(Ordering::SeqCst)==h<<1}
 fn cancel(&self,h:u64)->bool{h>0&&h<=i64::MAX as u64/2&&self.word.compare_exchange(h<<1,(h<<1)|1,Ordering::SeqCst,Ordering::SeqCst).is_ok()}
 fn clear(&self){self.word.store(0,Ordering::SeqCst);}
}
static CONTROL:Control=Control{word:AtomicU64::new(0)};
// Attempt ticket exists before Java binds the network, independent of the
// session handle. A cancelled ticket is never reactivated; stale callbacks
// cannot cancel a newer one. No registry mutex on the callback path.
struct Attempts{issued:AtomicU64,cancelled:AtomicU64,started:AtomicU64}
impl Attempts{
 const fn new()->Self{Self{issued:AtomicU64::new(0),cancelled:AtomicU64::new(0),started:AtomicU64::new(0)}}
 fn reserve(&self)->io::Result<u64>{
  self.issued.fetch_update(Ordering::SeqCst,Ordering::SeqCst,|i|i.checked_add(1).filter(|n|*n<=i64::MAX as u64))
   .map(|old|old+1).map_err(|_|denied())
 }
 fn current(&self,t:u64)->bool{t>0&&self.issued.load(Ordering::SeqCst)==t&&self.cancelled.load(Ordering::SeqCst)<t&&self.issued.load(Ordering::SeqCst)==t}
 // An attempt can enter open exactly once, even if opening failed or the
 // prior socket was confirmed closed. Never reset the monotonic watermark.
 fn begin(&self,t:u64)->bool{
  if !self.current(t){return false;}
  self.started.fetch_update(Ordering::SeqCst,Ordering::SeqCst,|old|(old<t).then_some(t)).is_ok()&&self.current(t)
 }
 fn cancel(&self,t:u64)->bool{
  if t==0||self.issued.load(Ordering::SeqCst)!=t{return false;}
  self.cancelled.fetch_max(t,Ordering::SeqCst)<t
 }
}
static ATTEMPTS:Attempts=Attempts::new();
pub fn reserve_attempt()->io::Result<u64>{ATTEMPTS.reserve()}
pub fn cancel_attempt(t:u64)->bool{ATTEMPTS.cancel(t)}
struct Lease{attempt:u64,handle:u64,net:u64,state:PathBuf,owner:String,route:String,approval:[u8;32],bound:Bound}
impl Lease {
 fn check(&self)->io::Result<()>{
  if !ATTEMPTS.current(self.attempt)||!CONTROL.authorized(self.handle)||self.net==0||!(self.bound)(self.net){return Err(denied());}
  if crate::catalog_route_authority::approved(&self.state,&self.owner,&self.route)?!=self.approval||!ATTEMPTS.current(self.attempt)||!CONTROL.authorized(self.handle){return Err(denied());}Ok(())
 }
}
async fn monitor(lease:&Lease)->io::Result<()>{loop{tokio::time::sleep(CHECK).await;lease.check()?;}}
async fn guarded<T>(lease:&Lease,f:impl Future<Output=io::Result<T>>)->io::Result<T>{
 lease.check()?;
 let v=tokio::select!{
  x=tokio::time::timeout(WAIT,f)=>x.map_err(io::Error::from)??,
  m=monitor(lease)=>{m?;return Err(denied());}
 };
 lease.check()?;Ok(v)
}
struct Active{lease:Lease,runtime:tokio::runtime::Runtime,node:CatalogNode,session:CatalogSession,
 prior:Option<ManifestCheckpoint>,manifest:Option<Manifest>}
enum Slot {Idle,Poisoned,Active(Active)}
struct Registry{slot:Slot,next:u64}
static REGISTRY:OnceLock<Mutex<Registry>>=OnceLock::new();
fn registry()->&'static Mutex<Registry>{REGISTRY.get_or_init(||Mutex::new(Registry{slot:Slot::Idle,next:1}))}
fn local_addr(text:&str)->io::Result<Ipv4Addr>{
 let a:Ipv4Addr=text.parse().map_err(|_|denied())?;
 if !a.is_private()||a.octets()[3]==255||a.to_string()!=text{return Err(denied());}Ok(a)
}
pub fn open_session(attempt:u64,state:&Path,owner:&str,route:&str,local:&str,net:u64,prior_gen:i64,prior_digest:&str,expected_approval:&str,bound:Bound)->io::Result<u64>{
 if !ATTEMPTS.begin(attempt){return Err(denied());}
 let mut r=registry().lock().map_err(|_|unavailable())?;
 if !ATTEMPTS.current(attempt)||!matches!(r.slot,Slot::Idle)||r.next>i64::MAX as u64/2||net==0||!bound(net){return Err(denied());}
 let key=VerifyingKey::from_bytes(&hex32(owner)?).map_err(|_|denied())?;
 let peer=peer_id(owner)?;let addr=ipv4(route)?;
 if addr.to_string()!=route{return Err(denied());}
 let local=local_addr(local)?;if local==*addr.ip(){return Err(denied());}
 let approval=crate::catalog_route_authority::approved(state,owner,route)?;
 if approval!=hex32(expected_approval)?{return Err(denied());}
 let device=DeviceIdentity::load_existing(state)?;if device.public_key()==key{return Err(denied());}
 let prior=if prior_gen==0&&prior_digest.is_empty(){None}else if prior_gen>0{Some(ManifestCheckpoint{generation:prior_gen as u64,digest:hex32(prior_digest)?})}else{return Err(denied());};
 let runtime=tokio::runtime::Builder::new_current_thread().enable_all().build()?;
 if !ATTEMPTS.current(attempt){return Err(denied());}
 let handle=r.next;r.next+=1;r.slot=Slot::Poisoned;CONTROL.start(handle);
 let lease=Lease{attempt,handle,net,state:state.to_path_buf(),owner:owner.into(),route:route.into(),approval,bound};
 // Ambiguous open stays poisoned; no new endpoint or unbind. Explicit close
 // is attempted if the endpoint exists and a later connect/guard fails.
 let mut node=match runtime.block_on(guarded(&lease,CatalogNode::bind(&device,SocketAddrV4::new(local,0).into(),vec![peer],None))){
  Ok(n)=>n,Err(e)=>{CONTROL.clear();return Err(e);}
 };
 let sockets=node.sockets();
 if sockets.is_empty()||sockets.iter().any(|s|!matches!(s,std::net::SocketAddr::V4(v) if *v.ip()==local&&v.port()!=0)){
  let _=runtime.block_on(async{tokio::time::timeout(WAIT,node.close()).await});CONTROL.clear();return Err(denied());
 }
 let endpoint=EndpointAddr::new(peer).with_ip_addr(addr.into());
 let session=match runtime.block_on(guarded(&lease,node.connect(endpoint,key))){
  Ok(s)=>s,Err(e)=>{let _=runtime.block_on(async{tokio::time::timeout(WAIT,node.close()).await});CONTROL.clear();return Err(e);}
 };
 r.slot=Slot::Active(Active{lease,runtime,node,session,prior,manifest:None});
 Ok(handle)
}
fn active(r:&mut Registry,h:u64)->io::Result<&mut Active>{
 match &mut r.slot{Slot::Active(a) if a.lease.handle==h=>Ok(a),_=>Err(unavailable())}
}
pub fn manifest(h:u64)->io::Result<Vec<u8>>{
 let mut r=registry().lock().map_err(|_|unavailable())?;
 let a=active(&mut r,h)?;if a.manifest.is_some(){return Err(denied());}
 let (m,sig)=a.runtime.block_on(guarded(&a.lease,a.session.manifest(a.prior)))?;
 let bytes=m.encode();let sig_bytes=sig.to_bytes();
 let (pg,pd)=a.prior.map(|p|(p.generation as i64,hex(&p.digest))).unwrap_or((0,String::new()));
 if crate::catalog_verify_wire::verify_receipt(&bytes,&sig_bytes,&a.lease.owner,pg,&pd).is_none(){return Err(denied());}
 let mut out=(bytes.len() as u32).to_be_bytes().to_vec();out.extend_from_slice(&bytes);out.extend_from_slice(&sig_bytes);
 a.manifest=Some(m);Ok(out)
}
pub fn chunk(h:u64,generation:u64,id:&str,digest:&str,offset:u64,length:u32)->io::Result<Vec<u8>>{
 let mut r=registry().lock().map_err(|_|unavailable())?;let a=active(&mut r,h)?;
 let m=a.manifest.as_ref().ok_or_else(denied)?;if m.generation()!=generation{return Err(denied());}
 let e=m.entries().iter().find(|e|e.id()==id).ok_or_else(denied)?;
 if e.digest()!=hex32(digest)?{return Err(denied());}
 let request=ChunkRequest::new(generation,e,offset,length).ok_or_else(denied)?;
 a.runtime.block_on(guarded(&a.lease,a.session.chunk(&request)))
}
/// Nonblocking cancellation request, stale handle cannot cancel a new one.
pub fn cancel(h:u64)->bool{CONTROL.cancel(h)}
/// Close after cancellation/loss is allowed; true only when endpoint close awaited.
pub fn close(h:u64)->io::Result<()>{
 let mut r=registry().lock().map_err(|_|unavailable())?;active(&mut r,h)?;
 let Slot::Active(a)=std::mem::replace(&mut r.slot,Slot::Poisoned)else{return Err(unavailable())};
 CONTROL.clear();a.session.close();
 a.runtime.block_on(async{tokio::time::timeout(WAIT,a.node.close()).await}).map_err(io::Error::from)?;
 drop(a.runtime);r.slot=Slot::Idle;Ok(())
}
#[cfg(test)]
mod tests{
 use super::*;
 #[test]fn cancel_is_bound_to_exact_handle(){
  let c=Control::default();c.start(1);assert!(c.authorized(1));assert!(c.cancel(1));assert!(!c.authorized(1));
  c.start(2);assert!(!c.cancel(1));assert!(c.authorized(2));assert!(c.cancel(2));
  c.clear();assert!(!c.authorized(2));assert!(!c.cancel(0));
 }
 #[test]fn precancel_and_stale_ticket(){
  let a=Attempts::new();let first=a.reserve().unwrap();
  assert!(a.current(first));assert!(a.begin(first));assert!(!a.begin(first));assert!(a.cancel(first));assert!(!a.current(first));
  let second=a.reserve().unwrap();assert!(a.current(second));assert!(!a.cancel(first));
  assert!(!a.cancel(second+1));assert!(a.current(second));
  std::thread::scope(|scope|{
   let (tx,rx)=std::sync::mpsc::channel();
   let snapshot=&a;let t=scope.spawn(move||{rx.recv().unwrap();assert!(!snapshot.current(second));});
   assert!(a.cancel(second));tx.send(()).unwrap();t.join().unwrap();
  });
  let next=a.reserve().unwrap();assert!(a.current(next));assert!(a.begin(next));assert!(!a.begin(next));assert!(!a.cancel(second));
 }
 #[test]fn strict_private_route_and_digest(){
  assert!(local_addr("192.168.1.11").is_ok());assert!(local_addr("8.8.8.8").is_err());
  assert!(local_addr("127.0.0.1").is_err());assert!(local_addr("192.168.01.1").is_err());
  assert!(hex32(&"ab".repeat(32)).is_ok());assert!(hex32(&"0".repeat(64)).is_err());
 }
}
