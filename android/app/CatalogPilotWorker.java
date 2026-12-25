package org.microcore.genesis.lab;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;
/** Serial worker owned by one route ceremony; signal() callable without its monitor. */
final class CatalogPilotWorker implements CatalogPilotRouteFlow.Retire {
 interface Factory{Session open(String exactRoute)throws IOException;}
 static final class UncertainSetup extends IOException{UncertainSetup(Throwable cause){super("worker setup retirement unconfirmed",cause);}}
 interface Session{
  CatalogMeteredGate.Display display()throws IOException;
  void metadata(CatalogMeteredGate.Display d)throws IOException;
  void payload(CatalogMeteredGate.Display d)throws IOException;
  default void payload(CatalogMeteredGate.Display d,CatalogPayloadScope scope)throws IOException{if(scope!=CatalogPayloadScope.FULL)throw new IOException("scope unsupported");payload(d);}
  CatalogProgress step()throws IOException;
  CatalogReceipt currentReceipt()throws IOException;
  void signal();
  void closeChecked()throws IOException;
 }
 static final class Choice{
  final long ticket;final CatalogNetworkLease.Route route;final long generation,total,starterBytes,obdBytes,geoBytes;
  final String digest;final boolean manifestVerified;
  Choice(long ticket,CatalogMeteredGate.Display d,CatalogReceipt verified){
   this.ticket=ticket;route=d.route;CatalogReceipt r=d.receipt;
   generation=r==null?0:r.generation;digest=r==null?"":r.digest;manifestVerified=r!=null&&r.same(verified);
   long sum=0;if(r!=null)for(CatalogReceipt.Entry e:r.entries.values())sum=Math.addExact(sum,e.size);total=sum;starterBytes=r==null?0:CatalogPayloadScope.SEED.bytes(r);obdBytes=r==null?0:CatalogPayloadScope.OBD.bytes(r);geoBytes=r==null?0:CatalogPayloadScope.GEO.bytes(r);
  }
 }
 private final Factory factory;
 private final AtomicBoolean cancelled=new AtomicBoolean();
 private volatile Session session;
 private CatalogMeteredGate.Display displayed;
 private long generation;
 private String route;
 private volatile boolean poisoned;
 private CatalogReceipt manifestSeen;
 CatalogPilotWorker(Factory f){factory=f;}
 private void check()throws IOException{if(poisoned||cancelled.get())throw new IOException("catalog worker unavailable");}
 synchronized Choice prepare(String exactRoute)throws IOException{
  check();if(session!=null&&!exactRoute.equals(route))throw new IOException("worker route changed");
  if(session==null){
   Session s;try{s=factory.open(exactRoute);}catch(UncertainSetup e){poisoned=true;throw e;}if(s==null)throw new IOException("worker not created");
   session=s;route=exactRoute;manifestSeen=null;
   if(cancelled.get()){signal();checkedRetire();throw new IOException("worker cancelled while creating");}
  }
  return display();
 }
 synchronized Choice display()throws IOException{
  check();Session s=session;if(s==null||generation==Long.MAX_VALUE)throw new IOException("no worker");
  displayed=s.display();return new Choice(++generation,displayed,manifestSeen);
 }
 synchronized void consent(long ticket,boolean payload)throws IOException{
  consent(ticket,payload,payload?CatalogPayloadScope.FULL:null);
 }
 synchronized void consent(long ticket,boolean payload,CatalogPayloadScope scope)throws IOException{
  if(payload!=(scope!=null))throw new IOException("consent scope mismatch");
  check();if(session==null||displayed==null||generation!=ticket)throw new IOException("stale worker consent");
  CatalogMeteredGate.Display d=displayed;displayed=null;
  if(payload){if(d.receipt==null||!d.receipt.same(manifestSeen))throw new IOException("fresh signed manifest required");session.payload(d,scope);}else session.metadata(d);
 }
 synchronized CatalogProgress step()throws IOException{
  check();if(session==null)throw new IOException("no worker");
  // Any displayed consent may be stale after a controller operation.
  displayed=null;CatalogProgress p=session.step();
  if(p.state==CatalogDownloadController.State.MANIFEST){
   CatalogReceipt checked=session.display().receipt;
   if(checked==null||checked.generation!=p.generation||!checked.same(session.currentReceipt())){manifestSeen=null;throw new IOException("fresh receipt readback refused");}
   manifestSeen=checked;
  }
  return p;
 }
 void signal(){cancelled.set(true);Session s=session;if(s!=null)try{s.signal();}catch(RuntimeException e){poisoned=true;}}
 @Override public synchronized void checkedRetire()throws IOException{
  displayed=null;manifestSeen=null;if(poisoned)throw new IOException("worker shutdown unconfirmed");
  Session s=session;if(s==null)return;
  try{s.signal();s.closeChecked();session=null;route=null;}
  catch(IOException|RuntimeException e){poisoned=true;throw new IOException("worker shutdown unconfirmed",e);}
 }
}
