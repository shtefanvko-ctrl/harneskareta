//! Candidate JNI bridge. No native socket operation.
use jni::{JNIEnv,objects::{JByteArray,JClass,JString},sys::{jboolean,jbyteArray,jstring,JNI_TRUE,JNI_FALSE}};
use std::{path::Path,ptr};
use microcore::catalog_route_authority as authority;
fn string(env:&mut JNIEnv,s:&JString,limit:usize)->Option<String>{
 let v:String=env.get_string(s).ok()?.into();if v.len()>limit{return None;}Some(v)
}
#[allow(unsafe_code)]
#[no_mangle]
pub extern "system" fn Java_org_microcore_genesis_lab_CatalogRouteApproval_nativeChallenge(mut env:JNIEnv,_class:JClass,state:JString,owner:JString)->jbyteArray{
 let v=std::panic::catch_unwind(std::panic::AssertUnwindSafe(||{
  let state=string(&mut env,&state,4096)?;let owner=string(&mut env,&owner,64)?;
  authority::challenge(Path::new(&state),&owner).ok()
 })).ok().flatten();
 let result=v.and_then(|b|env.byte_array_from_slice(&b).ok());if result.is_none(){authority::revoke();}
 result.map_or(ptr::null_mut(),JByteArray::into_raw)
}
#[allow(unsafe_code)]
#[no_mangle]
pub extern "system" fn Java_org_microcore_genesis_lab_CatalogRouteApproval_nativeAccept(mut env:JNIEnv,_class:JClass,state:JString,signed:JByteArray)->jstring{
 let v=std::panic::catch_unwind(std::panic::AssertUnwindSafe(||{
  let state=string(&mut env,&state,4096)?;
  if env.get_array_length(&signed).ok()!=Some(176){authority::revoke();return None;}
  let b=env.convert_byte_array(&signed).ok()?;authority::accept(Path::new(&state),&b).ok()
 })).ok().flatten();
 let result=v.and_then(|r|env.new_string(r).ok());if result.is_none(){authority::revoke();}
 result.map_or(ptr::null_mut(),JString::into_raw)
}
#[allow(unsafe_code)]
#[no_mangle]
pub extern "system" fn Java_org_microcore_genesis_lab_CatalogRouteApproval_nativeApprovalToken(mut env:JNIEnv,_class:JClass,state:JString,owner:JString,route:JString)->jstring{
 let v=std::panic::catch_unwind(std::panic::AssertUnwindSafe(||{
  let state=string(&mut env,&state,4096)?;let owner=string(&mut env,&owner,64)?;let route=string(&mut env,&route,21)?;
  let n=authority::approved(Path::new(&state),&owner,&route).ok()?;
  Some(n.iter().map(|x|format!("{x:02x}")).collect::<String>())
 })).ok().flatten();
 v.and_then(|s|env.new_string(s).ok()).map_or(ptr::null_mut(),JString::into_raw)
}

#[allow(unsafe_code)]
#[no_mangle]
pub extern "system" fn Java_org_microcore_genesis_lab_CatalogRouteApproval_nativeRevoke(_env:JNIEnv,_class:JClass)->jboolean{
 match std::panic::catch_unwind(authority::revoke_checked){Ok(Ok(()))=>JNI_TRUE,_=>JNI_FALSE}
}
