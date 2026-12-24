//! Read-only operator-assigned Linux catalog source. Never accepts network-supplied paths.
use crate::{catalog_manifest::{CatalogEntry, Manifest, MAX_FILE_BYTES}, device::DeviceIdentity};
use ed25519_dalek::{Signature, VerifyingKey};
use rustix::fs::{open, openat, Mode, OFlags};
use std::{fs::{File, Metadata}, io::{self, Read, Seek, SeekFrom}, os::unix::fs::MetadataExt, path::Path};
pub const DATASET_IDS: [&str;19] = [
    "archive-extras","archive-reference-prices","epa-vehicle-mobile","global-products-mobile",
    "historical-fuel-guide-mobile","kz-food-products-mobile","national-classifiers","national-geo",
    "national-prices","nhtsa-recall-mobile","nhtsa-tsb-packed","obdex-mobile",
    "off-mobile-barcode-shard-01","off-mobile-barcode-shard-02","off-mobile-barcode-shard-03",
    "onet-mobile","open-observed-prices","open-repair-mobile","vpic-raw",
];
// Fixed companion assets are authenticated in the SAME generation as databases.
pub const COMPANIONS: [(&str,&str,u64);9] = [
    ("kareta-offline-seed","kareta-offline-seed.json",8*1024*1024),
    ("kz-city-region-boundaries","kz-city-region-boundaries.json",16*1024*1024),
    ("off-mobile-barcode-shards","off-mobile-barcode-shards.json",1024*1024),
    ("osk-open-places","osk-open-places.json",8*1024*1024),
    ("obdex-attribution","OBDEX-ATTRIBUTION.txt",64*1024),
    ("obdex-license-data","OBDEX-LICENSE-DATA.txt",64*1024),
    ("off-attribution","OFF-ATTRIBUTION.txt",64*1024),
    ("osm-attribution","OSM-ATTRIBUTION.txt",64*1024),
    ("osk-overview","osk-overview.png",1024*1024),
];
pub const SNAPSHOT_ENTRY_COUNT:usize=DATASET_IDS.len()+COMPANIONS.len();
const SQLITE_HEADER: &[u8;16] = b"SQLite format 3\0";

fn invalid(reason:&str)->io::Error{io::Error::new(io::ErrorKind::InvalidData,reason)}
pub(crate) fn same_metadata(a:&Metadata,b:&Metadata)->bool{
    a.dev()==b.dev()&&a.ino()==b.ino()&&a.len()==b.len()&&
    a.mtime()==b.mtime()&&a.mtime_nsec()==b.mtime_nsec()&&
    a.ctime()==b.ctime()&&a.ctime_nsec()==b.ctime_nsec()
}
pub struct CatalogSource{root:File}
impl CatalogSource{
    /// Caller must assign an existing, operator-controlled immutable snapshot.
    /// No directories, databases or keys are created by this source.
    pub fn open(root:impl AsRef<Path>)->io::Result<Self>{
        let flags=OFlags::RDONLY|OFlags::DIRECTORY|OFlags::NOFOLLOW|OFlags::CLOEXEC;
        let root=File::from(open(root.as_ref(),flags,Mode::empty()).map_err(io::Error::from)?);
        let meta=root.metadata()?;
        if !meta.is_dir()||meta.mode()&0o022!=0{
            return Err(invalid("catalog root must be a protected existing directory"));
        }
        Ok(Self{root})
    }
    pub(crate) fn open_dataset(&self,id:&str)->io::Result<File>{
        let (name,min,max)=if DATASET_IDS.contains(&id){
            (format!("{id}.sqlite"),100,MAX_FILE_BYTES)
        }else if let Some((_,name,max))=COMPANIONS.iter().find(|(known,_,_)|*known==id){
            ((*name).to_owned(),1,*max)
        }else{return Err(invalid("unknown catalog ID"));};
        let flags=OFlags::RDONLY|OFlags::NOFOLLOW|OFlags::NONBLOCK|OFlags::CLOEXEC;
        let file=File::from(openat(&self.root,name.as_str(),flags,Mode::empty()).map_err(io::Error::from)?);
        let meta=file.metadata()?;
        if !meta.is_file()||meta.mode()&0o022!=0||meta.nlink()!=1||meta.len()<min||meta.len()>max{
            return Err(invalid("catalog asset must be a protected bounded regular file without aliases"));
        }
        Ok(file)
    }
    fn entry(&self,id:&str)->io::Result<(CatalogEntry,Metadata)>{
        let mut file=self.open_dataset(id)?;
        let before=file.metadata()?;
        if DATASET_IDS.contains(&id){
            let mut header=[0u8;16];
            file.read_exact(&mut header)?;
            if &header!=SQLITE_HEADER{return Err(invalid("SQLite header mismatch"));}
            file.seek(SeekFrom::Start(0))?;
        }
        let entry=CatalogEntry::from_reader(id,1,&mut file)?;
        let after=file.metadata()?;
        let current=self.open_dataset(id)?.metadata()?;
        // Re-check the named source after reading, reject mutation/replacement observed during hash.
        // Operator guarantees immutable, independently validated snapshot while served.
        if !same_metadata(&before,&after)||!same_metadata(&after,&current)||entry.size()!=before.len(){
            return Err(invalid("catalog file changed while hashing"));
        }
        Ok((entry,after))
    }
    pub fn manifest(&self,generation:u64)->io::Result<Manifest>{
        if generation==0||generation>i64::MAX as u64{return Err(invalid("generation must fit positive signed 64-bit range"));}
        let entries=DATASET_IDS.iter().copied().chain(COMPANIONS.iter().map(|(id,_,_)|*id)).map(|id|self.entry(id)).collect::<io::Result<Vec<_>>>()?;
        // Verify that none of the earlier files was replaced or modified while hashing the rest.
        // This is still not a substitute for serving an immutable operator-owned snapshot.
        for (entry,stamp) in &entries{
            if !same_metadata(stamp,&self.open_dataset(entry.id())?.metadata()?){
                return Err(invalid("catalog snapshot changed while hashing"));
            }
        }
        Manifest::new(generation,entries.into_iter().map(|(entry,_)|entry).collect()).ok_or_else(||invalid("invalid catalog manifest"))
    }
}
/// Uses a previously created private node identity. No implicit key creation or network calls.
pub fn signed_catalog_manifest(state:&Path,root:&Path,generation:u64)->io::Result<(Manifest,VerifyingKey,Signature)>{
    let source=CatalogSource::open(root)?;
    let manifest=source.manifest(generation)?;
    let identity=DeviceIdentity::load_existing(state)?;
    let signature=identity.sign_catalog_manifest(&manifest);
    Ok((manifest,identity.public_key(),signature))
}

