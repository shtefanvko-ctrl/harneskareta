//! Stage in microcore, Linux/Android only: protected file check, sequential bounded BLAKE3.
//! 1 match; 0 verified mismatch; -1 unavailable/unsafe/mutation.
use rustix::fs::{open,OFlags,Mode};
use std::{fs::{File,Metadata},io::Read,os::unix::fs::MetadataExt,path::Path};
fn same(a:&Metadata,b:&Metadata)->bool{
 a.dev()==b.dev()&&a.ino()==b.ino()&&a.len()==b.len()&&a.mode()==b.mode()&&a.nlink()==b.nlink()&&
 a.mtime()==b.mtime()&&a.mtime_nsec()==b.mtime_nsec()&&a.ctime()==b.ctime()&&a.ctime_nsec()==b.ctime_nsec()
}
fn protected(path:&Path)->Option<(File,Metadata)>{
 let file=File::from(open(path,OFlags::RDONLY|OFlags::NOFOLLOW|OFlags::NONBLOCK|OFlags::CLOEXEC,Mode::empty()).ok()?);
 let m=file.metadata().ok()?;
 if !m.is_file()||m.nlink()!=1||m.mode()&0o022!=0{return None;}
 Some((file,m))
}
/// Trust only protected existing regular files, compare open and named stamp.
pub fn file_stamp(path:&Path)->Option<String>{
 let (f,a)=protected(path)?;let b=f.metadata().ok()?;
 if !same(&a,&b)||!same(&a,&protected(path)?.1){return None;}
 Some(format!("{}:{}:{}:{}:{}:{}:{}:{}:{}",a.dev(),a.ino(),a.len(),a.mode(),a.nlink(),a.mtime(),a.mtime_nsec(),a.ctime(),a.ctime_nsec()))
}
pub fn verify_file(path:&Path,size:u64,expected:&str)->i32{
 let result=(||->Option<bool>{
  if size==0||size>512*1024*1024||expected.len()!=64||!expected.bytes().all(|x|x.is_ascii_digit()||(b'a'..=b'f').contains(&x)){return None;}
  let mut digest=[0u8;32];for (i,v) in digest.iter_mut().enumerate(){*v=u8::from_str_radix(&expected[i*2..i*2+2],16).ok()?;}
  if digest==[0;32]{return None;}
  let (mut file,before)=protected(path)?;
  // Short or long file has definite wrong length only if path/metadata stays stable.
  if before.len()!=size{return same(&before,&protected(path)?.1).then_some(false);}
  let mut h=blake3::Hasher::new();let mut buf=[0u8;32768];let mut total=0;
  loop{let n=file.read(&mut buf).ok()?;if n==0{break;}total+=n as u64;if total>size{return None;}h.update(&buf[..n]);}
  if !same(&before,&file.metadata().ok()?)||!same(&before,&protected(path)?.1){return None;}
  Some(total==size&&h.finalize().as_bytes()==&digest)
 })();
 match result{Some(true)=>1,Some(false)=>0,None=>-1}
}
#[cfg(test)]
mod tests{
 use super::*;use std::{fs,os::unix::fs::symlink};
 #[test]fn file_checks(){
  let d=tempfile::tempdir().unwrap();let p=d.path().join("data");fs::write(&p,b"abc").unwrap();
  let hash=blake3::hash(b"abc").to_hex().to_string();
  assert_eq!(verify_file(&p,3,&hash),1);fs::write(&p,b"abd").unwrap();assert_eq!(verify_file(&p,3,&hash),0);
  let link=d.path().join("link");symlink(&p,&link).unwrap();assert_eq!(verify_file(&link,3,&hash),-1);
  fs::hard_link(&p,d.path().join("alias")).unwrap();assert_eq!(verify_file(&p,3,&hash),-1);
 }
}
