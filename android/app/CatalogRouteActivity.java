package org.microcore.genesis.lab;

import android.app.Activity;
import android.content.*;
import android.os.*;
import android.text.InputFilter;
import android.view.View;
import android.widget.*;
import java.io.IOException;
import java.util.Locale;
import static org.microcore.genesis.lab.HomeStyle.*;

/** Explicit signed route + two-stage catalog transfer pilot. No background start,
 * automatic renewal, saved consent, or external network fallback. */
public final class CatalogRouteActivity extends ThemedActivity {
 private final Handler ui=new Handler(Looper.getMainLooper());
 private ServiceConnection connection;
 private Messenger remote,reply;
 private long serial;
 private final CatalogRouteReplyGate gate=new CatalogRouteReplyGate();
 private final CatalogCommandSequence.Client requests=new CatalogCommandSequence.Client();
 private CatalogTransferUiPolicy flow=new CatalogTransferUiPolicy();
 private TextView status,challenge,preview,network,progress;
 private EditText grant;
 private Button begin,copy,review,confirm,prepare,metadata,seedPayload,obdPayload,geoPayload,payload,close;
 private final CatalogPassiveCeremony passive=new CatalogPassiveCeremony();
 private boolean foreground,geoEntry,geoTrusted;private String rawChallenge="";
 private final Runnable expirePassive=()->{if(passive.copied()&&passive.expired(SystemClock.elapsedRealtime()))fail("Срок передачи запроса истёк. Создайте новый запрос.");};
 private String owner,peer,shownRoute,approvedRoute;
 private long choice,choiceGen,choiceBytes,choiceSeedBytes,choiceObdBytes,choiceGeoBytes;
 private String choiceDigest="";
 private boolean choiceVerified,choiceMetered,consentPayload,consentVerified;
 private long consentGeneration,consentBytes;private CatalogPayloadScope consentScope;
 private String consentDigest="";
 private final Runnable stepTask=()->{if(connection!=null&&!requests.pending()&&running())send(CatalogRouteService.STEP,null);};
 private final Runnable timeout=()->fail("Ответ не получен. Закрытие процесса не подтверждено; сохранённые файлы не удаляются.");
 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  geoEntry=getIntent().getBooleanExtra("entry_geo",false);
  LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setClipChildren(false);box.setClipToPadding(false);pad(box,16,12);box.setBackgroundColor(ThemeStore.background(box.getContext(),BACK));
  add(box,sectionHeader(this,geoEntry?"Карты офлайн":"Справочники Linux",geoEntry?"География и карта":"Защищённая загрузка",this::finish),0);
  LinearLayout intro=new LinearLayout(this);intro.setOrientation(LinearLayout.VERTICAL);pad(intro,12,10);DashboardSurface.card(intro,20,false);
  LinearLayout iconRow=new LinearLayout(this);iconRow.setGravity(android.view.Gravity.CENTER_VERTICAL);iconRow.addView(new HomeStyle.Icon(this,geoEntry?"pin":"chip",ACCENT),new LinearLayout.LayoutParams(dp(this,30),dp(this,30)));
  TextView title=label(this,geoEntry?"Загрузка географии":"Подключение",17,INK,true);pad(title,8,0);iconRow.addView(title,new LinearLayout.LayoutParams(0,-2,1));add(intro,iconRow,0);
  add(intro,label(this,geoEntry?"Сначала проверим подписанный список. Объём покажем до загрузки. Отдельные пакеты регионов пока не поддерживаются.":"Сначала маршрут и подписанный список, затем отдельное разрешение загрузки.",13,MUTED,false),6);
  add(box,intro,10);
  status=label(this,"Сначала подтвердите маршрут.",14,INK,false);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  if(geoEntry){
   LinearLayout statusRow=new LinearLayout(this);statusRow.setGravity(android.view.Gravity.CENTER_VERTICAL);pad(statusRow,12,10);DashboardSurface.card(statusRow,18,false);
   FrameLayout badge=new FrameLayout(this);DashboardSurface.badge(badge,14,false);badge.addView(new HomeStyle.Icon(this,"activity",ACCENT),new FrameLayout.LayoutParams(dp(this,24),dp(this,24),android.view.Gravity.CENTER));
   statusRow.addView(badge,new LinearLayout.LayoutParams(dp(this,40),dp(this,40)));
   LinearLayout.LayoutParams copy=new LinearLayout.LayoutParams(0,-2,1);copy.leftMargin=dp(this,10);statusRow.addView(status,copy);add(box,statusRow,8);
  }else add(box,status,7);
  begin=button(box,"Создать запрос",v->open());
  challenge=label(this,"",12,MUTED,false);challenge.setTextIsSelectable(true);add(box,challenge,5);
  copy=button(box,"Скопировать запрос для Linux",v->copyChallenge());
  grant=new EditText(this);grant.setHint("Подписанный ответ Linux (352 hex-символа)");grant.setSingleLine(false);
  grant.setFilters(new InputFilter[]{new InputFilter.LengthFilter(352)});grant.setSaveEnabled(false);grant.setTextColor(ThemeStore.foreground(this,INK));grant.setHintTextColor(ThemeStore.foreground(this,MUTED));DashboardSurface.card(grant,16,false);pad(grant,10,8);add(box,grant,5);
  review=button(box,"Проверить ответ",v->{
   try{Bundle b=new Bundle();b.putByteArray("grant",decode(grant.getText().toString()));send(CatalogRouteService.REVIEW,b);}
   catch(IOException e){status.setText("Нужны ровно 352 символа 0–9, a–f.");}
  });
  preview=label(this,"",13,MUTED,false);preview.setTextIsSelectable(true);add(box,preview,5);
  confirm=button(box,"Подтвердить этот маршрут",v->send(CatalogRouteService.CONFIRM,null));
  prepare=button(box,"Проверить Wi-Fi и локальный снимок",v->send(CatalogRouteService.PREPARE,null));
  network=label(this,"",13,MUTED,false);network.setTextIsSelectable(true);add(box,network,6);
  metadata=button(box,"Разрешить получение подписанного списка",v->consent(null));
  seedPayload=button(box,"Загрузить только начальный справочник",v->consent(CatalogPayloadScope.SEED));
  obdPayload=button(box,"Загрузить только справочник ошибок OBD",v->consent(CatalogPayloadScope.OBD));
  geoPayload=button(box,"Загрузить только географию и карту",v->consent(CatalogPayloadScope.GEO));
  payload=button(box,"Разрешить загрузку полного снимка",v->consent(CatalogPayloadScope.FULL));
  progress=label(this,"",14,INK,true);add(box,progress,6);
  close=button(box,"Остановить и закрыть сеанс",v->requestClose());
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(ThemeStore.background(scroll.getContext(),BACK));scroll.addView(box);setContentView(scroll);controls();
 }
 private Button button(LinearLayout box,String text,View.OnClickListener l){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextSize(14);b.setMinHeight(dp(this,48));b.setTextColor(new android.content.res.ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{ThemeStore.foreground(this,MUTED),ThemeStore.foreground(this,ACCENT)}));DashboardSurface.card(b,16,true);pad(b,12,8);b.setOnClickListener(l);add(box,b,6);return b;}
 private boolean running(){return flow.phase()==CatalogTransferUiPolicy.Phase.METADATA||flow.phase()==CatalogTransferUiPolicy.Phase.PAYLOAD;}
 private boolean approved(){return connection!=null&&gate.state()==CatalogRouteReplyGate.State.APPROVED&&approvedRoute!=null;}
 private void controls(){
  boolean active=connection!=null,idle=foreground&&active&&!requests.pending()&&!running();
  begin.setEnabled(foreground&&!active&&(!geoEntry||geoTrusted));copy.setEnabled(idle&&gate.state()==CatalogRouteReplyGate.State.IDLE&&gate.epoch()>0&&shownRoute==null&&approvedRoute==null&&!rawChallenge.isEmpty()&&passive.remaining(SystemClock.elapsedRealtime())>0);review.setEnabled(idle&&gate.state()==CatalogRouteReplyGate.State.IDLE&&gate.epoch()>0&&shownRoute==null);
  grant.setEnabled(review.isEnabled());confirm.setEnabled(idle&&gate.state()==CatalogRouteReplyGate.State.IDLE&&shownRoute!=null);
  prepare.setVisibility(approved()?View.VISIBLE:View.GONE);prepare.setEnabled(idle&&approved());
  metadata.setVisibility(approved()&&choice>0?View.VISIBLE:View.GONE);metadata.setEnabled(idle&&approved()&&choice>0);
  seedPayload.setVisibility(!geoEntry&&approved()&&choiceVerified?View.VISIBLE:View.GONE);seedPayload.setEnabled(!geoEntry&&idle&&approved()&&choiceVerified&&choice>0&&flow.phase()==CatalogTransferUiPolicy.Phase.STOPPED);
  if(choiceVerified)seedPayload.setText("Только начальный справочник · "+bytes(choiceSeedBytes));
  obdPayload.setVisibility(!geoEntry&&approved()&&choiceVerified?View.VISIBLE:View.GONE);obdPayload.setEnabled(!geoEntry&&idle&&approved()&&choiceVerified&&choice>0&&flow.phase()==CatalogTransferUiPolicy.Phase.STOPPED);
  if(choiceVerified)obdPayload.setText("Только справочник ошибок OBD · "+bytes(choiceObdBytes));
  geoPayload.setVisibility(approved()&&choiceVerified?View.VISIBLE:View.GONE);geoPayload.setEnabled(idle&&approved()&&choiceVerified&&choice>0&&flow.phase()==CatalogTransferUiPolicy.Phase.STOPPED);
  if(choiceVerified)geoPayload.setText("Только география и карта · "+bytes(choiceGeoBytes));
  payload.setVisibility(!geoEntry&&approved()&&choiceVerified?View.VISIBLE:View.GONE);payload.setEnabled(!geoEntry&&idle&&approved()&&choiceVerified&&choice>0&&flow.phase()==CatalogTransferUiPolicy.Phase.STOPPED);
  if(choiceVerified)payload.setText("Разрешить данные · "+bytes(choiceBytes));
  close.setEnabled(active&&gate.state()!=CatalogRouteReplyGate.State.CLOSING);
  // In the map-only entry, keep the technical ceremony out of an idle
  // screen. Actual controls appear only after explicit session creation.
  if(geoEntry&&!active){
   for(View v:new View[]{challenge,copy,grant,review,preview,confirm,network,progress,close})v.setVisibility(View.GONE);
  }
 }
 private void showGeoCeremony(){
  if(geoEntry)for(View v:new View[]{challenge,copy,grant,review,preview,confirm,network,progress,close})v.setVisibility(View.VISIBLE);
 }
 // A local screen gate only. Existing service/native owner/route/consent
 // verification stays authoritative; no new entitlement or transfer.
 private boolean geoPairValid(){
  try{CatalogPairPin p=CatalogPairPin.read(getApplicationContext());
   SharedPreferences prefs=getSharedPreferences("lab-trust",MODE_PRIVATE);
   return p!=null&&p.owner.equals(prefs.getString("peer",""))&&p.route.equals(prefs.getString("route",""));
  }catch(Exception failure){return false;}
 }
 private void refreshGeoTrust(){
  if(!geoEntry)return;
  geoTrusted=geoPairValid();
  if(connection==null)status.setText(geoTrusted?"Сервер выбран. Создайте запрос для проверки маршрута.":"Сервер не подключён. Откройте Настройки → Подключить сервер по QR.");
 }
 private void open(){
  if(connection!=null||!foreground)return;
  if(geoEntry){refreshGeoTrust();if(!geoTrusted){controls();return;}}
  if(Build.VERSION.SDK_INT<31){status.setText("Пилот доступен с Android 12.");return;}
  flow=new CatalogTransferUiPolicy();passive.begin(SystemClock.elapsedRealtime());final long id=++serial;
  reply=new Messenger(new Handler(Looper.getMainLooper(),msg->{if(id==serial&&connection!=null)receive(msg);return true;}));
  connection=new ServiceConnection(){
   public void onServiceConnected(ComponentName n,IBinder b){if(id!=serial||connection!=this)return;remote=new Messenger(b);send(CatalogRouteService.BEGIN,null);}
   public void onServiceDisconnected(ComponentName n){if(id==serial)fail("Связь с процессом потеряна. Начните заново.");}
   public void onBindingDied(ComponentName n){if(id==serial)fail("Процесс завершён. Начните заново.");}
   public void onNullBinding(ComponentName n){if(id==serial)fail("Сеанс не разрешён.");}
  };
  showGeoCeremony();gate.begin();controls();status.setText("Открываем локальный сеанс…");ui.postDelayed(timeout,15000);
  try{if(!bindService(new Intent(this,CatalogRouteService.class),connection,BIND_AUTO_CREATE))fail("Сеанс недоступен.");}
  catch(RuntimeException e){fail("Сеанс недоступен.");}
 }
 private boolean idleCeremony(){return connection!=null&&remote!=null&&gate.state()==CatalogRouteReplyGate.State.IDLE&&gate.epoch()>0;}
 private void copyChallenge(){
  if(!foreground||rawChallenge.isEmpty()||!passive.copy(SystemClock.elapsedRealtime(),idleCeremony(),requests.pending(),shownRoute!=null,approvedRoute!=null))return;
  try{
   ClipboardManager clip=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
   if(clip==null)throw new IllegalStateException("clipboard");
   clip.setPrimaryClip(ClipData.newPlainText("Запрос Linux",rawChallenge));
   long left=(passive.remaining(SystemClock.elapsedRealtime())+999)/1000;
   status.setText("Запрос скопирован. Передайте оператору; осталось "+left+" с. Доступ и загрузка ещё не разрешены.");
   ui.removeCallbacks(expirePassive);ui.postDelayed(expirePassive,passive.remaining(SystemClock.elapsedRealtime()));
  }catch(RuntimeException e){passive.retire();status.setText("Не удалось скопировать запрос. Завершите сеанс и создайте новый.");}
  controls();
 }
 private void consent(CatalogPayloadScope scope){
  if(geoEntry&&scope!=null&&scope!=CatalogPayloadScope.GEO)return;
  boolean payloadGrant=scope!=null;
  if(!foreground||requests.pending()||running()||choice<=0||!approved())return;
  if(payloadGrant&&(!choiceVerified||choiceGen<=0||choiceBytes<=0||flow.phase()!=CatalogTransferUiPolicy.Phase.STOPPED))return;
  consentPayload=payloadGrant;consentVerified=choiceVerified;consentGeneration=choiceGen;consentScope=scope;consentBytes=scope==CatalogPayloadScope.SEED?choiceSeedBytes:scope==CatalogPayloadScope.OBD?choiceObdBytes:scope==CatalogPayloadScope.GEO?choiceGeoBytes:choiceBytes;consentDigest=choiceDigest;
  Bundle b=new Bundle();b.putLong("choice",choice);b.putBoolean("payload",payloadGrant);if(payloadGrant)b.putString("scope",scope.name());clearChoice();
  status.setText(payloadGrant?"Подтверждаем объём и поколение…":"Подтверждаем получение списка…");send(CatalogRouteService.CONSENT,b);
 }
 private void send(int code,Bundle data){
  if(remote==null||connection==null||(code!=CatalogRouteService.CANCEL&&!foreground)||(requests.pending()&&code!=CatalogRouteService.CANCEL))return;
  try{
   if(code==CatalogRouteService.REVIEW)gate.review();
   else if(code==CatalogRouteService.CONFIRM)gate.confirm();
   else if(code==CatalogRouteService.BEGIN&&gate.state()!=CatalogRouteReplyGate.State.BEGIN)return;
   else if(code==CatalogRouteService.CANCEL&&gate.state()!=CatalogRouteReplyGate.State.CLOSING)return;
   else if(code>=CatalogRouteService.PREPARE&&code<=CatalogRouteService.STEP&&!approved())return;
   Message m=Message.obtain(null,code);m.replyTo=reply;Bundle b=data==null?new Bundle():new Bundle(data);
   b.putLong("epoch",gate.epoch());b.putLong("request",requests.issue(code));m.setData(b);
   controls();ui.removeCallbacks(timeout);ui.postDelayed(timeout,code==CatalogRouteService.STEP?45000:20000);remote.send(m);
  }catch(IOException|RemoteException|RuntimeException e){fail("Не удалось передать запрос. Сохранённые файлы не удаляются.");}
 }
 private void receive(Message m){
  Bundle b=m.getData();int command=b.getInt("command",0);
  if(!requests.accept(command,b.getLong("request",0)))return;
  ui.removeCallbacks(timeout);
  try{
   if(command>=CatalogRouteService.PREPARE&&command<=CatalogRouteService.STEP){
    if(!approved()||b.getLong("epoch",0)!=gate.epoch()||m.what!=CatalogRouteService.OK)throw new IOException("worker response rejected");
    if(command==CatalogRouteService.PREPARE||command==CatalogRouteService.DISPLAY)showChoice(b);
    else if(command==CatalogRouteService.CONSENT){
     if(consentPayload)flow.startPayload(consentGeneration,consentDigest,consentBytes,consentVerified,consentScope);else flow.startMetadata();
     status.setText(consentPayload?(consentScope==CatalogPayloadScope.SEED?"Загрузка только начального справочника. Можно остановить.":consentScope==CatalogPayloadScope.OBD?"Загрузка справочника OBD и двух документов. Можно остановить.":consentScope==CatalogPayloadScope.GEO?"Загрузка географии и карты (5 файлов). Можно остановить.":"Загрузка полного снимка. Можно остановить."):"Проверяем подписанный список, без загрузки баз.");
     ui.post(stepTask);
    }else handleProgress(b);
    controls();return;
   }
   CatalogRouteReplyGate.State commandState;
   switch(command){case CatalogRouteService.BEGIN:commandState=CatalogRouteReplyGate.State.BEGIN;break;
    case CatalogRouteService.REVIEW:commandState=CatalogRouteReplyGate.State.REVIEW;break;
    case CatalogRouteService.CONFIRM:commandState=CatalogRouteReplyGate.State.CONFIRM;break;
    case CatalogRouteService.CANCEL:commandState=CatalogRouteReplyGate.State.CLOSING;break;
    default:throw new IOException();}
   CatalogRouteReplyGate.Reply result=gate.reply(commandState,b.getLong("epoch",0),m.what==CatalogRouteService.OK);
   if(result==CatalogRouteReplyGate.Reply.CLOSED){retire();status.setText("Закрытие допуска подтверждено. Проверенные и частичные файлы сохранены.");return;}
   if(result!=CatalogRouteReplyGate.Reply.ACCEPT)throw new IOException("route response rejected");
   if(command==CatalogRouteService.BEGIN){
    byte[] bytes=b.getByteArray("challenge");if(bytes==null||bytes.length!=104)throw new IOException();
    owner=hex(bytes,8,40);peer=hex(bytes,40,72);
    rawChallenge=hex(bytes,0,104);
    challenge.setText("ID Linux: "+owner+"\nID телефона: "+peer+"\nЗапрос (hex):\n"+rawChallenge);
    status.setText("Скопируйте запрос кнопкой, чтобы передать оператору Linux. Вставьте подписанный ответ и сверьте ID.");
   }else if(command==CatalogRouteService.REVIEW){
    String route=b.getString("route");int seconds=b.getInt("seconds",0);
    if(route==null||!CatalogLanRoute.parse(route).socket.equals(route)||seconds<1||seconds>600)throw new IOException();
    shownRoute=route;grant.setText("");rawChallenge="";passive.retire();ui.removeCallbacks(expirePassive);
    preview.setText("Linux: "+owner+"\nТелефон: "+peer+"\nАдрес: "+route+"\nОкно: "+seconds+" с\nПодпись проверяется при подтверждении.");
    status.setText("Сверьте адрес и время с оператором перед подтверждением.");
   }else if(command==CatalogRouteService.CONFIRM){
    if(shownRoute==null||!shownRoute.equals(b.getString("route")))throw new IOException();
    approvedRoute=shownRoute;shownRoute=null;challenge.setText("");grant.setVisibility(View.GONE);review.setVisibility(View.GONE);confirm.setVisibility(View.GONE);
    status.setText("Подпись и маршрут подтверждены. Ничего не загружается без отдельного согласия.");
   }
   controls();
  }catch(IOException|RuntimeException e){fail("Запрос отклонён или связь изменилась. Закрытие допуска запрошено, файлы сохранены.");}
 }
 private void showChoice(Bundle b)throws IOException{
  long id=b.getLong("choice",0),gen=b.getLong("generation",-1),size=b.getLong("totalBytes",-1),starter=b.getLong("starterBytes",-1),obd=b.getLong("obdBytes",-1),geo=b.getLong("geoBytes",-1);
  String route=b.getString("route"),local=b.getString("localIp"),digest=b.getString("digest","");
  boolean verified=b.getBoolean("manifestVerified",false);
  if(id<=0||gen<0||size<0||starter<0||starter>size||obd<0||obd>size-starter||geo<0||geo>size-starter-obd||!approvedRoute.equals(route)||local==null||local.length()>15||!CatalogLanRoute.parse(local+":1").socket.equals(local+":1")||size>28L*512*1024*1024||
     gen==0&&(size!=0||starter!=0||obd!=0||geo!=0||!digest.isEmpty()||verified)||gen>0&&(size<=0||starter<=0||obd<=0||geo<=0||!CatalogDatasetSpec.digest(digest)))throw new IOException("invalid preview");
  choice=id;choiceGen=gen;choiceBytes=size;choiceSeedBytes=starter;choiceObdBytes=obd;choiceGeoBytes=geo;choiceDigest=digest;choiceVerified=verified;choiceMetered=b.getBoolean("metered",true);
  if(verified&&flow.phase()==CatalogTransferUiPolicy.Phase.NONE)flow.pause();
  network.setText("Wi-Fi: "+(choiceMetered?"с тарификацией":"без тарификации по данным Android")+"\nЛокальный адрес: "+local+"\nLinux: "+route+"\n"+
   (gen==0?"Подписанный список ещё не получен.":(verified?"Проверенный список":"Сохранённый список · требуется новая проверка")+"\nПоколение "+gen+" · полный объём "+bytes(size)+"\nПервый в очереди: стартовый справочник "+bytes(starter)+"; остальные "+bytes(size-starter)+"\nЛимит запроса начального справочника: "+starter+" Б; справочника OBD: "+obd+" Б; географии: "+geo+" Б; полного снимка: "+size+" Б. Служебный трафик отдельно; повторы расходуют лимит.\nХэш снимка: "+digest));
  status.setText(verified?"Проверьте поколение и объём. Повторное разрешение требуется при исчерпании лимита. Загрузка только после согласия.":"Разрешите получение списка; базы ещё не загружаются.");
 }
 private void handleProgress(Bundle b)throws IOException{
  CatalogDownloadController.State s=CatalogDownloadController.State.valueOf(b.getString("state",""));
  CatalogProgress p=new CatalogProgress(s,b.getLong("generation",-1),b.getLong("previous",-1),b.getLong("verifiedBytes",-1),b.getLong("totalBytes",-1),b.getLong("reusedVerifiedBytes",-1),b.getLong("requestedPayloadBytes",-1),b.getLong("receivedPayloadBytes",-1),b.getLong("grantRemainingBytes",-1),CatalogPayloadScope.parse(b.getString("progressScope")),b.getLong("scopeTotalBytes",-1),b.getLong("scopeVerifiedBytes",-1),b.getLong("scopeReusedBytes",-1));
  if(p.ready!=b.getBoolean("ready",false))throw new IOException("progress mismatch");
  if(flow.phase()==CatalogTransferUiPolicy.Phase.PAYLOAD&&p.generation==consentGeneration&&(p.scope!=consentScope||p.scopeTotalBytes!=consentBytes))throw new IOException("scope progress mismatch");
  String label=p.scope==CatalogPayloadScope.SEED?"Начальный справочник":p.scope==CatalogPayloadScope.OBD?"Справочник ошибок OBD":p.scope==CatalogPayloadScope.GEO?"География и карта":"Полный снимок";
  progress.setText(label+", поколение "+p.generation+" · проверено "+bytes(p.scopeVerifiedBytes)+" / "+bytes(p.scopeTotalBytes)+" ("+p.scopePercent+"%)\n"+
   "Из выбранного объёма проверено без новых запросов в сеансе: "+bytes(p.scopeReusedBytes)+"\n"+
   "Весь снимок: "+bytes(p.verifiedBytes)+" / "+bytes(p.totalBytes)+"; готовность подтверждается отдельно.\n"+
   "В этом сеансе: запрошено "+bytes(p.requestedPayloadBytes)+", получено проверенных блоков "+bytes(p.receivedPayloadBytes)+"\n"+
   "Остаток лимита запросов: "+bytes(p.grantRemainingBytes)+" (без служебного трафика)\n"+(p.previousGeneration>0?"Поколение последнего полного снимка: "+p.previousGeneration:"Полный снимок ещё не подтверждён"));
  CatalogTransferUiPolicy.Next next=flow.progress(p);
  switch(next){
   case CONTINUE:ui.post(stepTask);break;
   case SHOW_RECEIPT:clearChoice();send(CatalogRouteService.DISPLAY,null);break;
   case SEED_READY:clearChoice();status.setText("Начальный справочник проверен. Другие файлы не запрашивались в этом разрешении. Можно закрыть сеанс или нажать «Проверить Wi-Fi и локальный снимок» для нового выбора.");break;
   case OBD_READY:clearChoice();status.setText("Справочник OBD и два документа проверены. Остальные данные не запрашивались в этом разрешении. Новый выбор требует отдельного разрешения.");break;
   case GEO_READY:clearChoice();status.setText("География и карта проверены как единое семейство. Остальные данные не запрашивались. Новый выбор требует разрешения.");break;
   case READY:clearChoice();status.setText("Снимок готов по проверкам целостности и семантики. Можно закрыть сеанс.");break;
   case STOP:clearChoice();status.setText(s==CatalogDownloadController.State.WAIT_STORAGE?"Недостаточно свободного места. Старые данные не удалены.":s==CatalogDownloadController.State.INVALID_SNAPSHOT?"Снимок не прошёл проверку. Сохранён предыдущий.":"Загрузка приостановлена: "+s.name()+". Проверенные файлы сохранены.");break;
   case IGNORE:break;
  }
 }
 private static String bytes(long n){return String.format(Locale.ROOT,"%.2f МБ",n/1000000.0);}
 private void clearChoice(){choice=0;choiceGen=0;choiceBytes=0;choiceSeedBytes=0;choiceObdBytes=0;choiceGeoBytes=0;choiceDigest="";choiceVerified=false;}
 private void requestClose(){
  ui.removeCallbacks(stepTask);flow.close();clearChoice();
  if(remote!=null&&gate.close()){status.setText("Запрошено закрытие. Ожидаем подтверждение…");send(CatalogRouteService.CANCEL,null);}
  else{retire();status.setText("Запрошено завершение. Подтверждение закрытия не получено.");}
 }
 private void fail(String message){retire();status.setText(message);}
 private void retire(){
  ++serial;ui.removeCallbacks(timeout);ui.removeCallbacks(stepTask);ui.removeCallbacks(expirePassive);passive.retire();rawChallenge="";
  ServiceConnection c=connection;Messenger r=remote,back=reply;long old=gate.epoch();
  connection=null;remote=null;reply=null;gate.retire();requests.retire();flow.close();clearChoice();
  owner=null;peer=null;shownRoute=null;approvedRoute=null;consentDigest="";consentScope=null;
  if(r!=null&&old>0)try{Message m=Message.obtain(null,CatalogRouteService.CANCEL);m.replyTo=back;Bundle d=new Bundle();d.putLong("epoch",old);d.putLong("request",requests.issue(CatalogRouteService.CANCEL));m.setData(d);r.send(m);}catch(IOException|RemoteException|RuntimeException ignored){}
  requests.retire();if(c!=null)try{unbindService(c);}catch(RuntimeException ignored){}
  challenge.setText("");preview.setText("");grant.setText("");network.setText("");progress.setText("");grant.setVisibility(View.VISIBLE);review.setVisibility(View.VISIBLE);confirm.setVisibility(View.VISIBLE);controls();
 }
 @Override protected void onStart(){super.onStart();foreground=true;
  refreshGeoTrust();
  if(connection!=null&&passive.copied()&&passive.expired(SystemClock.elapsedRealtime()))fail("Срок передачи запроса истёк. Создайте новый запрос.");
  controls();
 }
 @Override protected void onStop(){foreground=false;
  boolean wait=passive.canWait(SystemClock.elapsedRealtime(),idleCeremony(),requests.pending(),shownRoute!=null,approvedRoute!=null,isFinishing()||isChangingConfigurations());
  if(!wait){retire();status.setText("Экран закрыт; завершение допуска запрошено. Новый сеанс требует нового разрешения.");}
  else{ui.removeCallbacks(stepTask);controls();}
  super.onStop();
 }
 @Override protected void onDestroy(){foreground=false;if(connection!=null)retire();super.onDestroy();}
 private static String hex(byte[] b,int start,int end){StringBuilder s=new StringBuilder();for(int i=start;i<end;i++){int n=b[i]&255;s.append("0123456789abcdef".charAt(n>>>4)).append("0123456789abcdef".charAt(n&15));}return s.toString();}
 private static byte[] decode(String s)throws IOException{if(s.length()!=352)throw new IOException();byte[] b=new byte[176];for(int i=0;i<b.length;i++){int a=Character.digit(s.charAt(i*2),16),c=Character.digit(s.charAt(i*2+1),16);if(a<0||c<0||s.charAt(i*2)>127||s.charAt(i*2+1)>127)throw new IOException();b[i]=(byte)((a<<4)|c);}return b;}
}
