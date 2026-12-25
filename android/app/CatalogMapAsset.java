package org.microcore.genesis.lab;
import android.app.Activity;import android.graphics.*;import android.os.*;import android.view.View;import java.io.*;import java.util.concurrent.*;import java.util.function.Consumer;
/** Verified map read on a worker; no static bitmap or cross-source coordinate assumptions. */
final class CatalogMapAsset {
 private static final ExecutorService IO=Executors.newSingleThreadExecutor();
 final Bitmap image;final String source,attribution,key;
 private CatalogMapAsset(Bitmap i,String s,String a,String k){image=i;source=s;attribution=a;key=k;}
 static CatalogMapAsset load(CatalogReaderBridge bridge,String expected)throws Exception{
  CatalogReadSelection.Selected chosen=bridge.select(CatalogGeoFamily.ID);
  String key=CatalogReaderSource.key(chosen,CatalogGeoFamily.ARCHIVE_SHA);
  if(key.isEmpty()||expected!=null&&!expected.equals(key))throw new IOException("map source changed");
  String attribution=CatalogGeoFamily.verifyAttribution(bridge,chosen);
  byte[] bytes=CatalogGeoFamily.companion(bridge,chosen,"osk-overview");
  if(!CatalogMapProjectionGuard.known(bytes))throw new IOException("unknown map projection");
  CatalogCompanionSpec.png(bytes);
  Bitmap image=BitmapFactory.decodeByteArray(bytes,0,bytes.length);if(image==null)throw new IOException("map decode");
  bridge.requireStillSelected(chosen,CatalogGeoFamily.ID);
  return new CatalogMapAsset(image,CatalogReaderSource.label(chosen,"Карта Усть-Каменогорска"),attribution,key);
 }
 static final class Binding{
  private final View view;private final CatalogReaderBridge bridge;private final String expected;private final Consumer<CatalogMapAsset> receive;
  private final Handler ui=new Handler(Looper.getMainLooper());private final RegistryQueryEpoch epoch=new RegistryQueryEpoch();
  Binding(View v,String key,Consumer<CatalogMapAsset> result){view=v;expected=key;receive=result;bridge=new CatalogReaderBridge(v.getContext());}
  void clear(){epoch.advance();receive.accept(null);}
  void refresh(){
   clear();if(!view.isAttachedToWindow()||view.getWindowVisibility()!=View.VISIBLE)return;int ticket=epoch.advance();
   IO.execute(()->{if(!epoch.isCurrent(ticket))return;CatalogMapAsset asset=null;try{asset=load(bridge,expected);}catch(Exception ignored){}CatalogMapAsset result=asset;
    ui.post(()->{if(epoch.isCurrent(ticket)&&view.isAttachedToWindow()&&view.getWindowVisibility()==View.VISIBLE)receive.accept(result);});
   });
  }
 }
}
