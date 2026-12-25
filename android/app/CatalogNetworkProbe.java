package org.microcore.genesis.lab;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
/** Android capability observation only. Does NOT bind or constrain native QUIC traffic. */
final class CatalogNetworkProbe implements CatalogDownloadController.NetworkProbe {
    private final ConnectivityManager manager;
    CatalogNetworkProbe(Context context){manager=(ConnectivityManager)context.getApplicationContext().getSystemService(Context.CONNECTIVITY_SERVICE);}
    @Override public CatalogDownloadController.Network current(){
        try{
            if(manager==null)return CatalogDownloadController.Network.OFFLINE;
            Network active=manager.getActiveNetwork();
            if(active==null)return CatalogDownloadController.Network.OFFLINE;
            NetworkCapabilities caps=manager.getNetworkCapabilities(active);
            if(caps==null)return CatalogDownloadController.Network.OFFLINE;
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)?CatalogDownloadController.Network.UNMETERED:CatalogDownloadController.Network.METERED;
        }catch(SecurityException|IllegalStateException e){return CatalogDownloadController.Network.OFFLINE;}
    }
}
