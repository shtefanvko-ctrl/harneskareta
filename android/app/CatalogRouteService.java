package org.microcore.genesis.lab;
import android.app.Application;
import android.app.Service;
import android.content.Intent;
import android.content.Context;
import android.os.*;
import java.io.IOException;

/** Non-exported :catalog process candidate. Explicit bind + commands only.
 * Explicit bounded commands only; no automatic network job or background start.
 */
public final class CatalogRouteService extends Service {
 static final int BEGIN=1,REVIEW=2,CONFIRM=3,CANCEL=4,PREPARE=5,DISPLAY=6,CONSENT=7,STEP=8,OK=10,ERROR=11;
 private HandlerThread thread;
 private Handler handler;
 private Messenger endpoint;
 private final CatalogClientWatch clients=new CatalogClientWatch();
 private volatile boolean bound,retiring;
 private IBinder.DeathRecipient death;
 // Retain a poisoned controller and its lock for the whole process.
 private static CatalogRouteCommands commands;
 @Override public void onCreate(){
  super.onCreate();
  thread=new HandlerThread("catalog-route-commands");thread.start();
  handler=new Handler(thread.getLooper(),this::receive);
  endpoint=new Messenger(handler);
  if(commands==null){Context app=getApplicationContext();commands=new CatalogRouteCommands(()->openPilot(app));}
 }
 private static CatalogPilotLifecycle openPilot(Context app)throws IOException{
  if(!app.getPackageName().concat(":catalog").equals(Application.getProcessName()))throw new IOException("wrong process");
  CatalogLifecycleGate.Lease lease=CatalogAndroidLifecycle.tryAcquire(app);
  try{
   CatalogRouteApproval authority=new CatalogRouteApproval(app,lease);
   CatalogPilotWorker worker=new CatalogPilotWorker(new CatalogAndroidPilotWorker(app,authority));
   return new CatalogPilotLifecycle(lease,new CatalogPilotRouteFlow(authority,worker),worker);
  }catch(IOException|RuntimeException e){try{lease.close();}catch(IOException x){e.addSuppressed(x);}throw new IOException("catalog pilot unavailable",e);}
 }
 @Override public IBinder onBind(Intent intent){
  if(retiring||!getPackageName().concat(":catalog").equals(Application.getProcessName()))return null;
  bound=true;return endpoint.getBinder();
 }
 @Override public int onStartCommand(Intent i,int flags,int startId){stopSelf(startId);return START_NOT_STICKY;}
 private CatalogClientWatch.Session watch(IBinder b)throws IOException,RemoteException{
  CatalogClientWatch.Session existing=clients.find(b);if(existing!=null)return existing;
  CatalogClientWatch.Session session=clients.begin(b);
  IBinder.DeathRecipient d=()->{commands.signalDisconnected(session);handler.post(()->disconnect(session));};
  try{b.linkToDeath(d,0);death=d;return session;}
  catch(RemoteException|RuntimeException e){clients.clear(session);throw e;}
 }
 private void unwatch(CatalogClientWatch.Session session){
  if(clients.clear(session)){
   if(death!=null)try{((IBinder)session.binder).unlinkToDeath(death,0);}catch(RuntimeException ignored){}
   death=null;
  }
 }
 private void disconnect(CatalogClientWatch.Session session){
  if(!clients.current(session))return;
  try{commands.disconnected(session);}catch(IOException ignored){/* retained poisoned controller */}
  unwatch(session);
 }
 private void send(Messenger to,int what,Bundle data,CatalogClientWatch.Session session){
  try{Message out=Message.obtain(null,what);out.setData(data);to.send(out);}
  catch(RemoteException|RuntimeException e){disconnect(session);}
 }
 private boolean receive(Message msg){
  if(!bound||retiring||msg.sendingUid!=android.os.Process.myUid()||msg.replyTo==null)return true;
  IBinder b=msg.replyTo.getBinder();CatalogClientWatch.Session session=clients.find(b);Bundle out=new Bundle();out.putInt("command",msg.what);
  try{
   Bundle data=msg.getData();long epoch=data.getLong("epoch",0),request=data.getLong("request",0);out.putLong("epoch",epoch);out.putLong("request",request);
   if(request<=0)throw new IOException("invalid request sequence");
   if(msg.what==BEGIN)session=watch(b);
   if(session==null||!session.requests.accept(request))throw new IOException("stale request sequence");
   switch(msg.what){
   case BEGIN:{
    CatalogRouteCommands.Request req=commands.begin(session);out.putLong("epoch",req.epoch);out.putByteArray("challenge",req.challenge);break;
   }
   case REVIEW:{
    byte[] grant=data.getByteArray("grant");
    CatalogRouteCommands.Preview p=commands.review(session,epoch,grant);out.putString("route",p.route);out.putInt("seconds",p.seconds);break;
   }
   case CONFIRM:out.putString("route",commands.confirm(session,epoch));break;
   case PREPARE:putChoice(out,commands.prepareWorker(session,epoch));break;
   case DISPLAY:putChoice(out,commands.workerDisplay(session,epoch));break;
   case CONSENT:{
    if(!(data.get("payload") instanceof Boolean))throw new IOException("missing consent type");
    boolean payload=data.getBoolean("payload",false);
    CatalogPayloadScope scope=payload?CatalogPayloadScope.parse(data.getString("scope")):null;
    if(!payload&&data.containsKey("scope"))throw new IOException("metadata cannot approve scope");
    commands.workerConsent(session,epoch,data.getLong("choice",0),payload,scope);break;
   }
   case STEP:putProgress(out,commands.workerStep(session,epoch));break;
   case CANCEL:commands.cancel(session,epoch);unwatch(session);break;
   default:throw new IOException("unknown command");
   }
   if(!bound||retiring){commands.signalDisconnected(session);disconnect(session);return true;}
   send(msg.replyTo,OK,out,session);
  }catch(IOException|RemoteException|RuntimeException e){
   // Never let a stale/foreign message close the current owner's ceremony.
   if(!commands.owns(session))unwatch(session);
   out.putString("error","Маршрут недоступен. Проверьте сопряжение или завершите текущий сеанс.");
   send(msg.replyTo,ERROR,out,session);
  }
  return true;
 }
 private static void putChoice(Bundle out,CatalogPilotWorker.Choice c){
  out.putLong("choice",c.ticket);out.putString("route",c.route.peerSocket);out.putString("localIp",c.route.localIpv4);out.putBoolean("metered",c.route.metered);
  out.putLong("generation",c.generation);out.putString("digest",c.digest);out.putLong("totalBytes",c.total);out.putLong("starterBytes",c.starterBytes);out.putLong("obdBytes",c.obdBytes);out.putLong("geoBytes",c.geoBytes);out.putBoolean("manifestVerified",c.manifestVerified);
 }
 private static void putProgress(Bundle out,CatalogProgress p){
  out.putString("state",p.state.name());out.putLong("generation",p.generation);out.putLong("previous",p.previousGeneration);out.putLong("verifiedBytes",p.verifiedBytes);out.putLong("totalBytes",p.totalBytes);out.putBoolean("ready",p.ready);out.putLong("reusedVerifiedBytes",p.reusedVerifiedBytes);out.putLong("requestedPayloadBytes",p.requestedPayloadBytes);out.putLong("receivedPayloadBytes",p.receivedPayloadBytes);out.putLong("grantRemainingBytes",p.grantRemainingBytes);out.putString("progressScope",p.scope.name());out.putLong("scopeTotalBytes",p.scopeTotalBytes);out.putLong("scopeVerifiedBytes",p.scopeVerifiedBytes);out.putLong("scopeReusedBytes",p.scopeReusedBytes);
 }
 @Override public boolean onUnbind(Intent intent){
  bound=false;retiring=true;commands.signalDisconnected(clients.active());handler.post(()->{CatalogClientWatch.Session s=clients.active();if(s!=null)disconnect(s);retiring=false;});return false;
 }
 @Override public void onDestroy(){
  bound=false;retiring=true;commands.signalDisconnected(clients.active());handler.post(()->{CatalogClientWatch.Session s=clients.active();if(s!=null)disconnect(s);thread.quitSafely();});
  super.onDestroy();
 }
}
