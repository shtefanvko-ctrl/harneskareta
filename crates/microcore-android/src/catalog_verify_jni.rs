//! Stage for microcore-android. Register under target_os=android in lib.rs.
use jni::{JNIEnv,objects::{JByteArray,JClass,JString},sys::{jlong,jstring}};
use std::ptr;
#[allow(unsafe_code)]
#[no_mangle]
pub extern "system" fn Java_org_microcore_genesis_lab_CatalogReceipt_nativeVerify(
 mut env:JNIEnv,_class:JClass,manifest:JByteArray,signature:JByteArray,pinned:JString,
 prior_generation:jlong,prior_digest:JString)->jstring{
 let result=std::panic::catch_unwind(std::panic::AssertUnwindSafe(||->Option<String>{
  let n=env.get_array_length(&manifest).ok()?;
  if n<=0||n>8192||env.get_array_length(&signature).ok()?!=64{return None;}
  let bytes=env.convert_byte_array(&manifest).ok()?;let sig=env.convert_byte_array(&signature).ok()?;
  let pinned:String=env.get_string(&pinned).ok()?.into();
  let prior:String=env.get_string(&prior_digest).ok()?.into();
  microcore::catalog_verify_wire::verify_receipt(&bytes,&sig,&pinned,prior_generation,&prior)
 })).ok().flatten();
 match result.and_then(|s|env.new_string(s).ok()){Some(s)=>s.into_raw(),None=>ptr::null_mut()}
}
