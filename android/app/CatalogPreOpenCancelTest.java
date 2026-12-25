package org.microcore.genesis.lab;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
final class CatalogPreOpenCancelTest {
 static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
 static class Fake implements CatalogCheckedNative.Bridge {
  final AtomicLong issued=new AtomicLong(),cancelled=new AtomicLong();final CountDownLatch entered=new CountDownLatch(1),cancelReceived=new CountDownLatch(1);
  public boolean available(){return true;}
  public long reserve(){return issued.incrementAndGet();}
  public boolean cancelAttempt(long ticket){
   if(ticket<=0||ticket!=issued.get())return false;
   boolean first=cancelled.getAndAccumulate(ticket,Math::max)<ticket;
   if(first)cancelReceived.countDown();return first;
  }
  public long open(long ticket,String state,String owner,String route,String local,long network,long prior,String digest,String approval){
   entered.countDown();
   try{check(cancelReceived.await(2,TimeUnit.SECONDS),"native cancellation not signalled during open");}catch(InterruptedException e){Thread.currentThread().interrupt();return 0;}
   return cancelled.get()>=ticket?0:17;
  }
  public byte[] manifest(long h){throw new AssertionError("no manifest on cancelled open");}
  public byte[] chunk(long h,long g,String id,String d,long o,int n){throw new AssertionError("no payload");}
  public boolean cancel(long h){throw new AssertionError("session handle not yet assigned");}
  public boolean close(long h){throw new AssertionError("no returned native session");}
 }
 public static void main(String[] args)throws Exception{
  Fake fake=new Fake();String a=new String(new char[64]).replace('\0','a'),b=new String(new char[64]).replace('\0','b');
  CatalogCheckedNative n=new CatalogCheckedNative("/private/fixture",a,null,b,fake);
  CatalogNetworkLease.Route route=new CatalogNetworkLease.Route(1,1,"192.168.1.2","192.168.1.1:9934",false);
  AtomicReference<Throwable> failure=new AtomicReference<>();
  Thread work=new Thread(()->{try{n.openChecked(route);failure.set(new AssertionError("open returned despite cancellation"));}catch(IOException expected){}catch(Throwable e){failure.set(e);}});
  work.start();check(fake.entered.await(2,TimeUnit.SECONDS),"open not entered");
  n.cancel();work.join(3000);check(!work.isAlive(),"cancel blocked on open");check(failure.get()==null,"worker: "+failure.get());
  CatalogCheckedNative next=new CatalogCheckedNative("/private/fixture",a,null,b,fake);
  n.cancel();check(fake.issued.get()==2&&fake.cancelled.get()==1,"stale cancellation affected new ticket");
  next.cancel();check(fake.cancelled.get()==2,"new ticket cancellation failed");
  Fake refused=new Fake(){
   int calls;
   @Override public long open(long ticket,String state,String owner,String peer,String local,long network,long prior,String digest,String approval){
    calls++;check(calls==1,"same attempt reached JNI twice");return 0;
   }
  };
  CatalogCheckedNative one=new CatalogCheckedNative("/private/fixture",a,null,b,refused);
  for(int i=0;i<2;i++){boolean denied=false;try{one.openChecked(route);}catch(IOException e){denied=true;}check(denied,"bad open accepted");}
  System.out.println("PASS pre-handle cancellation, stale ticket isolation and one-use attempt");
 }
}
