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
   controller.seedVerifier(receipt->{
    // Use the same protected read path as the actual screen, not just ready-file bytes.
    CatalogReaderBridge bridge=new CatalogReaderBridge(app);
    CatalogReadSelection.Selected chosen=bridge.select(CatalogPayloadScope.SEED_ID);
    if(chosen.source!=CatalogReadSelection.Source.SIGNED_CURRENT||chosen.generation!=receipt.generation||
      !chosen.owner.equals(receipt.owner)||!chosen.manifestDigest.equals(receipt.digest))return false;
    try(java.io.InputStream in=bridge.openCompanion(chosen,CatalogPayloadScope.SEED_ID)){
     CatalogSeedReader.decode(in,false);
    }catch(org.json.JSONException malformed){return false;}
    catch(Exception failure){throw new IOException("starter reader unavailable",failure);}
    bridge.requireStillSelected(chosen,CatalogPayloadScope.SEED_ID);return true;
   });
   controller.partialVerifier(CatalogPayloadScope.OBD,receipt->{
    // Reader selection validates the complete OBD family (database + attribution + license)
    // with the same protected identity/stamp/schema path as DtcReferenceActivity.
    CatalogReaderBridge bridge=new CatalogReaderBridge(app);
    String id=CatalogPayloadScope.OBD_ID;
    CatalogReadSelection.Selected chosen=bridge.select(id);
    if(chosen.source!=CatalogReadSelection.Source.SIGNED_CURRENT||chosen.generation!=receipt.generation||
       !chosen.owner.equals(receipt.owner)||!chosen.manifestDigest.equals(receipt.digest))return false;
    try(android.database.sqlite.SQLiteDatabase db=bridge.openSignedDatabase(chosen,id)){
     if(!db.isOpen())return false;
    }catch(android.database.sqlite.SQLiteException failure){throw new IOException("OBD reader unavailable",failure);}
    bridge.requireStillSelected(chosen,id);return true;
   });
   controller.partialVerifier(CatalogPayloadScope.GEO,receipt->{
    // Validate the exact five-file family and actual map/DB opening. Unknown
    // projection must not be called a completed usable GEO download.
    CatalogReaderBridge bridge=new CatalogReaderBridge(app);String id=CatalogPayloadScope.GEO_ID;
    CatalogReadSelection.Selected chosen=bridge.select(id);
    if(chosen.source!=CatalogReadSelection.Source.SIGNED_CURRENT||chosen.generation!=receipt.generation||
       !chosen.owner.equals(receipt.owner)||!chosen.manifestDigest.equals(receipt.digest))return false;
    try(android.database.sqlite.SQLiteDatabase db=bridge.openSignedDatabase(chosen,id)){
     if(!db.isOpen())return false;
     byte[] map=CatalogGeoFamily.companion(bridge,chosen,"osk-overview");
     if(!CatalogMapProjectionGuard.known(map))return false;
     CatalogMapAsset asset=CatalogMapAsset.load(bridge,CatalogReaderSource.key(chosen,CatalogGeoFamily.ARCHIVE_SHA));
     asset.image.recycle();
    }catch(Exception failure){throw new IOException("GEO reader unavailable",failure);}
    bridge.requireStillSelected(chosen,id);return true;
   });
   final CatalogWorkerConsent consent=new CatalogWorkerConsent(w,controller);
   return new CatalogPilotWorker.Session(){
    public CatalogMeteredGate.Display display()throws IOException{return consent.display();}
    public void metadata(CatalogMeteredGate.Display d)throws IOException{consent.acceptMetadata(d);}
    public void payload(CatalogMeteredGate.Display d)throws IOException{consent.acceptPayload(d);}
    public void payload(CatalogMeteredGate.Display d,CatalogPayloadScope scope)throws IOException{consent.acceptPayload(d,scope);}
    public CatalogProgress step()throws IOException{
     authority.requireApproved(route);CatalogDownloadController.State s=controller.step();
     switch(s){
      case MANIFEST:case VERIFYING:case DOWNLOADING:break;
      default:controller.revokeExplicitGrant();w.revokePayload();
     }
     return controller.progress();
    }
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
