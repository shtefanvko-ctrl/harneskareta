package org.microcore.genesis.lab;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
/** JNI candidate; only one dedicated process lease may construct. No H3A activation.
 * Native registry requires existing identity and separately authenticated catalog route.
 */
final class CatalogCheckedNative implements CatalogWorkerTransport.NativeSession {
 private static native boolean nativeAvailable();
 private static native long nativeReserveAttempt();
 private static native boolean nativeCancelAttempt(long ticket);
 private static native long nativeOpen(long ticket,String state,String owner,String route,String local,long network,long prior,String digest,String approval);
 private static native byte[] nativeManifest(long h);
 private static native byte[] nativeChunk(long h,long generation,String id,String digest,long offset,int length);
 private static native boolean nativeCancel(long h);
 private static native boolean nativeClose(long h);
 interface Bridge {
  boolean available();
  long reserve();
  boolean cancelAttempt(long ticket);
  long open(long ticket,String state,String owner,String route,String local,long network,long prior,String digest,String approval);
  byte[] manifest(long h);
  byte[] chunk(long h,long generation,String id,String digest,long offset,int length);
  boolean cancel(long h);
  boolean close(long h);
 }
 private static final Bridge JNI=new Bridge(){
  public boolean available(){return nativeAvailable();}
  public long reserve(){return nativeReserveAttempt();}
  public boolean cancelAttempt(long ticket){return nativeCancelAttempt(ticket);}
  public long open(long ticket,String state,String owner,String route,String local,long network,long prior,String digest,String approval){return nativeOpen(ticket,state,owner,route,local,network,prior,digest,approval);}
  public byte[] manifest(long h){return nativeManifest(h);}
  public byte[] chunk(long h,long generation,String id,String digest,long offset,int length){return nativeChunk(h,generation,id,digest,offset,length);}
  public boolean cancel(long h){return nativeCancel(h);}
  public boolean close(long h){return nativeClose(h);}
 };
 private final String state,owner,approval;private final CatalogReceipt prior;
 private final Bridge bridge;private final long attempt;
 private final AtomicLong handle=new AtomicLong();private final AtomicBoolean cancelled=new AtomicBoolean(),started=new AtomicBoolean();
 CatalogCheckedNative(String state,String owner,CatalogReceipt prior,String approval)throws IOException{
  this(state,owner,prior,approval,JNI);
 }
 CatalogCheckedNative(String state,String owner,CatalogReceipt prior,String approval,Bridge bridge)throws IOException{
  if(state==null||state.isEmpty()||state.length()>4096||!CatalogDatasetSpec.digest(owner)||!CatalogDatasetSpec.digest(approval)||prior!=null&&!owner.equals(prior.owner))
   throw new IOException("invalid catalog identity");
  // API31 native process-binding readback is required for this pilot.
  // Missing symbol/library must be detected BEFORE the worker binds a network.
  try{
   if(bridge==null||!bridge.available())throw new IOException("native network readback unavailable");
   // Verify that the exact native cancellation symbol exists BEFORE binding.
   if(bridge.cancelAttempt(0))throw new IOException("native attempt gate invalid");
   attempt=bridge.reserve();if(attempt<=0)throw new IOException("native attempt refused");
  }catch(LinkageError|RuntimeException e){throw new IOException("native network readback unavailable",e);}
  this.state=state;this.owner=owner;this.prior=prior;this.approval=approval;this.bridge=bridge;
 }
 @Override public synchronized void openChecked(CatalogNetworkLease.Route route)throws IOException{
  if(cancelled.get()||handle.get()!=0||route.network==0||!started.compareAndSet(false,true))throw new IOException("catalog native lease unavailable");
  try{
   long h=bridge.open(attempt,state,owner,route.peerSocket,route.localIpv4,route.network,prior==null?0:prior.generation,prior==null?"":prior.digest,approval);
   if(h<=0)throw new IOException("catalog native open refused");
   handle.set(h);
   if(cancelled.get()){
    bridge.cancel(h);
    closeChecked();throw new IOException("catalog cancelled during open");
   }
  }catch(LinkageError|RuntimeException e){throw new IOException("catalog native open unavailable",e);}
 }
 private long active()throws IOException{long h=handle.get();if(cancelled.get()||h<=0)throw new IOException("catalog handle unavailable");return h;}
 @Override public synchronized CatalogSessionRotator.SignedEnvelope manifest()throws IOException{
  try{
   byte[] b=bridge.manifest(active());
   if(cancelled.get()||b==null||b.length<69||b.length>8260)throw new IOException("invalid catalog manifest");
   ByteBuffer buf=ByteBuffer.wrap(b);int len=buf.getInt();if(len<1||len>8192||b.length!=4+len+64)throw new IOException("invalid catalog manifest");
   byte[] wire=new byte[len],sig=new byte[64];buf.get(wire);buf.get(sig);return new CatalogSessionRotator.SignedEnvelope(wire,sig);
  }catch(LinkageError|RuntimeException e){throw new IOException("catalog native manifest unavailable",e);}
 }
 @Override public synchronized byte[] chunk(long generation,CatalogReceipt.Entry e,long offset,int length)throws IOException{
  if(generation<=0||e==null||offset<0||length<1||length>CatalogPartWriter.CHUNK||offset>e.size-length)throw new IOException("invalid catalog request");
  try{byte[] b=bridge.chunk(active(),generation,e.spec.id,e.digest,offset,length);
   if(cancelled.get()||b==null||b.length!=length)throw new IOException("catalog native chunk refused");return b;
  }catch(LinkageError|RuntimeException ex){throw new IOException("catalog native chunk unavailable",ex);}
 }
 /** Callback can signal without blocking the synchronized worker. */
 @Override public void cancel(){
  cancelled.set(true);
  // The ticket is known even while JNI open is blocked and handle==0.
  try{bridge.cancelAttempt(attempt);}catch(LinkageError|RuntimeException ignored){}
  long h=handle.get();if(h>0)try{bridge.cancel(h);}catch(LinkageError|RuntimeException ignored){}
 }
 @Override public synchronized void closeChecked()throws IOException{
  long h=handle.get();if(h<=0)throw new IOException("catalog endpoint not confirmed");
  try{if(!bridge.close(h))throw new IOException("catalog native shutdown unconfirmed");handle.set(0);}
  catch(LinkageError|RuntimeException e){throw new IOException("catalog native shutdown unavailable",e);}
 }
}
