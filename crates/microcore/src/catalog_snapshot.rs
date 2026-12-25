//! H2 staging: pin immutable complete Linux snapshot for bounded read-only chunks.
use crate::{catalog_chunk::{ChunkRequest,encode_response},catalog_manifest::{Manifest,ManifestCheckpoint},catalog_source::{CatalogSource,DATASET_IDS,COMPANIONS,SNAPSHOT_ENTRY_COUNT,same_metadata}};
use ed25519_dalek::{Signature,VerifyingKey};
use std::{collections::BTreeMap,fs::{File,Metadata},io,os::unix::fs::FileExt,path::Path};
struct Pinned{file:File,stamp:Metadata}
pub struct CatalogSnapshot{source:CatalogSource,manifest:Manifest,files:BTreeMap<String,Pinned>}
fn invalid(reason:&str)->io::Error{io::Error::new(io::ErrorKind::InvalidData,reason)}
impl CatalogSnapshot{
 pub fn open(root:&Path,manifest:Manifest,owner:&VerifyingKey,signature:&Signature,previous:Option<ManifestCheckpoint>)->io::Result<Self>{
  if manifest.generation()>i64::MAX as u64||!manifest.verify_trusted(owner,signature,previous)||manifest.entries().len()!=SNAPSHOT_ENTRY_COUNT||
    manifest.entries().iter().any(|e|e.schema()!=1||(!DATASET_IDS.contains(&e.id())&&!COMPANIONS.iter().any(|(id,_,_)|*id==e.id()))){
      return Err(invalid("untrusted or incomplete catalog snapshot"));
  }
  let source=CatalogSource::open(root)?;let mut files=BTreeMap::new();
  for entry in manifest.entries(){
   let mut file=source.open_dataset(entry.id())?;let before=file.metadata()?;
   if before.len()!=entry.size()||!entry.matches(&mut file)?{return Err(invalid("catalog content mismatch"));}
   let stamp=file.metadata()?;
   if !same_metadata(&before,&stamp)||!same_metadata(&stamp,&source.open_dataset(entry.id())?.metadata()?){return Err(invalid("catalog changed during pin"));}
   files.insert(entry.id().to_owned(),Pinned{file,stamp});
  }
  let snapshot=Self{source,manifest,files};for (id,p) in &snapshot.files{snapshot.assert_unchanged(id,p)?;}snapshot.require_unchanged()?;Ok(snapshot)
 }
 fn assert_unchanged(&self,id:&str,p:&Pinned)->io::Result<()>{
  if !same_metadata(&p.stamp,&p.file.metadata()?)||!same_metadata(&p.stamp,&self.source.open_dataset(id)?.metadata()?){return Err(invalid("pinned catalog asset changed"));}Ok(())
 }
 pub fn manifest(&self)->&Manifest{&self.manifest}
 pub(crate) fn require_unchanged(&self)->io::Result<()>{self.source.require_sealed()}
 pub fn read_chunk(&self,request:&ChunkRequest)->io::Result<Vec<u8>>{
  self.require_unchanged()?;
  let entry=request.matching_entry(&self.manifest).ok_or_else(||invalid("request does not match pinned manifest"))?;
  let pinned=self.files.get(entry.id()).ok_or_else(||invalid("missing pinned asset"))?;
  self.assert_unchanged(entry.id(),pinned)?;
  let mut payload=vec![0u8;request.length() as usize];pinned.file.read_exact_at(&mut payload,request.offset())?;
  self.assert_unchanged(entry.id(),pinned)?;
  self.require_unchanged()?;
  encode_response(request,&payload).ok_or_else(||invalid("invalid chunk response"))
 }
}
#[cfg(test)]
mod tests{
 use super::*;use crate::{Identity,catalog_chunk::{decode_response,MAX_CHUNK_BYTES}};use rusqlite::Connection;use std::fs;
 fn fixture(root:&Path){
  fs::create_dir(root).unwrap();
  for id in DATASET_IDS{let c=Connection::open(root.join(format!("{id}.sqlite"))).unwrap();c.execute("CREATE TABLE fixture(v INTEGER)",[]).unwrap();}
  for (_,name,_) in COMPANIONS{fs::write(root.join(name),if name=="kareta-offline-seed.json"{vec![42;100000]}else{b"fixture".to_vec()}).unwrap();}
 }
 #[test]fn late_sidecar_for_other_database_retires_entire_snapshot(){
  let tmp=tempfile::tempdir().unwrap();let root=tmp.path().join("catalog");fixture(&root);
  let m=CatalogSource::open(&root).unwrap().manifest(7).unwrap();let id=Identity::generate();let sig=m.sign(&id);
  let snapshot=CatalogSnapshot::open(&root,m.clone(),&id.public_key(),&sig,None).unwrap();
  let e=m.entries().iter().find(|e|e.id()=="kareta-offline-seed").unwrap();let first=ChunkRequest::new(7,e,0,1).unwrap();
  assert!(snapshot.read_chunk(&first).is_ok());
  let marker=root.join("vpic-raw.sqlite-wal");fs::write(&marker,b"late marker").unwrap();
  assert!(snapshot.require_unchanged().is_err());assert!(snapshot.read_chunk(&first).is_err());
  assert!(CatalogSnapshot::open(&root,m.clone(),&id.public_key(),&sig,None).is_err());
  fs::remove_file(marker).unwrap();assert!(snapshot.read_chunk(&first).is_err());
 }
 #[test]fn pinned_chunk_and_mutation(){
  let tmp=tempfile::tempdir().unwrap();let root=tmp.path().join("catalog");fixture(&root);
  let m=CatalogSource::open(&root).unwrap().manifest(7).unwrap();let id=Identity::generate();let sig=m.sign(&id);
  assert!(CatalogSnapshot::open(&root,m.clone(),&Identity::generate().public_key(),&sig,None).is_err());
  let snapshot=CatalogSnapshot::open(&root,m.clone(),&id.public_key(),&sig,None).unwrap();
  let e=m.entries().iter().find(|e|e.id()=="kareta-offline-seed").unwrap();
  let first=ChunkRequest::new(7,e,0,MAX_CHUNK_BYTES).unwrap();let next=ChunkRequest::new(7,e,MAX_CHUNK_BYTES as u64,100000-MAX_CHUNK_BYTES).unwrap();
  let mut all=decode_response(&first,&snapshot.read_chunk(&first).unwrap()).unwrap().to_vec();
  all.extend_from_slice(decode_response(&next,&snapshot.read_chunk(&next).unwrap()).unwrap());
  assert!(e.matches(all.as_slice()).unwrap());assert!(snapshot.read_chunk(&ChunkRequest::new(8,e,0,1).unwrap()).is_err());
  fs::write(root.join("kareta-offline-seed.json"),vec![43;100000]).unwrap();assert!(snapshot.read_chunk(&first).is_err());
 }
}
