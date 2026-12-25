package org.microcore.genesis.lab;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.SystemClock;
import java.io.IOException;
import java.util.concurrent.atomic.*;
/** Actual local adapter, no autonomous jobs and no mobile network requests.
 * Construct only after operator signed route was explicitly confirmed. */
final class CatalogAndroidPilotWorker implements CatalogPilotWorker.Factory{
 private final Context app;private final CatalogRouteApproval authority;
 CatalogAndroidPilotWorker(Context c,CatalogRouteApproval a){app=c.getApplicationContext();authority=a;}
 public CatalogPilotWorker.Session open(String route)throws IOException{
  authority.requireApproved(route);
  CatalogLocalCache cache=CatalogLocalCache.open(app);
  if(cache==null)throw new IOException("verified pair/cache unavailable");
  ConnectivityManager cm=(ConnectivityManager)app.getSystemService(Context.CONNECTIVITY_SERVICE);
  if(cm==null)throw new IOException("network unavailable");
  Network selected=cm.getActiveNetwork();
  AtomicReference<CatalogWorkerTransport> observed=new AtomicReference<>();
  AtomicBoolean invalid=new AtomicBoolean();
  CatalogAndroidNetworkPlatform platform=new CatalogAndroidNetworkPlatform(app,selected,route,()->{
   invalid.set(true);CatalogWorkerTransport worker=observed.get();if(worker!=null)worker.invalidate();
  });
  CatalogWorkerTransport transport=null;
  try{
   CatalogNetworkLease.Route pinned=platform.current();if(pinned==null||invalid.get())throw new IOException("Wi-Fi route unavailable");
   transport=CatalogWorkerTransport.claim(platform,pinned,cache.pin.owner,()->cache.trust.restore().highest,authority.factory(route),SystemClock::elapsedRealtimeNanos,true);
   observed.set(transport);
   if(invalid.get()){transport.invalidate();throw new IOException("route changed while creating");}
   final CatalogWorkerTransport w=transport;
   final CatalogDownloadController controller=new CatalogDownloadController(cache.trust,cache.writer,w::network,w,new CatalogSemanticReadiness(cache.resolver));
   controller.requireExplicitConsent();
   final CatalogWorkerConsent consent=new CatalogWorkerConsent(w,controller);
   return new CatalogPilotWorker.Session(){
    public CatalogMeteredGate.Display display()throws IOException{return consent.display();}
    public void metadata(CatalogMeteredGate.Display d)throws IOException{consent.acceptMetadata(d);}
    public void payload(CatalogMeteredGate.Display d)throws IOException{consent.acceptPayload(d);}
    public CatalogProgress step()throws IOException{authority.requireApproved(route);controller.step();return controller.progress();}
    public CatalogReceipt currentReceipt(){return controller.currentReceipt();}
    public void signal(){controller.pause();w.invalidate();}
    public void closeChecked()throws IOException{
     signal();controller.close();w.closeChecked();platform.closeChecked();observed.set(null);
    }
   };
  }catch(IOException|RuntimeException e){
   // During construction no socket has been opened; stop observers. A failed
   // close is surfaced rather than silently allowing another worker.
   try{if(transport!=null)transport.closeChecked();platform.closeChecked();}
   catch(IOException|RuntimeException cleanup){e.addSuppressed(cleanup);throw new CatalogPilotWorker.UncertainSetup(e);}
   throw new IOException("catalog worker setup refused",e);
  }
 }
}
