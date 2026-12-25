//! Executed only inside an isolated CI-owned Linux network namespace.
//! Exercises the actual core native registry; Android process-network readback
//! remains deliberately outside this Linux test.
#![cfg(target_os="linux")]
use microcore::{catalog_client_registry as client,catalog_route_authority as route,
 catalog_source::{signed_catalog_manifest,DATASET_IDS,COMPANIONS},catalog_snapshot::CatalogSnapshot,
 catalog_transport::CatalogNode,catalog_manifest::Manifest,device::DeviceIdentity};
use std::{fs,os::unix::fs::PermissionsExt,sync::mpsc,thread,time::Duration};
fn hex(b:&[u8])->String{b.iter().map(|x|format!("{x:02x}")).collect()}
fn linux_fixture_binding(n:u64)->bool{n==1}
#[test]
#[ignore="run via isolated Linux network-namespace acceptance script"]
fn native_registry_resumes_exact_signed_catalog(){
 let tmp=tempfile::tempdir().unwrap();let root=tmp.path().join("catalog");fs::create_dir(&root).unwrap();
 let owner_state=tmp.path().join("owner");let phone_state=tmp.path().join("phone");
 let owner=DeviceIdentity::load_or_create(&owner_state).unwrap();
 let phone=DeviceIdentity::load_or_create(&phone_state).unwrap();
 let key=owner.public_key();let owner_hex=hex(key.as_bytes());
 let phone_id=iroh::EndpointId::from_bytes(phone.public_key().as_bytes()).unwrap();
 let pin=tmp.path().join("catalog-paired-owner-v1");let pair=owner_state.join("lab-paired-peer");
 fs::write(&pin,format!("{owner_hex}\n10.231.88.2:9933")).unwrap();fs::write(&pair,hex(phone.public_key().as_bytes())).unwrap();
 for f in [&pin,&pair]{fs::set_permissions(f,fs::Permissions::from_mode(0o600)).unwrap();}
 for id in DATASET_IDS{let db=rusqlite::Connection::open(root.join(format!("{id}.sqlite"))).unwrap();db.execute("CREATE TABLE fixture(v INTEGER)",[]).unwrap();}
 let bytes:Vec<u8>=(0..90000).map(|n|(n%251) as u8).collect();
 for (_,name,_) in COMPANIONS{fs::write(root.join(name),if name=="kareta-offline-seed.json"{bytes.clone()}else{b"fixture".to_vec()}).unwrap();}
 let(m,_,sig)=signed_catalog_manifest(&owner_state,&root,7).unwrap();
 let snapshot=CatalogSnapshot::open(&root,m.clone(),&key,&sig,None).unwrap();
 let entry=m.entries().iter().find(|e|e.id()=="kareta-offline-seed").unwrap();
 let signature_bytes=sig.to_bytes();
 let (tx,rx)=mpsc::sync_channel(1);
 let server=thread::spawn(move||{
  let rt=tokio::runtime::Builder::new_current_thread().enable_all().build().unwrap();
  rt.block_on(async move{
   let mut node=CatalogNode::bind(&owner,"10.231.88.2:0".parse().unwrap(),vec![phone_id],None).await.unwrap();
   let sockets=node.sockets();assert_eq!(sockets.len(),1);tx.send(sockets[0].to_string()).unwrap();
   for expected in [2,29]{assert_eq!(node.serve_snapshot(&snapshot,&sig).await.unwrap(),expected);}
   node.close().await;
  });
 });
 let address=rx.recv_timeout(Duration::from_secs(15)).unwrap();
 let challenge=route::challenge(&phone_state,&owner_hex).unwrap();
 let grant=route::sign_route(&owner_state,&challenge,&address,120).unwrap();
 assert_eq!(route::accept(&phone_state,&grant).unwrap(),address);
 let approval=hex(&route::approved(&phone_state,&owner_hex,&address).unwrap());
 let cancelled=client::reserve_attempt().unwrap();assert!(client::cancel_attempt(cancelled));
 assert!(client::open_session(cancelled,&phone_state,&owner_hex,&address,"10.231.88.3",1,0,"",&approval,linux_fixture_binding).is_err());
 let mut got=Vec::new();
 for (i,offset,length) in [(0,0,65536),(1,65536,24464)]{
  let ticket=client::reserve_attempt().unwrap();
  let (gen,digest)=if i==0{(0,String::new())}else{(7,hex(&m.checkpoint().digest))};
  let h=client::open_session(ticket,&phone_state,&owner_hex,&address,"10.231.88.3",1,gen,&digest,&approval,linux_fixture_binding).unwrap();
  let wire=client::manifest(h).unwrap();
  let n=u32::from_be_bytes(wire[..4].try_into().unwrap()) as usize;
  assert_eq!(wire.len(),4+n+64);assert_eq!(Manifest::decode(&wire[4..4+n]),Some(m.clone()));
  assert_eq!(&wire[4+n..],signature_bytes.as_slice());
  got.extend(client::chunk(h,7,entry.id(),&hex(&entry.digest()),offset,length).unwrap());
  if i==1{
   // 27 other assets fit one request each for these small synthetic fixtures.
   // Read every actual file, not just the metadata. Keep seed split across sessions.
   for other in m.entries().iter().filter(|e|e.id()!=entry.id()){
    assert!(other.size()<=65536);
    let data=client::chunk(h,7,other.id(),&hex(&other.digest()),0,other.size() as u32).unwrap();
    assert!(other.matches(data.as_slice()).unwrap());
    let name=if DATASET_IDS.contains(&other.id()){format!("{}.sqlite",other.id())}
      else{COMPANIONS.iter().find(|(id,_,_)|*id==other.id()).unwrap().1.to_owned()};
    assert_eq!(data,fs::read(root.join(name)).unwrap());
   }
  }
  assert!(client::cancel_attempt(ticket));assert!(client::chunk(h,7,entry.id(),&hex(&entry.digest()),0,1).is_err());
  client::close(h).unwrap();
  assert!(client::open_session(ticket,&phone_state,&owner_hex,&address,"10.231.88.3",1,gen,&digest,&approval,linux_fixture_binding).is_err());
 }
 assert_eq!(got,bytes);assert!(entry.matches(got.as_slice()).unwrap());
 route::revoke_checked().unwrap();assert!(route::approved(&phone_state,&owner_hex,&address).is_err());
 server.join().unwrap();
 println!("PASS actual native registry: signed route, pre-cancel, two authenticated sessions, all 28 exact source files, split seed resumed, cancelled payload, checked close and no ticket reuse");
}
