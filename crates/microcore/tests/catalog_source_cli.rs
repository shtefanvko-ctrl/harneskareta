#![cfg(target_os = "linux")]
use ed25519_dalek::{Signature,VerifyingKey};
use microcore::{catalog_manifest::Manifest,catalog_source::{COMPANIONS,DATASET_IDS,SNAPSHOT_ENTRY_COUNT}};
use rusqlite::Connection;
use std::{fs,path::Path,process::{Command,Output}};

const BIN:&str=env!("CARGO_BIN_EXE_microcore-node");
fn cli(state:&Path,root:&Path,generation:&str)->Output{
    Command::new(BIN).arg("catalog-manifest").arg(state).arg(root).arg(generation).output().unwrap()
}
fn unhex(s:&str)->Vec<u8>{
    assert!(s.len()%2==0);
    (0..s.len()).step_by(2).map(|i|u8::from_str_radix(&s[i..i+2],16).unwrap()).collect()
}
fn fixture(root:&Path){
    fs::create_dir(root).unwrap();
    for id in DATASET_IDS {
        let c=Connection::open(root.join(format!("{id}.sqlite"))).unwrap();
        c.execute("CREATE TABLE fixture (v INTEGER)",[]).unwrap();
        c.execute("INSERT INTO fixture VALUES (1)",[]).unwrap();
    }
    for (_,name,_) in COMPANIONS{fs::write(root.join(name),b"fixture").unwrap();}
}
#[test]
fn cli_requires_existing_identity_outputs_only_public_verifiable_snapshot(){
    let temp=tempfile::tempdir().unwrap();
    let root=temp.path().join("catalog");let state=temp.path().join("state");
    fixture(&root);
    let refused=cli(&state,&root,"1");assert!(!refused.status.success()&&refused.stdout.is_empty());
    assert!(!state.exists());
    let id=Command::new(BIN).arg("id").arg(&state).output().unwrap();
    assert!(id.status.success());
    let prior=cli(&state,&root,"0");assert!(!prior.status.success()&&prior.stdout.is_empty());
    let out=cli(&state,&root,"1");
    assert!(out.status.success(),"{}",String::from_utf8_lossy(&out.stderr));
    let text=String::from_utf8(out.stdout).unwrap();
    let lines:Vec<_>=text.lines().collect();assert_eq!(lines.len(),3);
    let key=VerifyingKey::from_bytes(&unhex(lines[0].strip_prefix("owner=").unwrap()).try_into().unwrap()).unwrap();
    assert_eq!(key.as_bytes(),&unhex(String::from_utf8(id.stdout).unwrap().trim())[..]);
    let manifest=Manifest::decode(&unhex(lines[1].strip_prefix("manifest=").unwrap())).unwrap();
    let sig=Signature::from_bytes(&unhex(lines[2].strip_prefix("signature=").unwrap()).try_into().unwrap());
    assert_eq!(manifest.entries().len(),SNAPSHOT_ENTRY_COUNT);
    assert!(manifest.verify_trusted(&key,&sig,None));
    assert_eq!(manifest.generation(),1);
    let repeated=cli(&state,&root,"1");assert!(repeated.status.success());assert_eq!(repeated.stdout,text.as_bytes());
    // A committed row in WAL must not be omitted even when main file is intact.
    let db=root.join("vpic-raw.sqlite");let c=Connection::open(&db).unwrap();
    let mode:String=c.query_row("PRAGMA journal_mode=WAL",[],|r|r.get(0)).unwrap();assert_eq!(mode,"wal");
    c.execute_batch("PRAGMA wal_checkpoint(TRUNCATE);").unwrap();
    let before=fs::read(&db).unwrap();
    c.execute("INSERT INTO fixture VALUES (42)",[]).unwrap();assert_eq!(fs::read(&db).unwrap(),before);
    let wal=root.join("vpic-raw.sqlite-wal");assert!(wal.metadata().unwrap().len()>0);
    let saved=fs::read(&wal).unwrap();
    let refused=cli(&state,&root,"2");assert!(!refused.status.success()&&refused.stdout.is_empty());
    assert_eq!(fs::read(&wal).unwrap(),saved);
    drop(c);
    let sealed=Connection::open(&db).unwrap();let mode:String=sealed.query_row("PRAGMA journal_mode=DELETE",[],|r|r.get(0)).unwrap();assert_eq!(mode,"delete");drop(sealed);
    assert!(cli(&state,&root,"2").status.success());
    // None of these outputs authorize serving private node state or missing companion data.
    fs::remove_file(root.join("off-mobile-barcode-shards.json")).unwrap();
    let bad=cli(&state,&root,"2");assert!(!bad.status.success()&&bad.stdout.is_empty());
}
