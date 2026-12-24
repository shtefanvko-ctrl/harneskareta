//! Bounded authenticated catalog request/response codec; transport external.
use crate::catalog_manifest::{CatalogEntry, Manifest, MAX_ID_LEN};
const REQUEST_DOMAIN:&[u8]=b"microcore:catalog-chunk-request:v1\0";
const RESPONSE_DOMAIN:&[u8]=b"microcore:catalog-chunk-response:v1\0";
pub const MAX_CHUNK_BYTES:u32=64*1024;
#[derive(Clone,Debug,Eq,PartialEq)]
pub struct ChunkRequest{generation:u64,id:String,digest:[u8;32],offset:u64,length:u32}
fn take<'a>(s:&mut &'a [u8],n:usize)->Option<&'a [u8]>{
    if s.len()<n{return None;}let (a,b)=s.split_at(n);*s=b;Some(a)
}
fn valid_id(id:&str)->bool{
    !id.is_empty()&&id.len()<=MAX_ID_LEN&&id.as_bytes()[0].is_ascii_lowercase()&&
        id.bytes().all(|b|b.is_ascii_lowercase()||b.is_ascii_digit()||b==b'-')
}
impl ChunkRequest{
    pub fn new(generation:u64,entry:&CatalogEntry,offset:u64,length:u32)->Option<Self>{
        if generation==0||length==0||length>MAX_CHUNK_BYTES||offset.checked_add(u64::from(length))?>entry.size(){return None;}
        Some(Self{generation,id:entry.id().to_owned(),digest:entry.digest(),offset,length})
    }
    pub fn offset(&self)->u64{self.offset}
    pub fn length(&self)->u32{self.length}
    pub fn matching_entry<'a>(&self,manifest:&'a Manifest)->Option<&'a CatalogEntry>{
        if manifest.generation()!=self.generation{return None;}
        let e=manifest.entries().iter().find(|e|e.id()==self.id)?;
        if self.digest!=e.digest()||self.offset.checked_add(u64::from(self.length))?>e.size(){return None;}
        Some(e)
    }
    pub fn encode(&self)->Vec<u8>{
        let mut o=REQUEST_DOMAIN.to_vec();o.extend_from_slice(&self.generation.to_be_bytes());
        o.push(self.id.len() as u8);o.extend_from_slice(self.id.as_bytes());o.extend_from_slice(&self.digest);
        o.extend_from_slice(&self.offset.to_be_bytes());o.extend_from_slice(&self.length.to_be_bytes());o
    }
    pub fn decode(mut b:&[u8])->Option<Self>{
        if take(&mut b,REQUEST_DOMAIN.len())?!=REQUEST_DOMAIN{return None;}
        let generation=u64::from_be_bytes(take(&mut b,8)?.try_into().ok()?);
        let n=*take(&mut b,1)?.first()? as usize;if n==0||n>MAX_ID_LEN{return None;}
        let id=std::str::from_utf8(take(&mut b,n)?).ok()?;
        let digest=take(&mut b,32)?.try_into().ok()?;
        let offset=u64::from_be_bytes(take(&mut b,8)?.try_into().ok()?);
        let length=u32::from_be_bytes(take(&mut b,4)?.try_into().ok()?);
        if !b.is_empty()||generation==0||!valid_id(id)||digest==[0;32]||length==0||length>MAX_CHUNK_BYTES||offset.checked_add(u64::from(length)).is_none(){return None;}
        Some(Self{generation,id:id.to_owned(),digest,offset,length})
    }
}
pub fn encode_response(req:&ChunkRequest,payload:&[u8])->Option<Vec<u8>>{
    if payload.len()!=req.length as usize{return None;}
    let mut o=RESPONSE_DOMAIN.to_vec();let encoded=req.encode();
    o.extend_from_slice(&(encoded.len() as u16).to_be_bytes());o.extend_from_slice(&encoded);
    o.extend_from_slice(&crate::digest(payload));o.extend_from_slice(payload);Some(o)
}
pub fn decode_response<'a>(req:&ChunkRequest,mut raw:&'a [u8])->Option<&'a [u8]>{
    if take(&mut raw,RESPONSE_DOMAIN.len())?!=RESPONSE_DOMAIN{return None;}
    let len=u16::from_be_bytes(take(&mut raw,2)?.try_into().ok()?) as usize;let expected=req.encode();
    if len!=expected.len()||take(&mut raw,len)?!=expected.as_slice(){return None;}
    let digest=take(&mut raw,32)?;
    if raw.len()!=req.length as usize||digest!=crate::digest(raw).as_slice(){return None;}Some(raw)
}
#[cfg(test)]
mod tests{
 use super::*;
 #[test]fn exact_request_and_bounds(){
  let e=CatalogEntry::from_reader("national-geo",1,&b"xyz"[..]).unwrap();let m=Manifest::new(2,vec![e.clone()]).unwrap();
  let r=ChunkRequest::new(2,&e,1,2).unwrap();assert_eq!(ChunkRequest::decode(&r.encode()),Some(r.clone()));
  assert_eq!(r.matching_entry(&m),Some(&e));assert!(r.matching_entry(&Manifest::new(1,vec![e.clone()]).unwrap()).is_none());
  assert!(ChunkRequest::new(2,&e,2,2).is_none());assert!(ChunkRequest::new(2,&e,u64::MAX,1).is_none());
  assert!(ChunkRequest::new(2,&e,0,MAX_CHUNK_BYTES+1).is_none());let mut b=r.encode();b.push(0);assert!(ChunkRequest::decode(&b).is_none());
 }
 #[test]fn response_and_corruption(){
  let e=CatalogEntry::from_reader("obdex-mobile",1,&b"xyz"[..]).unwrap();let r=ChunkRequest::new(2,&e,0,2).unwrap();
  let other=ChunkRequest::new(2,&e,1,2).unwrap();let mut b=encode_response(&r,b"xy").unwrap();
  assert_eq!(decode_response(&r,&b),Some(&b"xy"[..]));assert!(decode_response(&other,&b).is_none());
  assert!(encode_response(&r,b"x").is_none());let n=b.len()-1;b[n]^=1;assert!(decode_response(&r,&b).is_none());
 }
}
