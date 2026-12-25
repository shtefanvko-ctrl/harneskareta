//! Narrow H3B Android bridge candidate. Dynamic readback avoids a load-time
//! dependency on API31 symbol on Android 9–11. Missing symbol fails closed.
use jni::{JNIEnv,objects::{JByteArray,JClass,JString},sys::{jlong,jint,jboolean,jbyteArray,JNI_FALSE,JNI_TRUE}};
use std::{ffi::{c_char,c_int,c_void},path::Path,ptr,sync::OnceLock};
use microcore::catalog_client_registry as registry;
type GetNetwork=unsafe extern "C" fn(*mut u64)->c_int;
#[allow(unsafe_code)]
mod platform {
 use super::*;
 #[link(name="dl")]
 extern "C"{fn dlopen(name:*const c_char,flags:c_int)->*mut c_void;fn dlsym(handle:*mut c_void,name:*const c_char)->*mut c_void;fn dlclose(handle:*mut c_void)->c_int;}
 static GET:OnceLock<Option<GetNetwork>>=OnceLock::new();
 fn lookup()->Option<GetNetwork>{
  // RTLD_NOW|RTLD_LOCAL: keep successful libandroid handle for process life.
  unsafe{
   let lib=dlopen(b"libandroid.so\0".as_ptr().cast(),2);if lib.is_null(){return None;}
   let ptr=dlsym(lib,b"android_getprocnetwork\0".as_ptr().cast());
   if ptr.is_null(){dlclose(lib);return None;}
   Some(std::mem::transmute::<*mut c_void,GetNetwork>(ptr))
  }
 }
 pub fn available()->bool{GET.get_or_init(lookup).is_some()}
 pub fn bound(expected:u64)->bool{
  if expected==0{return false;}
  let Some(f)=*GET.get_or_init(lookup)else{return false;};let mut actual=0u64;
  // Available only API31+. Exact process handle, no network selection here.
  unsafe{f(&mut actual)==0&&actual==expected}
 }
}
fn string(env:&mut JNIEnv,s:&JString,limit:usize)->Option<String>{
 let v:String=env.get_string(s).ok()?.into();if v.len()>limit{return None;}Some(v)
}
fn handle(h:jlong)->Option<u64>{(h>0).then_some(h as u64)}
fn truth(v:bool)->jboolean{if v{JNI_TRUE}else{JNI_FALSE}}
#[allow(unsafe_code)]
#[no_mangle]
pub extern "system" fn Java_org_microcore_genesis_lab_CatalogCheckedNative_nativeAvailable(_env:JNIEnv,_class:JClass)->jboolean{
 truth(std::panic::catch_unwind(platform::available).unwrap_or(false))
}
#[allow(unsafe_code)]
#[no_mangle]
pub extern "system" fn Java_org_microcore_genesis_lab_CatalogCheckedNative_nativeReserveAttempt(_env:JNIEnv,_class:JClass)->jlong{
 std::panic::catch_unwind(registry::reserve_attempt).ok().and_then(Result::ok).map_or(0,|t|t as jlong)
}
#[allow(unsafe_code)]
#[no_mangle]
pub extern "system" fn Java_org_microcore_genesis_lab_CatalogCheckedNative_nativeCancelAttempt(_env:JNIEnv,_class:JClass,t:jlong)->jboolean{
 truth(handle(t).is_some_and(registry::cancel_attempt))
}
#[allow(unsafe_code)]
#[no_mangle]
pub extern "system" fn Java_org_microcore_genesis_lab_CatalogCheckedNative_nativeOpen(
 mut env:JNIEnv,_class:JClass,attempt:jlong,state:JString,owner:JString,route:JString,local:JString,network:jlong,prior:jlong,digest:JString,approval:JString)->jlong{
 std::panic::catch_unwind(std::panic::AssertUnwindSafe(||->Option<u64>{
  let state=string(&mut env,&state,4096)?;let owner=string(&mut env,&owner,64)?;
  let route=string(&mut env,&route,21)?;let local=string(&mut env,&local,15)?;let digest=string(&mut env,&digest,64)?;let approval=string(&mut env,&approval,64)?;
  registry::open_session(handle(attempt)?,Path::new(&state),&owner,&route,&local,network as u64,prior,&digest,&approval,platform::bound).ok()
 })).ok().flatten().map_or(0,|h|h as jlong)
}
#[allow(unsafe_code)]
#[no_mangle]
pub extern "system" fn Java_org_microcore_genesis_lab_CatalogCheckedNative_nativeManifest(
 env:JNIEnv,_class:JClass,h:jlong)->jbyteArray{
 let v=std::panic::catch_unwind(||registry::manifest(handle(h)?).ok()).ok().flatten();
 v.and_then(|b|env.byte_array_from_slice(&b).ok()).map_or(ptr::null_mut(),JByteArray::into_raw)
}
#[allow(unsafe_code)]
#[no_mangle]
pub extern "system" fn Java_org_microcore_genesis_lab_CatalogCheckedNative_nativeChunk(
 mut env:JNIEnv,_class:JClass,h:jlong,generation:jlong,id:JString,digest:JString,offset:jlong,length:jint)->jbyteArray{
 let v=std::panic::catch_unwind(std::panic::AssertUnwindSafe(||->Option<Vec<u8>>{
  if generation<=0||offset<0||length<=0||length>65536{return None;}
  let id=string(&mut env,&id,64)?;let digest=string(&mut env,&digest,64)?;
  registry::chunk(handle(h)?,generation as u64,&id,&digest,offset as u64,length as u32).ok()
 })).ok().flatten();
 v.and_then(|b|env.byte_array_from_slice(&b).ok()).map_or(ptr::null_mut(),JByteArray::into_raw)
}
#[allow(unsafe_code)]
#[no_mangle]
pub extern "system" fn Java_org_microcore_genesis_lab_CatalogCheckedNative_nativeCancel(_env:JNIEnv,_class:JClass,h:jlong)->jboolean{
 truth(handle(h).is_some_and(registry::cancel))
}
#[allow(unsafe_code)]
#[no_mangle]
pub extern "system" fn Java_org_microcore_genesis_lab_CatalogCheckedNative_nativeClose(_env:JNIEnv,_class:JClass,h:jlong)->jboolean{
 truth(std::panic::catch_unwind(||handle(h).is_some_and(|h|registry::close(h).is_ok())).unwrap_or(false))
}
