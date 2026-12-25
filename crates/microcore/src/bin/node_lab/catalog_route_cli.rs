//! Deliberate offline approval of the already-paired phone's one-use challenge.
//! No socket, identity creation, listener, deployment or automatic renewal.
use std::{ffi::OsString,fs::File,io::{self,Read,Write},path::Path,process::ExitCode};
use rustix::fs::{open,Mode,OFlags};

const CHALLENGE_LEN:usize=104;
const GRANT_LEN:usize=176;

fn invalid(message:&str)->io::Error{io::Error::new(io::ErrorKind::InvalidInput,message)}
fn read_challenge(path:&Path)->io::Result<Vec<u8>>{
    let file=File::from(open(path,OFlags::RDONLY|OFlags::NOFOLLOW|OFlags::NONBLOCK|OFlags::CLOEXEC,Mode::empty())?);
    let m=file.metadata()?;
    if !m.is_file()||m.len()!=CHALLENGE_LEN as u64{return Err(invalid("expected a 104-byte regular challenge file"));}
    let mut bytes=Vec::new();
    file.take((CHALLENGE_LEN+1) as u64).read_to_end(&mut bytes)?;
    if bytes.len()!=CHALLENGE_LEN{return Err(invalid("challenge changed during read"));}
    Ok(bytes)
}
fn write_grant(path:&Path,grant:&[u8])->io::Result<()>{
    if grant.len()!=GRANT_LEN{return Err(invalid("invalid signed route grant length"));}
    let parent=path.parent().filter(|p|!p.as_os_str().is_empty()).unwrap_or(Path::new("."));
    let mut tmp=tempfile::NamedTempFile::new_in(parent)?;
    tmp.write_all(grant)?;
    tmp.as_file().sync_all()?;
    // Do not overwrite even an existing symlink; failed persistence drops only the temp.
    tmp.persist_noclobber(path).map_err(|e|e.error)?;
    File::open(parent)?.sync_all()?;
    Ok(())
}
fn approve(state:&Path,challenge:&Path,address:&str,seconds:u16,output:&Path)->io::Result<()>{
    let request=read_challenge(challenge)?;
    let grant=microcore::catalog_route_authority::sign_route(state,&request,address,seconds)?;
    write_grant(output,&grant)
}
pub fn run(args:&[OsString])->ExitCode{
    if args.len()!=5{
        eprintln!("Usage: microcore-node catalog-approve-route STATE PHONE_CHALLENGE PRIVATE_IPV4:PORT SECONDS NEW_GRANT_FILE");
        return ExitCode::from(2);
    }
    let Some(address)=args[2].to_str() else{return ExitCode::from(2)};
    let Some(seconds)=args[3].to_str().and_then(|s|s.parse::<u16>().ok()).filter(|s|*s>0&&*s<=600) else{return ExitCode::from(2)};
    match approve(Path::new(&args[0]),Path::new(&args[1]),address,seconds,Path::new(&args[4])){
        Ok(())=>{println!("CATALOG ROUTE GRANT WRITTEN; listener not started");ExitCode::SUCCESS}
        Err(e)=>{eprintln!("Catalog route approval refused: {e}");ExitCode::FAILURE}
    }
}
#[cfg(test)]
mod tests{
    use super::*;
    use std::{fs,os::unix::fs::{symlink,PermissionsExt}};
    use microcore::{catalog_route_authority as route,device::DeviceIdentity};
    fn hex(bytes:&[u8])->String{bytes.iter().map(|b|format!("{b:02x}")).collect()}
    #[test]
    fn explicit_approval_and_bounded_files(){
        route::revoke();
        let tmp=tempfile::tempdir().unwrap();
        let owner_state=tmp.path().join("owner");let phone_state=tmp.path().join("phone");
        let owner=DeviceIdentity::load_or_create(&owner_state).unwrap();
        let peer=DeviceIdentity::load_or_create(&phone_state).unwrap();
        let owner_hex=hex(owner.public_key().as_bytes());
        let pin=tmp.path().join("catalog-paired-owner-v1");
        let pair=owner_state.join("lab-paired-peer");
        fs::write(&pin,format!("{owner_hex}\n192.168.1.1:9933")).unwrap();
        fs::write(&pair,hex(peer.public_key().as_bytes())).unwrap();
        for f in [&pin,&pair]{fs::set_permissions(f,fs::Permissions::from_mode(0o600)).unwrap();}
        let req=tmp.path().join("challenge");let grant=tmp.path().join("grant");
        fs::write(&req,route::challenge(&phone_state,&owner_hex).unwrap()).unwrap();
        let alias=tmp.path().join("alias");symlink(&req,&alias).unwrap();
        assert!(approve(&owner_state,&alias,"192.168.1.1:9934",60,&grant).is_err());
        assert!(approve(&owner_state,&req,"8.8.8.8:9934",60,&grant).is_err());
        assert!(approve(&owner_state,&req,"192.168.1.1:9934",601,&grant).is_err());
        assert!(!grant.exists());
        approve(&owner_state,&req,"192.168.1.1:9934",60,&grant).unwrap();
        let bytes=fs::read(&grant).unwrap();
        assert_eq!(bytes.len(),GRANT_LEN);
        assert_eq!(fs::metadata(&grant).unwrap().permissions().mode()&0o777,0o600);
        assert!(approve(&owner_state,&req,"192.168.1.1:9935",60,&grant).is_err());
        assert_eq!(fs::read(&grant).unwrap(),bytes);
        assert_eq!(route::accept(&phone_state,&bytes).unwrap(),"192.168.1.1:9934");
        assert!(route::accept(&phone_state,&bytes).is_err());
        route::revoke();
        fs::write(&req,vec![0;CHALLENGE_LEN+1]).unwrap();
        assert!(read_challenge(&req).is_err());
    }
}
