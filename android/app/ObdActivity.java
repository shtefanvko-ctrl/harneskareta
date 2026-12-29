package org.microcore.genesis.lab;
import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.json.*;
import static org.microcore.genesis.lab.HomeStyle.*;

/** Garage-bound, private diagnostic pilot; classic already paired Bluetooth adapters only. */
public final class ObdActivity extends ThemedActivity {
 private static final int PERMISSION=806;
 private static final ExecutorService IO=Executors.newSingleThreadExecutor(),CLOSE_IO=Executors.newSingleThreadExecutor();
 private static final AtomicReference<ElmBluetooth> ACTIVE=new AtomicReference<>();
 private final AtomicReference<ElmBluetooth> owned=new AtomicReference<>();
 private final AtomicBoolean cancel=new AtomicBoolean(false);
 private BluetoothDevice device;
 private TextView selected,status,result,history;
 private Button select,manual,start,liveButton,stop,save,visual;
 private Spinner liveChannels;private ObdTelemetryView liveGraph;private ObdLive currentLive;
 private java.util.List<ObdTelemetry.Channel> liveChoices=new java.util.ArrayList<>();private ObdTelemetry.Channel shownChannel;
 private String carId,carName;
 private ObdScan.Report report;private boolean running,destroyed,saved,pendingAuto;
 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  carId=getIntent().getStringExtra("car_id");
  WorldRegistry.Item car=validCar();
  if(car==null){finish();return;}carName=car.title;
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);LivePalette.fill(scroll,BACK);
  LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);pad(content,16,12);scroll.addView(content);
  content.setClipChildren(false);content.setClipToPadding(false);
  LinearLayout heading=sectionHeader(this,"Диагностика ELM327","Мой гараж",this::finish);DashboardSurface.card(heading,20,false);add(content,heading,0);
  add(content,label(this,carName,22,INK,true),12);
  addObservation(content);
  add(content,label(this,"Стационарная проверка. Автоматический протокол OBD-II, только чтение; без очистки ошибок. Первый пилот для сопряжённых Classic Bluetooth SPP.",14,MUTED,false),8);
  selected=label(this,"Адаптер не выбран",14,INK,true);DashboardSurface.card(selected,16,false);pad(selected,12,10);add(content,selected,10);
  select=diagnosticButton("Автоподключение ELM327","chip",true);select.setOnClickListener(v->choose(true));add(content,select,6);
  manual=diagnosticButton("Выбрать другой адаптер","tools",false);manual.setOnClickListener(v->choose(false));add(content,manual,3);
  start=diagnosticButton("Начать проверку","activity",true);start.setEnabled(false);start.setOnClickListener(v->scan());add(content,start,6);
  liveButton=diagnosticButton("Живые графики · до 2 минут","activity",false);liveButton.setEnabled(false);liveButton.setOnClickListener(v->startLive());add(content,liveButton,3);
  liveChannels=new Spinner(this);liveChannels.setVisibility(View.GONE);add(content,liveChannels,4);
  liveGraph=new ObdTelemetryView(this);liveGraph.setVisibility(View.GONE);content.addView(liveGraph,new LinearLayout.LayoutParams(-1,dp(this,220)));
  liveChannels.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
   public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long id){if(pos>=0&&pos<liveChoices.size()&&currentLive!=null){shownChannel=liveChoices.get(pos);liveGraph.show(shownChannel,currentLive.telemetry.snapshot(shownChannel));}}
   public void onNothingSelected(android.widget.AdapterView<?> p){}
  });
  stop=diagnosticButton("Отменить","open",false);stop.setEnabled(false);stop.setOnClickListener(v->cancelNow());add(content,stop,3);
  status=label(this,"Нажмите «Автоподключение» или выберите сопряжённый адаптер",14,INK,true);DashboardSurface.card(status,16,false);pad(status,12,10);add(content,status,12);
  result=label(this,"Результат проверки ещё не получен",14,INK,false);result.setTextIsSelectable(true);pad(result,12,12);DashboardSurface.card(result,16,false);add(content,result,6);
  visual=diagnosticButton("Карта ошибок · условная","pin",false);visual.setEnabled(false);visual.setOnClickListener(v->openDiagnosticMap());add(content,visual,4);
  Button codes=diagnosticButton("Расшифровать коды OBD-II","search",false);codes.setOnClickListener(v->openReference());add(content,codes,3);
  save=diagnosticButton("Сохранить отчёт в историю автомобиля","orders",true);save.setEnabled(false);save.setOnClickListener(v->store());add(content,save,6);
  add(content,label(this,"История диагностик",17,INK,true),16);history=label(this,"",13,MUTED,false);DashboardSurface.card(history,16,false);pad(history,12,10);add(content,history,6);
  // API 35 enforces edge-to-edge. Keep actual cards outside both system bars,
  // including the last history row, using the existing app protection pattern.
  scroll.setClipToPadding(true);
  scroll.setOnApplyWindowInsetsListener((view,insets)->{
   ThemeStore.protectNavigation(view,insets);
   int left=insets.getSystemWindowInsetLeft(),top=insets.getSystemWindowInsetTop();
   int right=insets.getSystemWindowInsetRight(),bottom=insets.getSystemWindowInsetBottom();
   if(Build.VERSION.SDK_INT>=30){
    android.graphics.Insets safe=insets.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout()|android.view.WindowInsets.Type.ime());
    left=safe.left;top=safe.top;right=safe.right;bottom=safe.bottom;
   }
   view.setPadding(left,top,right,bottom);return insets.consumeSystemWindowInsets();
  });
  setContentView(scroll);scroll.requestApplyInsets();showHistory();
 }
 private void addObservation(LinearLayout content){
  // User input has its own card, never report.details, recorded codes or measured fields.
  HermesObservation observation;
  try{observation=HermesObservation.decode(getIntent().getIntExtra("hermes_observation_version",0),getIntent().getIntExtra("intake_mask",-1),getIntent().getStringExtra("intake_timing"),getIntent().getStringExtra("intake_text"));}catch(RuntimeException invalid){return;}
  if(observation==null)return;
  LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);pad(card,12,10);DashboardSurface.card(card,14,false);
  TextView heading=label(this,"Наблюдения водителя · не показания ЭБУ",16,INK,true);heading.setAccessibilityHeading(true);add(card,heading,0);
  if(observation.caution())add(card,label(this,"Не продолжайте движение при опасных признаках. Остановитесь безопасно и обратитесь за помощью.",14,WARNING,true),4);
  add(card,label(this,observation.signsText(),14,INK,true),4);
  add(card,label(this,observation.timingText(),13,MUTED,false),3);
  if(!observation.text.isEmpty())add(card,label(this,"Ваше описание: "+observation.text,13,INK,false),4);
  add(card,label(this,"Направления для проверки, не диагноз: "+observation.topicsText(),13,MUTED,false),4);
  add(card,label(this,"В историю сохраняются только полученные данные ЭБУ после ручного сохранения отчёта.",12,MUTED,false),4);add(content,card,8);
 }
 /** Presentation only: disabled native buttons still gate the existing actions. */
 private Button diagnosticButton(String text,String icon,boolean primary){
  Button button=new Button(this);button.setAllCaps(false);button.setText(text);button.setTextSize(15);
  button.setGravity(android.view.Gravity.CENTER_VERTICAL|android.view.Gravity.START);
  button.setMinHeight(dp(this,48));button.setSingleLine(false);button.setMaxLines(Integer.MAX_VALUE);
  LivePalette.stateText(button,primary?ACCENT:INK,MUTED);
  // The shared card face guarantees contrast for both ink/accent and disabled muted text.
  DashboardSurface.card(button,16,true);
  int resource=getResources().getIdentifier("ms_"+icon,"drawable",getPackageName());
  if(resource!=0){android.graphics.drawable.Drawable mark=getDrawable(resource).mutate();
   mark.setBounds(0,0,dp(this,22),dp(this,22));
   button.setCompoundDrawablesRelative(mark,null,null,null);LivePalette.stateTint(button,primary?ACCENT:INK,MUTED);button.setCompoundDrawablePadding(dp(this,10));}
  pad(button,12,9);return button;
 }
 private WorldRegistry.Item validCar(){
  if(carId==null||carId.length()>128)return null;
  try{WorldRegistry w=WorldRegistry.decode(getSharedPreferences("private_world_v1",MODE_PRIVATE).getString("registry",null));WorldRegistry.Item o=w.get(carId);return o!=null&&"garage".equals(o.category)?o:null;}catch(Exception e){return null;}
 }
 private boolean permitted(){return Build.VERSION.SDK_INT<31||checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED;}
 private SharedPreferences adapterPrefs(){return getSharedPreferences("private_obd_adapter_v1",MODE_PRIVATE);}
 private void choose(boolean automatic){
  if(running)return;
  pendingAuto=automatic;
  if(!permitted()){requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},PERMISSION);return;}
  try {
   BluetoothManager manager=(BluetoothManager)getSystemService(Context.BLUETOOTH_SERVICE);
   BluetoothAdapter adapter=manager==null?null:manager.getAdapter();
   if(adapter==null||!adapter.isEnabled()){status.setText("Включите Bluetooth в настройках телефона");return;}
   List<BluetoothDevice> list=new ArrayList<>(adapter.getBondedDevices());
   if(list.isEmpty()){status.setText("Сначала сопрягите ELM327 в системных настройках Bluetooth");return;}
   list.sort(Comparator.comparing(ObdActivity::adapterLabel));
   List<String> ids=new ArrayList<>(),names=new ArrayList<>();List<Boolean> classic=new ArrayList<>();
   for(BluetoothDevice d:list){ids.add(d.getAddress());names.add(d.getName());classic.add(d.getType()!=BluetoothDevice.DEVICE_TYPE_LE);}
   if(automatic){
    int i=ObdAdapterChoice.choose(adapterPrefs().getString(carId,""),ids,names,classic);
    if(i>=0){selectAndConnect(list.get(i));return;}
   }
   List<BluetoothDevice> offered=new ArrayList<>();for(int i=0;i<list.size();i++)if(classic.get(i))offered.add(list.get(i));
   if(offered.isEmpty()){status.setText("Обнаружены только BLE-устройства. Эта версия поддерживает Bluetooth Classic SPP.");return;}
   String[] labels=new String[offered.size()];for(int i=0;i<labels.length;i++)labels[i]=adapterLabel(offered.get(i));
   new AlertDialog.Builder(this).setTitle(automatic?"Не удалось однозначно выбрать ELM. Выберите адаптер":"Выберите ELM327 для подключения").setItems(labels,(dialog,which)->selectAndConnect(offered.get(which))).setNegativeButton("Отмена",null).show();
  }catch(SecurityException e){status.setText("Нет разрешения Bluetooth");}
 }
 private void selectAndConnect(BluetoothDevice target){
  if(running||!permitted())return;device=target;selected.setText("Адаптер: "+adapterLabel(target));scan();
 }
 private static String adapterLabel(BluetoothDevice d){String n=d.getName();return (n==null?"Без названия":n)+" · "+d.getAddress();}
 @Override public void onRequestPermissionsResult(int code,String[] p,int[] grant){super.onRequestPermissionsResult(code,p,grant);if(code==PERMISSION){if(permitted())choose(pendingAuto);else status.setText("Доступ не предоставлен. Остальное приложение работает.");}}
 private void scan(){
  if(running||device==null||!permitted()||validCar()==null)return;
  final BluetoothDevice target=device;running=true;cancel.set(false);saved=false;report=null;
  select.setEnabled(false);manual.setEnabled(false);start.setEnabled(false);liveButton.setEnabled(false);stop.setEnabled(true);save.setEnabled(false);visual.setEnabled(false);result.setText("Данные ЭБУ ещё не получены");liveChannels.setVisibility(View.GONE);liveGraph.setVisibility(View.GONE);
  status.setText("Соединяюсь, адаптер подбирает протокол…");
  IO.execute(()->{
   ObdScan.Report r=ObdScan.run(()->openLink(target),cancel::get);
   runOnUiThread(()->{if(destroyed||isFinishing())return;running=false;stop.setEnabled(false);select.setEnabled(true);manual.setEnabled(true);start.setEnabled(permitted()&&device!=null);liveButton.setEnabled(permitted()&&device!=null);report=r;
    status.setText(r.status==ObdPilot.Kind.OK?"Связь с ЭБУ подтверждена":r.status==ObdPilot.Kind.CANCELLED?"Проверка отменена":"Проверку подтвердить не удалось");
    if(r.status==ObdPilot.Kind.OK&&permitted()){try{adapterPrefs().edit().putString(carId,target.getAddress()).apply();}catch(SecurityException ignored){}}
    result.setText(r.details);save.setEnabled(r.status==ObdPilot.Kind.OK);visual.setEnabled(r.status==ObdPilot.Kind.OK&&!r.codes.isEmpty());
   });
  });
 }
 private ObdScan.Link openLink(BluetoothDevice target)throws IOException{
    if(cancel.get())throw new IOException("cancel");
    if(ACTIVE.get()!=null)throw new IOException("Previous connection not released");
    ElmBluetooth bt=new ElmBluetooth(target);
    if(!ACTIVE.compareAndSet(null,bt)){bt.close();throw new IOException("Busy");}
    owned.set(bt);
    return new ObdScan.Link(){
     public void connect()throws IOException{bt.connect();}
     public String read(ElmWire.Cmd c)throws IOException{return bt.read(c);}
     public void close()throws IOException{bt.close();ACTIVE.compareAndSet(bt,null);owned.compareAndSet(bt,null);}
    };
 }
 private void startLive(){
  if(running||device==null||!permitted()||validCar()==null)return;
  new AlertDialog.Builder(this).setTitle("Живые параметры").setMessage("Только на стоянке. Измерение длится максимум две минуты, можно остановить раньше.").setNegativeButton("Отмена",null).setPositiveButton("Начать",(d,w)->runLive()).show();
 }
 private void runLive(){
  if(running||device==null||!permitted()||validCar()==null)return;
  final BluetoothDevice target=device;running=true;cancel.set(false);report=null;saved=false;
  select.setEnabled(false);manual.setEnabled(false);start.setEnabled(false);liveButton.setEnabled(false);stop.setEnabled(true);save.setEnabled(false);visual.setEnabled(false);result.setText("Данные ЭБУ ещё не получены");
  status.setText("Подключаю адаптер и определяю поддерживаемые PID…");
  liveChoices.clear();shownChannel=null;liveChannels.setVisibility(View.GONE);liveGraph.setVisibility(View.GONE);
  final ObdLive live=new ObdLive();currentLive=live;
  IO.execute(()->{
   ObdLive.Outcome end=live.run(()->openLink(target),cancel::get,android.os.SystemClock::elapsedRealtime,Thread::sleep,new ObdLive.Observer(){
    public void started(String protocol,java.util.Set<ObdTelemetry.Channel> supported){runOnUiThread(()->{
     if(destroyed||isFinishing()||currentLive!=live||cancel.get())return;
     liveChoices=new java.util.ArrayList<>(supported);String[] labels=new String[liveChoices.size()];for(int i=0;i<labels.length;i++)labels[i]=liveChoices.get(i).title+" · "+liveChoices.get(i).unit;
     liveChannels.setAdapter(new ArrayAdapter<String>(ObdActivity.this,android.R.layout.simple_spinner_dropdown_item,labels));liveChannels.setVisibility(labels.length>0?View.VISIBLE:View.GONE);liveGraph.setVisibility(labels.length>0?View.VISIBLE:View.GONE);
     if(!liveChoices.isEmpty()){shownChannel=liveChoices.get(0);liveGraph.show(shownChannel,live.telemetry.snapshot(shownChannel));}
     status.setText("Протокол: "+protocol+" · доступно "+supported.size()+" из 5");result.setText("Отмечены только параметры, подтверждённые ЭБУ. Напряжение — PID 42 блока управления, не измерение непосредственно на АКБ.");
    });}
    public void sample(ObdTelemetry.Channel c,ObdTelemetry t){runOnUiThread(()->{if(!destroyed&&!isFinishing()&&!cancel.get()&&currentLive==live&&shownChannel==c)liveGraph.show(c,t.snapshot(c));});}
   });
   runOnUiThread(()->{if(destroyed||isFinishing()||currentLive!=live)return;running=false;select.setEnabled(true);manual.setEnabled(true);start.setEnabled(permitted()&&device!=null);liveButton.setEnabled(permitted()&&device!=null);stop.setEnabled(false);status.setText(end.message);});
  });
 }
 private void cancelNow(){cancel.set(true);if(status!=null)status.setText("Останавливаю соединение…");ElmBluetooth bt=owned.get();if(bt!=null)CLOSE_IO.execute(()->{try{bt.close();ACTIVE.compareAndSet(bt,null);owned.compareAndSet(bt,null);}catch(IOException ignored){}});}
 private SharedPreferences prefs(){return getSharedPreferences("private_obd_history_v1",MODE_PRIVATE);}
 private JSONArray readHistory()throws JSONException{return new JSONArray(prefs().getString(carId,"[]"));}
 private void showHistory(){
  try{JSONArray rows=readHistory();if(rows.length()==0){history.setText("Нет сохранённых диагностик");return;}StringBuilder b=new StringBuilder();
   for(int i=rows.length()-1;i>=0;i--){JSONObject row=rows.getJSONObject(i);b.append(row.getString("at")).append('\n').append(row.getString("report")).append("\n\n");}
   history.setText(b.toString());
  }catch(Exception e){history.setText("История не прочитана, сохранённые записи не изменены.");}
 }
 private void openDiagnosticMap(){
  if(running||report==null||report.status!=ObdPilot.Kind.OK||report.codes.isEmpty()||validCar()==null)return;
  ScrollView scroll=new ScrollView(this);scroll.addView(DiagnosticLocalizationPane.create(this,report.codes,carName));
  new AlertDialog.Builder(this).setTitle("Карта наблюдавшихся кодов").setView(scroll).setPositiveButton("Закрыть",null).show();
 }
 private void openReference(){
  final java.util.LinkedHashSet<String> found=new java.util.LinkedHashSet<>();
  if(report!=null&&report.status==ObdPilot.Kind.OK)for(ObdScan.Code code:report.codes)found.add(code.value);
  if(found.size()>1){String[] list=found.toArray(new String[0]);new AlertDialog.Builder(this).setTitle("Выберите код").setItems(list,(d,w)->showReference(list[w])).setNegativeButton("Отмена",null).show();}
  else showReference(found.isEmpty()?"":found.iterator().next());
 }
 private void showReference(String q){android.content.Intent i=new android.content.Intent(this,DtcReferenceActivity.class);i.putExtra("query",q);startActivity(i);}
 private void store(){
  if(report==null||report.status!=ObdPilot.Kind.OK||saved||validCar()==null)return;
  try{JSONArray old=readHistory();if(old.length()>=50){status.setText("История содержит 50 отчётов. Старые записи не удалены.");return;}
   JSONObject row=new JSONObject();row.put("at",java.time.ZonedDateTime.now().format(java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME));row.put("report",report.details);old.put(row);
   if(!prefs().edit().putString(carId,old.toString()).commit())throw new IOException("save failed");
   saved=true;save.setEnabled(false);showHistory();status.setText("Отчёт сохранён на этом телефоне");
  }catch(Exception e){status.setText("Не удалось сохранить историю; старые записи не изменены.");}
 }
 @Override protected void onStop(){super.onStop();if(running)cancelNow();}
 @Override protected void onDestroy(){destroyed=true;cancelNow();super.onDestroy();}
}
