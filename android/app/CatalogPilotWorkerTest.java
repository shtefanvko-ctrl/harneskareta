package org.microcore.genesis.lab;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
final class CatalogPilotWorkerTest{
 static void check(boolean b){if(!b)throw new AssertionError();}
 interface Call{void run()throws IOException;}
 static void refused(Call c)throws IOException{try{c.run();throw new AssertionError("expected refusal");}catch(IOException good){}}
 static final String OWNER=CatalogReceiptTest.hex('a');
 static final CatalogNetworkLease.Route ROUTE=new CatalogNetworkLease.Route(1,1,"192.168.1.11","192.168.1.10:9934",true);
 static class Session implements CatalogPilotWorker.Session{
  final CatalogMeteredGate gate=new CatalogMeteredGate(ROUTE,OWNER);
  CatalogReceipt r;boolean signal,failClose;int steps,closes;
  public CatalogMeteredGate.Display display()throws IOException{return gate.display(ROUTE,r);}
  public void metadata(CatalogMeteredGate.Display d)throws IOException{gate.grantMetadata(d,ROUTE);}
  public void payload(CatalogMeteredGate.Display d)throws IOException{gate.grantPayload(d,ROUTE,r);}
  public CatalogProgress step()throws IOException{
   steps++;check(!signal);if(r==null){
    if(!gate.consumeMetadata(ROUTE,null))throw new IOException("metadata not consented");
    r=CatalogReceipt.parseNative(CatalogReceiptTest.fixture(1,OWNER,CatalogReceiptTest.hex('b')));gate.adopted(r);
   }else if(!gate.allowsPayload(ROUTE,r))throw new IOException("payload not consented");
   return new CatalogProgress(CatalogDownloadController.State.MANIFEST,r.generation,0,0,1);
  }
  public CatalogReceipt currentReceipt(){return r;}
  public void signal(){signal=true;gate.invalidate();}
  public void closeChecked()throws IOException{closes++;if(failClose)throw new IOException("unconfirmed");}
 }
 public static void main(String[] args)throws Exception{
  Session s=new Session();CatalogPilotWorker w=new CatalogPilotWorker(route->{check(ROUTE.peerSocket.equals(route));return s;});
  refused(w::step);CatalogPilotWorker.Choice first=w.prepare(ROUTE.peerSocket);check(first.generation==0&&first.total==0&&first.starterBytes==0&&!first.manifestVerified&&s.steps==0);
  // Worker may not fetch metadata on metered route absent explicit grant.
  refused(w::step);refused(()->w.consent(first.ticket,false));
  CatalogPilotWorker.Choice meta=w.display();w.consent(meta.ticket,false);refused(()->w.consent(meta.ticket,false));
  check(w.step().generation==1);CatalogPilotWorker.Choice data=w.display();check(data.generation==1&&data.total>0&&data.starterBytes>0&&data.starterBytes<data.total&&data.manifestVerified);
  refused(w::step);final long stale=data.ticket;refused(()->w.consent(stale,true));data=w.display();w.consent(data.ticket,true);check(w.step().generation==1);
  // A durable cached receipt alone, or a changed receipt after previous metadata,
  // never grants payload without freshly verified exact manifest in this ceremony.
  CatalogReceipt changed=CatalogReceipt.parseNative(CatalogReceiptTest.fixture(2,OWNER,CatalogReceiptTest.hex('c')));
  s.r=changed;s.gate.adopted(changed);CatalogPilotWorker.Choice newer=w.display();
  check(!newer.manifestVerified);refused(()->w.consent(newer.ticket,true));
  w.checkedRetire();check(s.signal&&s.closes==1);refused(w::step);
  Session cached=new Session();cached.r=changed;cached.gate.adopted(changed);
  CatalogPilotWorker cachePilot=new CatalogPilotWorker(route->cached);CatalogPilotWorker.Choice cacheView=cachePilot.prepare(ROUTE.peerSocket);
  check(cacheView.generation==2&&!cacheView.manifestVerified);refused(()->cachePilot.consent(cacheView.ticket,true));cachePilot.checkedRetire();

  Session bad=new Session();bad.failClose=true;CatalogPilotWorker poisoned=new CatalogPilotWorker(route->bad);poisoned.prepare(ROUTE.peerSocket);
  refused(poisoned::checkedRetire);refused(poisoned::checkedRetire);refused(()->poisoned.prepare(ROUTE.peerSocket));
  CatalogPilotWorker unknown=new CatalogPilotWorker(route->{throw new CatalogPilotWorker.UncertainSetup(new IOException("setup cleanup"));});
  refused(()->unknown.prepare(ROUTE.peerSocket));refused(unknown::checkedRetire);
  // Cancel before factory returns, so even a newly constructed worker is retired.
  CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
  Session slow=new Session();CatalogPilotWorker concurrent=new CatalogPilotWorker(route->{entered.countDown();try{release.await();}catch(InterruptedException e){throw new IOException(e);}return slow;});
  AtomicReference<Throwable> failure=new AtomicReference<>();
  Thread t=new Thread(()->{try{concurrent.prepare(ROUTE.peerSocket);failure.set(new AssertionError("cancelled prepare succeeded"));}catch(IOException expected){}catch(Throwable e){failure.set(e);}});
  t.start();entered.await();concurrent.signal();release.countDown();t.join(3000);check(!t.isAlive()&&failure.get()==null&&slow.signal&&slow.closes==1);
  refused(()->concurrent.prepare(ROUTE.peerSocket));
  System.out.println("PASS passive prepare, exact one-use metered preview, stale consent rejection, checked retirement, poisoned setup/close, cancel during factory");
 }
}