#[cfg(test)]
mod tests{
    use super::*;
    use rusqlite::Connection;
    use std::{fs,os::unix::fs::{symlink,PermissionsExt}};
    fn fixture(root:&Path){
        for id in DATASET_IDS{
            let c=Connection::open(root.join(format!("{id}.sqlite"))).unwrap();
            c.execute("CREATE TABLE fixture (v INTEGER)",[]).unwrap();
            c.execute("INSERT INTO fixture VALUES (1)",[]).unwrap();
        }
        for (_,name,_) in COMPANIONS { fs::write(root.join(name),b"fixture").unwrap(); }
    }
    #[test]
    fn all_databases_and_companions_sign_only_existing_identity(){
        let tmp=tempfile::tempdir().unwrap();
        let root=tmp.path().join("catalog");fs::create_dir(&root).unwrap();fixture(&root);
        let state=tmp.path().join("state");
        let m=CatalogSource::open(&root).unwrap().manifest(1).unwrap();
        assert_eq!(m.entries().len(),SNAPSHOT_ENTRY_COUNT);
        assert!(CatalogSource::open(&root).unwrap().manifest(u64::MAX).is_err());
        assert!(m.entries().iter().filter(|e|DATASET_IDS.contains(&e.id())).all(|e|e.size()>100));
        assert!(COMPANIONS.iter().all(|(id,_,_)|m.entries().iter().any(|e|e.id()==*id)));
        assert!(signed_catalog_manifest(&state,&root,1).is_err());
        assert!(!state.exists());
        let identity=DeviceIdentity::load_or_create(&state).unwrap();
        let (m,key,sig)=signed_catalog_manifest(&state,&root,1).unwrap();
        assert_eq!(key,identity.public_key());
        assert!(m.verify_trusted(&key,&sig,None));
    }
    #[test]
    fn companion_change_is_bound_to_manifest_and_missing_companion_fails(){
        let tmp=tempfile::tempdir().unwrap();let root=tmp.path().join("catalog");fs::create_dir(&root).unwrap();fixture(&root);
        let source=CatalogSource::open(&root).unwrap();
        let first=source.manifest(1).unwrap();
        let name=root.join("off-mobile-barcode-shards.json");
        fs::write(&name,b"new fixture").unwrap();
        let second=source.manifest(2).unwrap();
        assert_eq!(second.missing_or_changed(&first).iter().map(|e|e.id()).collect::<Vec<_>>(),vec!["off-mobile-barcode-shards"]);
        fs::remove_file(&name).unwrap();assert!(source.manifest(3).is_err());
    }
    #[test]
    fn missing_unknown_corrupt_and_symlink_fail_closed(){
        let tmp=tempfile::tempdir().unwrap();let root=tmp.path().join("catalog");fs::create_dir(&root).unwrap();fixture(&root);
        let source=CatalogSource::open(&root).unwrap();
        assert!(source.open_dataset("../device.key").is_err());
        let name=root.join("national-geo.sqlite");
        fs::remove_file(&name).unwrap();
        assert!(source.manifest(1).is_err());
        symlink(root.join("obdex-mobile.sqlite"),&name).unwrap();
        assert!(source.manifest(1).is_err());
        fs::remove_file(&name).unwrap();
        fs::write(&name,[0u8;100]).unwrap();
        assert!(source.manifest(1).is_err());
        fs::set_permissions(&root,fs::Permissions::from_mode(0o777)).unwrap();
        assert!(CatalogSource::open(&root).is_err());
        fs::set_permissions(&root,fs::Permissions::from_mode(0o755)).unwrap();
    }
}
