//! Explicit route authority, no sockets. Process restart discards live grant.
use crate::{device::DeviceIdentity,lan_trial::ipv4,verify};
use ed25519_dalek::{Signature,VerifyingKey};
use rand_core::{OsRng,RngCore};
use rustix::{fs::{open,OFlags,Mode},process::geteuid,time::{clock_gettime,ClockId}};
use std::{fs::File,io::{self,Read,Write},net::{Ipv4Addr,SocketAddrV4},os::unix::fs::MetadataExt,path::{Path,PathBuf},sync::{Mutex,OnceLock}};
const CHALLENGE:&[u8;8]=b"MCRCH1\0\0";
const GRANT:&[u8;8]=b"MCRGR1\0\0";
const REQUEST_BYTES:usize=104;
const SIGNED_BYTES:usize=112;
const ENVELOPE_BYTES:usize=176;
const MAX_SECONDS:u16=600;
const FILE:&str="catalog-approved-route-v1";
fn denied()->io::Error{io::Error::new(io::ErrorKind::PermissionDenied,"catalog route approval refused")}
fn clock()->io::Result<u64>{
 let t=clock_gettime(ClockId::Boottime);
 let sec=u64::try_from(t.tv_sec).map_err(|_|denied())?;
 let ns=u64::try_from(t.tv_nsec).map_err(|_|denied())?;
 if ns>=1_000_000_000{return Err(denied());}
 sec.checked_mul(1_000_000_000).and_then(|x|x.checked_add(ns)).ok_or_else(denied)
}
fn deadline(start:u64,seconds:u16)->io::Result<u64>{
 if seconds==0||seconds>MAX_SECONDS{return Err(denied());}
 start.checked_add(u64::from(seconds)*1_000_000_000).ok_or_else(denied)
}
fn valid_at(start:u64,end:u64,now:u64)->bool{now>=start&&now<end}
fn key(raw:&[u8])->io::Result<VerifyingKey>{
 let a:[u8;32]=raw.try_into().map_err(|_|denied())?;
 if a==[0;32]{return Err(denied());}VerifyingKey::from_bytes(&a).map_err(|_|denied())
}
fn hex(b:&[u8])->String{b.iter().map(|x|format!("{x:02x}")).collect()}
fn read_private(path:&Path,max:usize)->io::Result<Vec<u8>>{
 let f=File::from(open(path,OFlags::RDONLY|OFlags::NOFOLLOW|OFlags::NONBLOCK|OFlags::CLOEXEC,Mode::empty())?);
 let m=f.metadata()?;if !m.is_file()||m.nlink()!=1||m.uid()!=geteuid().as_raw()||(m.mode()&0o7777)!=0o600||m.len()>max as u64{return Err(denied());}
 let mut b=Vec::new();f.take((max+1) as u64).read_to_end(&mut b)?;if b.len() as u64!=m.len(){return Err(denied());}Ok(b)
}
fn pair_pin(state:&Path,owner:&VerifyingKey)->io::Result<()>{
 let p=state.parent().ok_or_else(denied)?;
 let text=String::from_utf8(read_private(&p.join("catalog-paired-owner-v1"),255)?).map_err(|_|denied())?;
 let (o,old)=text.split_once('\n').ok_or_else(denied)?;
 if o!=hex(owner.as_bytes())||old.contains('\n')||ipv4(old).map(|a|a.to_string()!=old).unwrap_or(true){return Err(denied());}Ok(())
}
fn protected_dir(state:&Path)->io::Result<File>{
 let f=File::from(open(state,OFlags::RDONLY|OFlags::DIRECTORY|OFlags::NOFOLLOW|OFlags::CLOEXEC,Mode::empty())?);
 let m=f.metadata()?;if m.uid()!=geteuid().as_raw()||(m.mode()&0o7777)!=0o700{return Err(denied());}Ok(f)
}
fn request_parts(wire:&[u8])->io::Result<(VerifyingKey,VerifyingKey,[u8;32])>{
 if wire.len()!=REQUEST_BYTES||&wire[..8]!=CHALLENGE{return Err(denied());}
 let owner=key(&wire[8..40])?;let peer=key(&wire[40..72])?;
 let nonce:[u8;32]=wire[72..104].try_into().map_err(|_|denied())?;
 if owner==peer||nonce==[0;32]{return Err(denied());}Ok((owner,peer,nonce))
}
fn grant_parts(wire:&[u8])->io::Result<(VerifyingKey,VerifyingKey,[u8;32],SocketAddrV4,u16)>{
 if wire.len()!=SIGNED_BYTES||&wire[..8]!=GRANT{return Err(denied());}
 let owner=key(&wire[8..40])?;let peer=key(&wire[40..72])?;
 let nonce:[u8;32]=wire[72..104].try_into().map_err(|_|denied())?;
 let ip=Ipv4Addr::new(wire[104],wire[105],wire[106],wire[107]);let port=u16::from_be_bytes(wire[108..110].try_into().map_err(|_|denied())?);
 let ttl=u16::from_be_bytes(wire[110..112].try_into().map_err(|_|denied())?);
 let addr=ipv4(&SocketAddrV4::new(ip,port).to_string())?;
 if owner==peer||nonce==[0;32]||ttl==0||ttl>MAX_SECONDS{return Err(denied());}Ok((owner,peer,nonce,addr,ttl))
}
struct Pending{state:PathBuf,wire:Vec<u8>,started:u64}
struct Approved{state:PathBuf,wire:Vec<u8>,started:u64,end:u64}
#[derive(Default)]
struct Authority{pending:Option<Pending>,approved:Option<Approved>}
static AUTHORITY:OnceLock<Mutex<Authority>>=OnceLock::new();
fn auth()->&'static Mutex<Authority>{AUTHORITY.get_or_init(||Mutex::new(Authority::default()))}
/// Only dedicated process, explicit local challenge; no socket or new key.
pub fn challenge(state:&Path,owner_hex:&str)->io::Result<Vec<u8>>{
 // A new explicit challenge retires every previous grant even if setup fails.
 let mut a=auth().lock().map_err(|_|denied())?;a.pending=None;a.approved=None;
 protected_dir(state)?;let device=DeviceIdentity::load_existing(state)?;
 let owner=crate::lan_trial::peer_id(owner_hex)?;let owner=key(owner.as_bytes())?;
 if hex(owner.as_bytes())!=owner_hex{return Err(denied());}pair_pin(state,&owner)?;
 let peer=device.public_key();if peer==owner{return Err(denied());}
 let mut nonce=[0;32];OsRng.try_fill_bytes(&mut nonce).map_err(|_|denied())?;if nonce==[0;32]{return Err(denied());}
 let mut wire=CHALLENGE.to_vec();wire.extend_from_slice(owner.as_bytes());wire.extend_from_slice(peer.as_bytes());wire.extend_from_slice(&nonce);
 a.pending=Some(Pending{state:state.to_path_buf(),wire:wire.clone(),started:clock()?});Ok(wire)
}
/// Explicit Linux signer with existing owner key and approved peer.
#[cfg(target_os="linux")]
pub fn sign_route(state:&Path,request:&[u8],route:&str,seconds:u16)->io::Result<Vec<u8>>{
 protected_dir(state)?;let owner=DeviceIdentity::load_existing(state)?;
 let (claimed,peer,nonce)=request_parts(request)?;
 if claimed!=owner.public_key()||read_private(&state.join("lab-paired-peer"),64)?!=hex(peer.as_bytes()).into_bytes(){return Err(denied());}
 let addr=ipv4(route)?;if addr.to_string()!=route||seconds==0||seconds>MAX_SECONDS{return Err(denied());}
 let mut wire=GRANT.to_vec();wire.extend_from_slice(claimed.as_bytes());wire.extend_from_slice(peer.as_bytes());wire.extend_from_slice(&nonce);
 wire.extend_from_slice(&addr.ip().octets());wire.extend_from_slice(&addr.port().to_be_bytes());wire.extend_from_slice(&seconds.to_be_bytes());
 let sig=owner.sign_catalog_route(&wire);wire.extend_from_slice(&sig.to_bytes());Ok(wire)
}
fn verify_envelope(wire:&[u8])->io::Result<(VerifyingKey,VerifyingKey,[u8;32],SocketAddrV4,u16)>{
 if wire.len()!=ENVELOPE_BYTES{return Err(denied());}
 let fields=grant_parts(&wire[..SIGNED_BYTES])?;
 let sig=Signature::from_bytes(&wire[SIGNED_BYTES..].try_into().map_err(|_|denied())?);
 if !verify(&fields.0,&wire[..SIGNED_BYTES],&sig){return Err(denied());}Ok(fields)
}
/// Consume one-use challenge even on refusal; BOOTTIME expiry from creation.
/// Disk evidence is signed data, never itself grants authority after restart.
pub fn accept(state:&Path,wire:&[u8])->io::Result<String>{
 let mut a=auth().lock().map_err(|_|denied())?;
 // A replay or malformed accept attempt cannot leave a previously approved grant alive.
 a.approved=None;let pending=a.pending.take().ok_or_else(denied)?;
 let (owner,peer,nonce,addr,ttl)=verify_envelope(wire)?;
 let (wanted_owner,wanted_peer,wanted_nonce)=request_parts(&pending.wire)?;
 if pending.state!=state||owner!=wanted_owner||peer!=wanted_peer||nonce!=wanted_nonce{return Err(denied());}
 let dir=protected_dir(state)?;pair_pin(state,&owner)?;
 if DeviceIdentity::load_existing(state)?.public_key()!=peer{return Err(denied());}
 let end=deadline(pending.started,ttl)?;if !valid_at(pending.started,end,clock()?){return Err(denied());}
 let mut f=tempfile::NamedTempFile::new_in(state)?;
 let m=f.as_file().metadata()?;if m.uid()!=geteuid().as_raw()||(m.mode()&0o7777)!=0o600||m.nlink()!=1{return Err(denied());}
 f.write_all(wire)?;f.as_file().sync_all()?;f.persist(state.join(FILE)).map_err(|e|e.error)?;dir.sync_all()?;
 if read_private(&state.join(FILE),ENVELOPE_BYTES)?!=wire||!valid_at(pending.started,end,clock()?){return Err(denied());}
 a.approved=Some(Approved{state:state.to_path_buf(),wire:wire.to_vec(),started:pending.started,end});Ok(addr.to_string())
}
/// Return the exact nonce for native lease pinning; no new grants within old lease.
pub fn approved(state:&Path,owner_hex:&str,route:&str)->io::Result<[u8;32]>{
 let mut a=auth().lock().map_err(|_|denied())?;
 let result=(||->io::Result<[u8;32]>{
  let g=a.approved.as_ref().ok_or_else(denied)?;
  if g.state!=state||!valid_at(g.started,g.end,clock()?){return Err(denied());}
  let (owner,peer,nonce,addr,_)=verify_envelope(&g.wire)?;
  if hex(owner.as_bytes())!=owner_hex||addr.to_string()!=route{return Err(denied());}
  protected_dir(state)?;pair_pin(state,&owner)?;
  if DeviceIdentity::load_existing(state)?.public_key()!=peer||read_private(&state.join(FILE),ENVELOPE_BYTES)?!=g.wire||!valid_at(g.started,g.end,clock()?){return Err(denied());}
  Ok(nonce)
 })();
 // Once a check observes loss, restoring an old file or pair cannot revive it.
 if result.is_err(){a.approved=None;}result
}
pub fn revoke_checked()->io::Result<()>{let mut a=auth().lock().map_err(|_|denied())?;a.pending=None;a.approved=None;Ok(())}
pub fn revoke(){let _=revoke_checked();}
#[cfg(all(test,target_os="linux"))]
mod tests{
 use super::*;use std::{fs,os::unix::fs::PermissionsExt};
 #[test]fn no_wall_clock_and_bounded_age(){
  let end=deadline(20,600).unwrap();assert!(valid_at(20,end,20));assert!(!valid_at(20,end,end));assert!(!valid_at(20,end,19));
  assert!(deadline(20,0).is_err()&&deadline(20,601).is_err()&&deadline(u64::MAX,1).is_err());assert!(clock().is_ok());
 }
 #[test]fn exact_pair_nonce_route_signature_replay_revoke(){
  revoke();let tmp=tempfile::tempdir().unwrap();let owner_state=tmp.path().join("owner");let phone_state=tmp.path().join("phone");
  let owner=DeviceIdentity::load_or_create(&owner_state).unwrap();let peer=DeviceIdentity::load_or_create(&phone_state).unwrap();
  let pin=tmp.path().join("catalog-paired-owner-v1");let pair=owner_state.join("lab-paired-peer");let owner_hex=hex(owner.public_key().as_bytes());
  fs::write(&pin,format!("{owner_hex}\n192.168.1.1:9933")).unwrap();fs::set_permissions(&pin,fs::Permissions::from_mode(0o600)).unwrap();
  fs::write(&pair,hex(peer.public_key().as_bytes())).unwrap();fs::set_permissions(&pair,fs::Permissions::from_mode(0o600)).unwrap();
  assert!(approved(&phone_state,&owner_hex,"192.168.1.1:9934").is_err());
  let req=challenge(&phone_state,&owner_hex).unwrap();
  let wrong=crate::Identity::generate();let mut wrong_owner=req.clone();wrong_owner[8..40].copy_from_slice(wrong.public_key().as_bytes());
  let mut wrong_peer=req.clone();wrong_peer[40..72].copy_from_slice(wrong.public_key().as_bytes());
  assert!(sign_route(&owner_state,&wrong_owner,"192.168.1.1:9934",30).is_err());
  assert!(sign_route(&owner_state,&wrong_peer,"192.168.1.1:9934",30).is_err());
  assert!(sign_route(&owner_state,&req,"8.8.8.8:9934",30).is_err());
  let grant=sign_route(&owner_state,&req,"192.168.1.1:9934",600).unwrap();
  let mut changed=grant.clone();changed[109]^=1;
  assert!(accept(&phone_state,&changed).is_err());assert!(accept(&phone_state,&grant).is_err());
  challenge(&phone_state,&owner_hex).unwrap();assert!(accept(&phone_state,&grant).is_err());
  let next=challenge(&phone_state,&owner_hex).unwrap();assert_ne!(next,req);
  let grant=sign_route(&owner_state,&next,"192.168.1.1:9934",600).unwrap();
  assert_eq!(accept(&phone_state,&grant).unwrap(),"192.168.1.1:9934");
  assert_eq!(approved(&phone_state,&owner_hex,"192.168.1.1:9934").unwrap(),request_parts(&next).unwrap().2);
  // Replay without any pending challenge must invalidate previous authority at the
  // Rust boundary itself, not rely on the outer Android JNI wrapper.
  assert!(accept(&phone_state,&grant).is_err());
  assert!(approved(&phone_state,&owner_hex,"192.168.1.1:9934").is_err());
  let next=challenge(&phone_state,&owner_hex).unwrap();let grant=sign_route(&owner_state,&next,"192.168.1.1:9934",600).unwrap();
  accept(&phone_state,&grant).unwrap();
  // Wrong route check revokes; reauthorizing requires a fresh challenge.
  assert!(approved(&phone_state,&owner_hex,"192.168.1.1:9933").is_err());
  assert!(approved(&phone_state,&owner_hex,"192.168.1.1:9934").is_err());assert!(accept(&phone_state,&grant).is_err());
  let req=challenge(&phone_state,&owner_hex).unwrap();let grant=sign_route(&owner_state,&req,"192.168.1.1:9934",600).unwrap();
  accept(&phone_state,&grant).unwrap();
  let evidence=phone_state.join(FILE);fs::set_permissions(&evidence,fs::Permissions::from_mode(0o644)).unwrap();
  assert!(approved(&phone_state,&owner_hex,"192.168.1.1:9934").is_err());fs::set_permissions(&evidence,fs::Permissions::from_mode(0o600)).unwrap();
  assert!(approved(&phone_state,&owner_hex,"192.168.1.1:9934").is_err());
  let req=challenge(&phone_state,&owner_hex).unwrap();let grant=sign_route(&owner_state,&req,"192.168.1.1:9934",600).unwrap();
  accept(&phone_state,&grant).unwrap();
  // A failed attempt to begin a new challenge must retire the old grant.
  assert!(challenge(&phone_state,"invalid").is_err());
  assert!(approved(&phone_state,&owner_hex,"192.168.1.1:9934").is_err());
  let req=challenge(&phone_state,&owner_hex).unwrap();let grant=sign_route(&owner_state,&req,"192.168.1.1:9934",600).unwrap();
  accept(&phone_state,&grant).unwrap();
  // Wrong nonce or missing process binding must fail before the socket opens.
  let mut bad_nonce=request_parts(&req).unwrap().2;bad_nonce[0]^=1;
  let attempt=crate::catalog_client_registry::reserve_attempt().unwrap();
  let r=crate::catalog_client_registry::open_session(attempt,&phone_state,&owner_hex,"192.168.1.1:9934","192.168.1.2",1,0,"",&hex(&bad_nonce),|_|true);
  assert_eq!(r.unwrap_err().kind(),io::ErrorKind::PermissionDenied);
  let attempt=crate::catalog_client_registry::reserve_attempt().unwrap();
  let r=crate::catalog_client_registry::open_session(attempt,&phone_state,&owner_hex,"192.168.1.1:9934","192.168.1.2",1,0,"",&hex(&request_parts(&req).unwrap().2),|_|false);
  assert_eq!(r.unwrap_err().kind(),io::ErrorKind::PermissionDenied);
  // A prior opening rejected for missing binding has already consumed its ticket;
  // retry with otherwise valid route and binding must not reach a socket.
  let r=crate::catalog_client_registry::open_session(attempt,&phone_state,&owner_hex,"192.168.1.1:9934","192.168.1.2",1,0,"",&hex(&request_parts(&req).unwrap().2),|_|true);
  assert_eq!(r.unwrap_err().kind(),io::ErrorKind::PermissionDenied);
  // Exact valid route + binding would otherwise allow a socket; cancelled
  // pre-handle attempt must refuse before bind, no network is touched.
  let attempt=crate::catalog_client_registry::reserve_attempt().unwrap();
  assert!(crate::catalog_client_registry::cancel_attempt(attempt));
  let r=crate::catalog_client_registry::open_session(attempt,&phone_state,&owner_hex,"192.168.1.1:9934","192.168.1.2",1,0,"",&hex(&request_parts(&req).unwrap().2),|_|true);
  assert_eq!(r.unwrap_err().kind(),io::ErrorKind::PermissionDenied);
  fs::remove_file(&pin).unwrap();assert!(approved(&phone_state,&owner_hex,"192.168.1.1:9934").is_err());
  revoke_checked().unwrap();assert!(approved(&phone_state,&owner_hex,"192.168.1.1:9934").is_err());
 }
}
