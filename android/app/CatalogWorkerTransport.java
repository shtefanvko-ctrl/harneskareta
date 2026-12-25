package org.microcore.genesis.lab;
import java.io.IOException;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** A passive, single-worker transport factory for the dedicated catalog process.
 * No component constructs it in H3A. UI grants are ephemeral and must originate
 * in an explicit displayed choice. The controller remains a separate gate.
 */
final class CatalogWorkerTransport implements CatalogDownloadController.Factory,AutoCloseable {
 interface ReceiptSource {CatalogReceipt current()throws IOException;}
 interface NativeSession extends CatalogNetworkLease.Endpoint,CatalogSessionRotator.Session {void cancel();}
 interface NativeFactory {NativeSession create(CatalogReceipt prior)throws IOException;}
 // Process lifetime: no second owner after ambiguous open, close or unbind.
 private static final AtomicReference<CatalogWorkerTransport> PROCESS=new AtomicReference<>();
 private final CatalogNetworkLease.Platform platform;
 private final CatalogNetworkLease.Route pinned;
 private final CatalogMeteredGate gate;
 private final ReceiptSource receipts;
 private final NativeFactory nativeFactory;
 private final CatalogSessionRotator.Clock clock;
 private final AtomicBoolean invalid=new AtomicBoolean();
 private final AtomicReference<NativeSession> activeNative=new AtomicReference<>();
 private CatalogReceipt current;
 private CatalogSessionRotator transport;
 private boolean closed,poisoned;
 private CatalogWorkerTransport(CatalogNetworkLease.Platform platform,CatalogNetworkLease.Route pinned,
  String owner,ReceiptSource receipts,NativeFactory factory,CatalogSessionRotator.Clock clock,boolean explicitAll)throws IOException{
  this.platform=Objects.requireNonNull(platform);this.pinned=Objects.requireNonNull(pinned);
  this.receipts=Objects.requireNonNull(receipts);nativeFactory=Objects.requireNonNull(factory);
  this.clock=Objects.requireNonNull(clock);gate=new CatalogMeteredGate(pinned,owner,explicitAll);
  syncReceipt();
 }
 static CatalogWorkerTransport claim(CatalogNetworkLease.Platform p,CatalogNetworkLease.Route r,String owner,
  ReceiptSource source,NativeFactory f,CatalogSessionRotator.Clock clock)throws IOException{
  return claim(p,r,owner,source,f,clock,false);
 }
 static CatalogWorkerTransport claim(CatalogNetworkLease.Platform p,CatalogNetworkLease.Route r,String owner,
  ReceiptSource source,NativeFactory f,CatalogSessionRotator.Clock clock,boolean explicitAll)throws IOException{
  if(!p.dedicatedProcess()||r==null||!r.same(p.current()))throw new IOException("catalog route unavailable");
  CatalogWorkerTransport w=new CatalogWorkerTransport(p,r,owner,source,f,clock,explicitAll);
  if(!PROCESS.compareAndSet(null,w))throw new IOException("catalog worker already held or poisoned");
  return w;
 }
 private static boolean same(CatalogReceipt a,CatalogReceipt b){return a==null?b==null:a.same(b);}
 private void syncReceipt()throws IOException{
  CatalogReceipt next=receipts.current();
  if(!same(current,next)){gate.adopted(next);current=next;}
 }
 private CatalogNetworkLease.Route route()throws IOException{
  if(closed||invalid.get()||poisoned)throw new IOException("catalog worker unavailable");
  CatalogNetworkLease.Route now=platform.current();
  if(!platform.dedicatedProcess()||!pinned.same(now)){invalidate();throw new IOException("catalog route lost");}
  return now;
 }
 CatalogDownloadController.Network network(){
  try{return route().metered?CatalogDownloadController.Network.METERED:CatalogDownloadController.Network.UNMETERED;}
  catch(IOException|RuntimeException e){return CatalogDownloadController.Network.OFFLINE;}
 }
 synchronized CatalogMeteredGate.Display display()throws IOException{
  syncReceipt();return gate.display(route(),current);
 }
 synchronized void grantMetadata(CatalogMeteredGate.Display d)throws IOException{
  syncReceipt();gate.grantMetadata(d,route());
 }
 synchronized void grantPayload(CatalogMeteredGate.Display d,CatalogReceipt receipt)throws IOException{
  grantPayload(d,receipt,CatalogPayloadScope.FULL);
 }
 synchronized void grantPayload(CatalogMeteredGate.Display d,CatalogReceipt receipt,CatalogPayloadScope scope)throws IOException{
  syncReceipt();gate.grantPayload(d,route(),receipt,scope);
 }
 // Network callbacks call this without waiting for an active native exchange.
 void invalidate(){
  invalid.set(true);gate.invalidate();
  NativeSession n=activeNative.get();if(n!=null)n.cancel();
 }
 synchronized void revokePayload(){gate.revokePayload();}
 private void payload(CatalogReceipt expected,String id)throws IOException{
  syncReceipt();if(!same(current,expected)||!gate.allowsPayload(route(),expected,id))
   throw new IOException("catalog payload consent required");
 }
 private CatalogSessionRotator.Session openSession()throws IOException{
  syncReceipt();CatalogNetworkLease.Route approved=route();
  if(!gate.consumeMetadata(approved,current))throw new IOException("catalog metadata consent required");
  // Native availability before Java bind; native route record must also be verified before any socket opens.
  NativeSession n=nativeFactory.create(current);
  CatalogNetworkLease lease=new CatalogNetworkLease(platform,n);
  if(!activeNative.compareAndSet(null,n)){poisoned=true;throw new IOException("catalog endpoint still present");}
  try{
   route();lease.bind(approved,true);route();lease.open();lease.guard();route();
  }catch(IOException|RuntimeException ex){
   if(lease.state()!=CatalogNetworkLease.State.POISONED)try{lease.release();}catch(IOException|RuntimeException e){poisoned=true;ex.addSuppressed(e);}
   else poisoned=true;
   if(!poisoned)activeNative.compareAndSet(n,null);
   throw new IOException("catalog session open refused",ex);
  }
  return new CatalogSessionRotator.Session(){
   private boolean ended;
   public CatalogSessionRotator.SignedEnvelope manifest()throws IOException{
    if(ended)throw new IOException("catalog session closed");
    route();lease.guard();CatalogSessionRotator.SignedEnvelope e=n.manifest();lease.guard();route();return e;
   }
   public byte[] chunk(long generation,CatalogReceipt.Entry entry,long offset,int length)throws IOException{
    if(ended)throw new IOException("catalog session closed");
    syncReceipt();CatalogReceipt expected=current;
    if(expected==null||expected.generation!=generation||!expected.entries.containsKey(entry.spec.id))throw new IOException("catalog snapshot changed");
    CatalogReceipt.Entry exact=expected.entries.get(entry.spec.id);
    if(!exact.digest.equals(entry.digest)||exact.size!=entry.size)throw new IOException("catalog entry changed");
    payload(expected,entry.spec.id);lease.guard();
    if(!gate.reservePayload(route(),expected,entry.spec.id,length))throw new IOException("payload budget or scope refused");
    byte[] b=n.chunk(generation,entry,offset,length);
    lease.guard();payload(expected,entry.spec.id);return b;
   }
   public void closeChecked()throws IOException{
    if(ended)return;ended=true;
    try{lease.release();if(!activeNative.compareAndSet(n,null))throw new IOException("catalog endpoint ownership changed");}
    catch(IOException|RuntimeException e){poisoned=true;invalidate();throw new IOException("catalog lease shutdown unconfirmed",e);}
   }
  };
 }
 @Override public synchronized CatalogDownloadController.Transport open()throws IOException{
  route();if(transport!=null)throw new IOException("catalog transport still active");
  CatalogSessionRotator rotate=new CatalogSessionRotator(this::openSession,clock,this::invalidate);
  transport=rotate;
  return new CatalogDownloadController.Transport(){
   private boolean ended;
   public CatalogTrustStore.Envelope manifest()throws IOException{
    synchronized(CatalogWorkerTransport.this){if(ended)throw new IOException("catalog transport closed");return rotate.manifest();}
   }
   public byte[] chunk(long generation,CatalogReceipt.Entry e,long offset,int len)throws IOException{
    synchronized(CatalogWorkerTransport.this){if(ended)throw new IOException("catalog transport closed");syncReceipt();
     CatalogReceipt r=current;if(r==null||r.generation!=generation)throw new IOException("catalog receipt changed");
     payload(r,e.spec.id);return rotate.chunk(generation,e,offset,len);}
   }
   public void close(){
    synchronized(CatalogWorkerTransport.this){if(ended)return;ended=true;rotate.close();if(transport==rotate)transport=null;}
   }
  };
 }
 /** A successful return proves the owned endpoint and lease retired. */
 synchronized void closeChecked()throws IOException{
  if(closed){if(poisoned)throw new IOException("catalog worker shutdown unconfirmed");return;}
  closed=true;gate.invalidate();
  try{if(transport!=null){transport.close();transport=null;}}
  catch(RuntimeException e){poisoned=true;throw new IOException("catalog worker shutdown unconfirmed",e);}
  if(activeNative.get()!=null)poisoned=true;
  if(poisoned||!PROCESS.compareAndSet(this,null)){
   poisoned=true;throw new IOException("catalog worker shutdown unconfirmed");
  }
 }
 @Override public void close(){try{closeChecked();}catch(IOException ignored){/* retained poisoned process owner */}}
}
