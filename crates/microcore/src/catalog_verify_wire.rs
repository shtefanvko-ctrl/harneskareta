//! Stage for portable microcore module; only returns a receipt after strict signature verification.
use crate::catalog_manifest::{Manifest, ManifestCheckpoint};
use ed25519_dalek::{Signature, VerifyingKey};
use std::fmt::Write;
const DB: [&str;19]=[
"archive-extras","archive-reference-prices","epa-vehicle-mobile","global-products-mobile",
"historical-fuel-guide-mobile","kz-food-products-mobile","national-classifiers","national-geo",
"national-prices","nhtsa-recall-mobile","nhtsa-tsb-packed","obdex-mobile",
"off-mobile-barcode-shard-01","off-mobile-barcode-shard-02","off-mobile-barcode-shard-03",
"onet-mobile","open-observed-prices","open-repair-mobile","vpic-raw"];
const OTHER:[(&str,u64);9]=[
("kareta-offline-seed",8<<20),("kz-city-region-boundaries",16<<20),
("off-mobile-barcode-shards",1<<20),("osk-open-places",8<<20),("obdex-attribution",65536),
("obdex-license-data",65536),("off-attribution",65536),("osm-attribution",65536),("osk-overview",1<<20)];
fn hex(b:&[u8])->String{let mut s=String::new();for b in b{write!(&mut s,"{b:02x}").ok();}s}
fn hex32(s:&str)->Option<[u8;32]>{
 if s.len()!=64||!s.bytes().all(|b|b.is_ascii_digit()||(b'a'..=b'f').contains(&b)){return None;}
 let mut out=[0;32];for (i,v) in out.iter_mut().enumerate(){*v=u8::from_str_radix(&s[i*2..i*2+2],16).ok()?;}
 (out!=[0;32]).then_some(out)
}
pub fn verify_receipt(raw:&[u8],sig:&[u8],pinned:&str,prior_generation:i64,prior_digest:&str)->Option<String>{
 if raw.is_empty()||raw.len()>8192||sig.len()!=64||prior_generation<0{return None;}
 let owner=VerifyingKey::from_bytes(&hex32(pinned)?).ok()?;
 let signature=Signature::from_bytes(&sig.try_into().ok()?);
 let prior=if prior_generation==0{if !prior_digest.is_empty(){return None;}None}
 else{Some(ManifestCheckpoint{generation:prior_generation as u64,digest:hex32(prior_digest)?})};
 let m=Manifest::decode(raw)?;
 if m.generation()>i64::MAX as u64||m.encode()!=raw||m.entries().len()!=DB.len()+OTHER.len()||
     !m.verify_trusted(&owner,&signature,prior){return None;}
 for e in m.entries(){
     let (lo,hi)=if DB.contains(&e.id()){(100,512<<20)}
     else{(1,OTHER.iter().find(|(id,_)|*id==e.id())?.1)};
     if e.schema()!=1||e.size()<lo||e.size()>hi{return None;}
 }
 let mut out=format!("{}|{}|{}",m.generation(),pinned,hex(&m.checkpoint().digest));
 for e in m.entries(){write!(&mut out,"\n{}|1|{}|{}",e.id(),e.size(),hex(&e.digest())).ok()?;}
 Some(out)
}
#[cfg(test)]
mod tests{
 use super::*;use crate::{Identity,catalog_manifest::CatalogEntry};
 #[test]fn authentic_exact_complete_manifest(){
  let id=Identity::generate();let key=hex(id.public_key().as_bytes());
  let mut entries=DB.iter().map(|x|CatalogEntry::new(x,1,100,[1;32]).unwrap()).collect::<Vec<_>>();
  entries.extend(OTHER.iter().map(|(x,_)|CatalogEntry::new(x,1,1,[2;32]).unwrap()));
  let m=Manifest::new(2,entries.clone()).unwrap();let sig=m.sign(&id).to_bytes();let raw=m.encode();
  assert_eq!(verify_receipt(&raw,&sig,&key,0,"").unwrap().lines().count(),29);
  assert!(verify_receipt(&raw,&sig,&key,3,&hex(&m.checkpoint().digest)).is_none());
  assert!(verify_receipt(&raw,&sig,&key,2,&hex(&[3;32])).is_none());
  assert!(verify_receipt(&raw,&sig,&hex(Identity::generate().public_key().as_bytes()),0,"").is_none());
  let mut tampered=raw.clone();let n=tampered.len()-1;tampered[n]^=1;
  assert!(verify_receipt(&tampered,&sig,&key,0,"").is_none());
  entries.pop();let incomplete=Manifest::new(3,entries).unwrap();
  assert!(verify_receipt(&incomplete.encode(),&incomplete.sign(&id).to_bytes(),&key,0,"").is_none());
 }
}
