package org.microcore.genesis.lab;
import android.content.Context;
import java.io.IOException;
final class CatalogAndroidPairMutation {
 static CatalogPairMutation begin(Context c)throws IOException{
  Context app=c.getApplicationContext();
  CatalogLifecycleGate.Lease lease=CatalogAndroidLifecycle.tryAcquire(app);
  return new CatalogPairMutation(lease,new CatalogPairMutation.Pin(){
   public void forget()throws IOException{CatalogPairPin.forget(app,lease);}
   public void record(String owner,String route)throws IOException{CatalogPairPin.recordVerifiedPair(app,lease,owner,route);}
  });
 }
}
