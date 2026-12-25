package org.microcore.genesis.lab;
import java.io.IOException;
/** Owns the lifecycle lease for entire explicit route ceremony and worker.
 * On uncertain worker retirement or revoke, keep the lock, fail closed.
 * No way to recover by granting another route in this process.
 */
final class CatalogPilotLifecycle implements AutoCloseable{
 private final CatalogLifecycleGate.Lease lease;
 private final CatalogPilotRouteFlow flow;
 private final CatalogPilotWorker worker;
 private boolean retired,poisoned;
 CatalogPilotLifecycle(CatalogLifecycleGate.Lease l,CatalogPilotRouteFlow f)throws IOException{this(l,f,null);}
 CatalogPilotLifecycle(CatalogLifecycleGate.Lease l,CatalogPilotRouteFlow f,CatalogPilotWorker w)throws IOException{
  if(l==null||f==null)throw new IOException("missing catalog lifecycle");l.requireHeld();lease=l;flow=f;worker=w;
 }
 private void check()throws IOException{if(retired||poisoned)throw new IOException("catalog lifecycle not available");lease.requireHeld();}
 synchronized CatalogPilotRouteFlow.Challenge begin()throws IOException{check();return flow.begin();}
 synchronized CatalogPilotRouteFlow.Display review(CatalogPilotRouteFlow.Challenge c,byte[] b)throws IOException{check();return flow.review(c,b);}
 synchronized String confirm(CatalogPilotRouteFlow.Display display)throws IOException{check();return flow.confirm(display);}
 synchronized String approvedRoute()throws IOException{check();return flow.approvedRoute();}
 private CatalogPilotWorker worker()throws IOException{check();if(worker==null)throw new IOException("transport not attached");return worker;}
 synchronized CatalogPilotWorker.Choice prepareWorker()throws IOException{return worker().prepare(flow.approvedRoute());}
 synchronized CatalogPilotWorker.Choice workerDisplay()throws IOException{flow.approvedRoute();return worker().display();}
 synchronized void workerConsent(long ticket,boolean payload)throws IOException{flow.approvedRoute();worker().consent(ticket,payload);}
 synchronized void workerConsent(long ticket,boolean payload,CatalogPayloadScope scope)throws IOException{flow.approvedRoute();worker().consent(ticket,payload,scope);}
 synchronized CatalogProgress workerStep()throws IOException{flow.approvedRoute();return worker().step();}
 void signalWorker(){if(worker!=null)worker.signal();}
 @Override public synchronized void close()throws IOException{
  if(retired)return;
  if(poisoned)throw new IOException("catalog lifecycle shutdown unconfirmed");
  try{flow.cancel();}catch(IOException|RuntimeException e){poisoned=true;throw new IOException("catalog lifecycle shutdown unconfirmed",e);}
  try{lease.close();retired=true;}catch(IOException|RuntimeException e){poisoned=true;throw new IOException("catalog lifecycle lock close unconfirmed",e);}
 }
}
