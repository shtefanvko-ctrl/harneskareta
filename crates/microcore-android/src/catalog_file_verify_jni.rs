use jni::{JNIEnv,objects::{JClass,JString},sys::{jlong,jint,jstring}};
#[allow(unsafe_code)]
#[no_mangle]
pub extern "system" fn Java_org_microcore_genesis_lab_CatalogNativeFileVerifier_nativeVerifyStatus(
 mut env:JNIEnv,_class:JClass,path:JString,size:jlong,expected:JString)->jint{
 if size<=0{return -1;}
 let result=std::panic::catch_unwind(std::panic::AssertUnwindSafe(||->Option<i32>{
  let path:String=env.get_string(&path).ok()?.into();
  let expected:String=env.get_string(&expected).ok()?.into();
  if path.len()>4096||path.is_empty()||expected.len()!=64{return None;}
  Some(microcore::catalog_file_verify::verify_file(std::path::Path::new(&path),size as u64,&expected))
 })).ok().flatten();result.unwrap_or(-1)
}

#[allow(unsafe_code)]
#[no_mangle]
pub extern "system" fn Java_org_microcore_genesis_lab_CatalogNativeFileVerifier_nativeStamp(
 mut env:JNIEnv,_class:JClass,path:JString)->jstring{
 let result=std::panic::catch_unwind(std::panic::AssertUnwindSafe(||->Option<String>{
  let path:String=env.get_string(&path).ok()?.into();
  if path.is_empty()||path.len()>4096{return None;}
  microcore::catalog_file_verify::file_stamp(std::path::Path::new(&path))
 })).ok().flatten();
 match result.and_then(|s|env.new_string(s).ok()){Some(s)=>s.into_raw(),None=>std::ptr::null_mut()}
}
