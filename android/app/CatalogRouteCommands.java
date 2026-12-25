package org.microcore.genesis.lab;
import java.io.IOException;
/** Serialized private process command router. Never constructs a network worker. */
final class CatalogRouteCommands {
 interface Factory {CatalogPilotLifecycle open()throws IOException;}
 static final class Request{
  final long epoch;final byte[] challenge;
  Request(long n,byte[] b){epoch=n;challenge=b.clone();}
 }
 static final class Preview{
  final long epoch;final String route;final int seconds;
  Preview(long n,String r,int s){epoch=n;route=r;seconds=s;}
 }
 private static final class Signal{final Object owner;final CatalogPilotLifecycle pilot;Signal(Object o,CatalogPilotLifecycle p){owner=o;pilot=p;}}
 private volatile Signal signal;
 private final Factory factory;
 private Object owner;
 private CatalogPilotLifecycle pilot;
 private CatalogPilotRouteFlow.Challenge pending;
 private CatalogPilotRouteFlow.Display preview;
 private long epoch;
 private boolean poisoned;
 CatalogRouteCommands(Factory factory){this.factory=factory;}
 private void check(Object caller,long ticket)throws IOException{
  if(poisoned||pilot==null||caller==null||!caller.equals(owner)||ticket!=epoch)throw new IOException("stale catalog command");
 }
 synchronized Request begin(Object caller)throws IOException{
  if(poisoned||caller==null||(owner!=null&&!owner.equals(caller)))throw new IOException("catalog route busy");
  if(epoch==Long.MAX_VALUE)throw new IOException("catalog epoch exhausted");
  if(pilot==null){pilot=factory.open();owner=caller;signal=new Signal(owner,pilot);}
  epoch++;pending=null;preview=null;
  try{pending=pilot.begin();return new Request(epoch,pending.bytes());}
  catch(IOException|RuntimeException e){close();throw new IOException("catalog challenge refused",e);}
 }
 synchronized Preview review(Object caller,long ticket,byte[] response)throws IOException{
  check(caller,ticket);
  try{preview=pilot.review(pending,response);return new Preview(epoch,preview.route,preview.seconds);}
  catch(IOException|RuntimeException e){close();throw new IOException("catalog response refused",e);}
 }
 synchronized String confirm(Object caller,long ticket)throws IOException{
  check(caller,ticket);
  try{String route=pilot.confirm(preview);pending=null;preview=null;return route;}
  catch(IOException|RuntimeException e){close();throw new IOException("catalog confirmation refused",e);}
 }
 synchronized CatalogPilotWorker.Choice prepareWorker(Object caller,long ticket)throws IOException{check(caller,ticket);return pilot.prepareWorker();}
 synchronized CatalogPilotWorker.Choice workerDisplay(Object caller,long ticket)throws IOException{check(caller,ticket);return pilot.workerDisplay();}
 synchronized void workerConsent(Object caller,long ticket,long choice,boolean payload)throws IOException{check(caller,ticket);pilot.workerConsent(choice,payload);}
 synchronized void workerConsent(Object caller,long ticket,long choice,boolean payload,CatalogPayloadScope scope)throws IOException{check(caller,ticket);pilot.workerConsent(choice,payload,scope);}
 synchronized CatalogProgress workerStep(Object caller,long ticket)throws IOException{check(caller,ticket);return pilot.workerStep();}
 void signalDisconnected(Object caller){Signal s=signal;if(s!=null&&s.owner==caller)s.pilot.signalWorker();}
 synchronized void cancel(Object caller,long ticket)throws IOException{check(caller,ticket);close();}
 synchronized void disconnected(Object caller)throws IOException{if(owner!=null&&owner.equals(caller))close();}
 synchronized void close()throws IOException{
  pending=null;preview=null;
  if(poisoned)throw new IOException("catalog shutdown unconfirmed");
  if(pilot!=null)try{pilot.close();}catch(IOException|RuntimeException e){poisoned=true;throw new IOException("catalog shutdown unconfirmed",e);}
  pilot=null;owner=null;signal=null;
 }
 synchronized boolean owns(Object caller){return caller!=null&&caller.equals(owner);}
}
