//! Operator-only command: prints public signed manifest, never secret identity or file data.
use microcore::catalog_source::signed_catalog_manifest;
use std::{ffi::OsString,io,path::Path,process::ExitCode};
fn hex(bytes:&[u8])->String{
    use std::fmt::Write;
    let mut out=String::with_capacity(bytes.len()*2);
    for b in bytes{write!(&mut out,"{b:02x}").expect("writing to String cannot fail");}
    out
}
pub fn run(args:&[OsString])->ExitCode{
    if args.len()!=3{
        eprintln!("Usage: microcore-node catalog-manifest STATE_DIRECTORY SNAPSHOT_DIRECTORY GENERATION");
        return ExitCode::from(2);
    }
    let result=(|| -> io::Result<()> {
        let generation=args[2].to_str().and_then(|s|s.parse::<u64>().ok())
            .filter(|n|*n>0).ok_or_else(||io::Error::new(io::ErrorKind::InvalidInput,"invalid generation"))?;
        let (manifest,owner,signature)=signed_catalog_manifest(Path::new(&args[0]),Path::new(&args[1]),generation)?;
        println!("owner={}",hex(owner.as_bytes()));
        println!("manifest={}",hex(&manifest.encode()));
        println!("signature={}",hex(&signature.to_bytes()));
        Ok(())
    })();
    match result{
        Ok(())=>ExitCode::SUCCESS,
        Err(e)=>{eprintln!("Cannot prepare catalog manifest: {e}");ExitCode::FAILURE}
    }
}
