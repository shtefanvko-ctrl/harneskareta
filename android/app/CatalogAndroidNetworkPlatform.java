package org.microcore.genesis.lab;
import android.app.Application;
import android.content.Context;
import android.net.*;
import java.io.IOException;
import java.net.InetAddress;
/** Candidate for a single same-UID non-exported :catalog worker process.
 * Not instantiated or enabled by H3A. Socket binding must still be proven on real Android.
 */
final class CatalogAndroidNetworkPlatform implements CatalogNetworkLease.Platform,AutoCloseable {
 private final Context app;private final ConnectivityManager manager;private final Network selected;
 private final CatalogLanRoute peer;private final CatalogRouteEpoch policy;
 private boolean registered,defaultRegistered;
 private final ConnectivityManager.NetworkCallback callback=new ConnectivityManager.NetworkCallback(){
   @Override public void onLost(Network network){if(selected.equals(network))policy.invalidate();}
   @Override public void onCapabilitiesChanged(Network network,NetworkCapabilities caps){
    if(selected.equals(network))policy.capability(acceptable(caps),caps==null||!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED));
   }
   @Override public void onLinkPropertiesChanged(Network network,LinkProperties props){
    if(selected.equals(network))policy.route(local(props));
   }
 };
 // Wi-Fi observation alone misses a VPN/cellular default replacing the active
 // network while the formerly selected Wi-Fi is still available. Latch changes
 // even if the original default is restored before the next worker poll.
 private final ConnectivityManager.NetworkCallback defaultCallback=new ConnectivityManager.NetworkCallback(){
   @Override public void onAvailable(Network network){policy.defaultNetwork(selected.equals(network));}
   @Override public void onLost(Network network){if(selected.equals(network))policy.invalidate();}
   @Override public void onCapabilitiesChanged(Network network,NetworkCapabilities caps){
    if(policy.defaultNetwork(selected.equals(network)))policy.capability(acceptable(caps),caps==null||!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED));
   }
   @Override public void onLinkPropertiesChanged(Network network,LinkProperties props){
    if(policy.defaultNetwork(selected.equals(network)))policy.route(local(props));
   }
   @Override public void onBlockedStatusChanged(Network network,boolean blocked){if(selected.equals(network)&&blocked)policy.invalidate();}
 };
 CatalogAndroidNetworkPlatform(Context context,Network authorizedNetwork,String approvedPeer,Runnable signalCancel)throws IOException{
  app=context.getApplicationContext();manager=(ConnectivityManager)app.getSystemService(Context.CONNECTIVITY_SERVICE);
  selected=authorizedNetwork;peer=CatalogLanRoute.parse(approvedPeer);
  if(manager==null||selected==null||!dedicatedProcess())throw new IOException("catalog process or route unavailable");
  try{
   NetworkCapabilities caps=manager.getNetworkCapabilities(selected);String ip=local(manager.getLinkProperties(selected));
   if(!selected.equals(manager.getActiveNetwork())||!acceptable(caps)||ip==null)throw new IOException("catalog process or route unavailable");
   policy=new CatalogRouteEpoch(ip,!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),signalCancel);
  }catch(RuntimeException e){throw new IOException("network route initialization failed",e);}
  try{
   // Observe only: never request or activate a mobile network.
   registered=true; // ambiguous registration must attempt checked retirement
   manager.registerNetworkCallback(new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(),callback);
   defaultRegistered=true;manager.registerDefaultNetworkCallback(defaultCallback);
   if(current()==null)throw new IOException("catalog route changed while observing");
  }catch(IOException|RuntimeException e){
   policy.invalidate();try{unregisterObserversChecked();}
   catch(IOException cleanup){e.addSuppressed(cleanup);throw new CatalogPilotWorker.UncertainSetup(e);}
   throw new IOException("network observation unavailable",e);
  }
 }
 static boolean acceptable(NetworkCapabilities c){
  return c!=null&&c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)&&!c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)&&
   !c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)&&c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN);
 }
 private String local(LinkProperties props){
  if(props==null)return null;String found=null;
  for(LinkAddress a:props.getLinkAddresses()){
   byte[] ip=a.getAddress().getAddress();
   if(!CatalogLanRoute.directlyReachable(ip,a.getPrefixLength(),peer.ip))continue;
   // Require a directly connected matching route rather than a default/gateway route.
   boolean direct=false;
   try{
    InetAddress remote=InetAddress.getByAddress(peer.ip);
    for(RouteInfo r:props.getRoutes()){
     InetAddress gw=r.getGateway();
     if(r.getDestination().getPrefixLength()>0&&(gw==null||gw.isAnyLocalAddress())&&r.getDestination().contains(remote)){direct=true;break;}
    }
   }catch(Exception ex){return null;}
   if(direct){
    String next=a.getAddress().getHostAddress();
    if(found!=null&&!found.equals(next))return null; // ambiguous local address
    found=next;
   }
  }
  return found;
 }
 @Override public boolean dedicatedProcess(){return (app.getPackageName()+":catalog").equals(Application.getProcessName());}
 @Override public CatalogNetworkLease.Route current()throws IOException{
  try{
   if(!policy.valid()||!dedicatedProcess()||!selected.equals(manager.getActiveNetwork())){policy.invalidate();return null;}
   long before=policy.epoch();NetworkCapabilities caps=manager.getNetworkCapabilities(selected);
   boolean metered=caps==null||!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
   if(!policy.capability(acceptable(caps),metered))return null;
   String ip=local(manager.getLinkProperties(selected));
   if(!policy.route(ip)||before!=policy.epoch())return null;
   return new CatalogNetworkLease.Route(selected.getNetworkHandle(),before,ip,peer.socket,metered);
  }catch(RuntimeException e){policy.invalidate();throw new IOException("network route check failed",e);}
 }
 @Override public void bind(CatalogNetworkLease.Route r)throws IOException{
  try{if(!dedicatedProcess()||!r.same(current())||manager.getBoundNetworkForProcess()!=null||
     !manager.bindProcessToNetwork(selected)||!boundTo(r))throw new IOException("network bind refused");}
  catch(RuntimeException e){throw new IOException("network bind failed",e);}
 }
 @Override public boolean boundTo(CatalogNetworkLease.Route r)throws IOException{
  try{return dedicatedProcess()&&r.network==selected.getNetworkHandle()&&selected.equals(manager.getBoundNetworkForProcess());}
  catch(RuntimeException e){throw new IOException("network bind readback unavailable",e);}
 }
 @Override public void unbindChecked()throws IOException{
  try{if(!dedicatedProcess()||!selected.equals(manager.getBoundNetworkForProcess())||
     !manager.bindProcessToNetwork(null)||manager.getBoundNetworkForProcess()!=null)throw new IOException("network unbind refused");}
  catch(RuntimeException e){throw new IOException("network unbind failed",e);}
 }
 /** Only after lease IDLE or controlled process teardown. Does not unbind. */
 private void unregisterObservers(){
  if(defaultRegistered){defaultRegistered=false;try{manager.unregisterNetworkCallback(defaultCallback);}catch(RuntimeException ignored){policy.invalidate();}}
  if(registered){registered=false;try{manager.unregisterNetworkCallback(callback);}catch(RuntimeException ignored){policy.invalidate();}}
 }
 /** Called only after the native worker reports checked retirement. */
 void closeChecked()throws IOException{
  policy.invalidate();
  try{if(!dedicatedProcess()||manager.getBoundNetworkForProcess()!=null)throw new IOException("process route still bound");}
  catch(RuntimeException e){throw new IOException("network closure unknown",e);}
  unregisterObserversChecked();
 }
 private void unregisterObserversChecked()throws IOException{
  IOException failure=null;
  if(defaultRegistered)try{manager.unregisterNetworkCallback(defaultCallback);defaultRegistered=false;}
  catch(RuntimeException e){failure=new IOException("default callback retirement unknown",e);}
  if(registered)try{manager.unregisterNetworkCallback(callback);registered=false;}
  catch(RuntimeException e){if(failure==null)failure=new IOException("Wi-Fi callback retirement unknown",e);else failure.addSuppressed(e);}
  if(failure!=null)throw failure;
 }
 @Override public void close(){policy.invalidate();unregisterObservers();}
}
