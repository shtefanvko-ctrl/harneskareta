//! Future isolated Linux operator CLI, no implicit deployment.
use std::{ffi::OsString,path::Path,process::ExitCode};
pub fn run(args:&[OsString])->ExitCode{
 if args.len()!=5{eprintln!("Usage: microcore-node catalog-serve STATE SNAPSHOT PRIVATE_IPV4:PORT SIGNED_ENVELOPE SECONDS");return ExitCode::from(2);}
 let Some(address)=args[2].to_str() else{return ExitCode::from(2)};
 let Some(seconds)=args[4].to_str().and_then(|s|s.parse::<u64>().ok()) else{return ExitCode::from(2)};
 let result=(||{
  tokio::runtime::Builder::new_current_thread().enable_all().build()?.block_on(microcore::catalog_operator::serve_paired_window(
   Path::new(&args[0]),Path::new(&args[1]),address,Path::new(&args[3]),seconds))
 })();
 match result{
  Ok(report)=>{println!("CATALOG WINDOW CLOSED sessions={} requests={}",report.sessions,report.requests);ExitCode::SUCCESS}
  Err(e)=>{eprintln!("Catalog service refused: {e}");ExitCode::FAILURE}
 }
}
