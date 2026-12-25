package org.microcore.genesis.lab;

import android.app.Activity;
import android.content.Context;
import android.location.*;
import android.os.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** One foreground location request, bounded timeout, offline lookup. */
final class CityLocation {
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private final Activity host;private final CatalogReaderBridge bridge;private final Handler ui=new Handler(Looper.getMainLooper());
    private LocationManager manager;private LocationListener listener;private Runnable deadline;private int epoch;private boolean waiting;
    CityLocation(Activity host){this.host=host;bridge=new CatalogReaderBridge(host);}
    void cancel(){epoch++;waiting=false;stop();}
    private void stop(){if(deadline!=null){ui.removeCallbacks(deadline);deadline=null;}if(manager!=null&&listener!=null){try{manager.removeUpdates(listener);}catch(Exception ignored){}listener=null;}}
    private boolean usable(Location l){return l!=null&&l.hasAccuracy()&&CityBoundary.valid(l.getLatitude(),l.getLongitude(),l.getAccuracy())&&SystemClock.elapsedRealtimeNanos()-l.getElapsedRealtimeNanos()>=0&&SystemClock.elapsedRealtimeNanos()-l.getElapsedRealtimeNanos()<300000000000L;}
    void start(Consumer<CityBoundary.Result> result){
        cancel();waiting=true;final int ticket=epoch;
        manager=(LocationManager)host.getSystemService(Context.LOCATION_SERVICE);
        if(manager==null){waiting=false;result.accept(new CityBoundary.Result("",""));return;}
        try{
            Location latest=null;
            for(String p:manager.getProviders(true)){Location l;try{l=manager.getLastKnownLocation(p);}catch(SecurityException denied){continue;}if(usable(l)&&(latest==null||l.getElapsedRealtimeNanos()>latest.getElapsedRealtimeNanos()))latest=l;}
            if(latest!=null){resolve(latest,ticket,result);return;}
            listener=new LocationListener(){public void onLocationChanged(Location value){if(waiting&&ticket==epoch&&usable(value))resolve(value,ticket,result);}public void onProviderEnabled(String provider){}public void onProviderDisabled(String provider){}public void onStatusChanged(String provider,int status,Bundle extras){}};
            boolean registered=false;
            for(String p:manager.getProviders(true)){if(LocationManager.PASSIVE_PROVIDER.equals(p))continue;try{manager.requestLocationUpdates(p,0,0,listener,Looper.getMainLooper());registered=true;}catch(Exception ignored){}}
            if(!registered){waiting=false;stop();result.accept(new CityBoundary.Result("",""));return;}
            deadline=()->{if(ticket==epoch&&waiting){waiting=false;stop();result.accept(new CityBoundary.Result("",""));}};ui.postDelayed(deadline,15000);
        }catch(Exception ex){waiting=false;stop();result.accept(new CityBoundary.Result("",""));}
    }
    private void resolve(Location value,int ticket,Consumer<CityBoundary.Result> result){
        waiting=false;stop();double lat=value.getLatitude(),lon=value.getLongitude(),acc=value.getAccuracy();
        IO.execute(()->{CityBoundary.Result found=new CityBoundary.Result("","");
            try{
                CatalogReadSelection.Selected chosen=bridge.select(CatalogGeoFamily.ID);
                if(chosen.source==CatalogReadSelection.Source.UNAVAILABLE)throw new IOException("geo unavailable");
                CatalogGeoFamily.verifyAttribution(bridge,chosen);
                byte[] boundaries=CatalogGeoFamily.companion(bridge,chosen,"kz-city-region-boundaries");
                CityBoundary.Result candidate=new CityBoundary(StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(boundaries)).toString()).locate(lat,lon,acc);
                bridge.requireStillSelected(chosen,CatalogGeoFamily.ID);
                found=candidate;
            }catch(Exception ignored){}
            CityBoundary.Result finalFound=found;
            ui.post(()->{if(ticket==epoch&&!host.isFinishing()&&!host.isDestroyed())result.accept(finalFound);});
        });
    }
}
