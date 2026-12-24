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
public final class ObdActivity extends Activity {
 private static final int PERMISSION=806;
 private static final ExecutorService IO=Executors.newSingleThreadExecutor(),CLOSE_IO=Executors.newSingleThreadExecutor();
 private static final AtomicReference<ElmBluetooth> ACTIVE=new AtomicReference<>();
 private final AtomicReference<ElmBluetooth> owned=new AtomicReference<>();
 private final AtomicBoolean cancel=new AtomicBoolean(false);
 private BluetoothDevice device;
 private TextView selected,status,result,history;
 private Button select,start,stop,save;
 private String carId,carName;
 private ObdScan.Report report;private boolean running,destroyed,saved;
 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  carId=getIntent().getStringExtra("car_id");
  WorldRegistry.Item car=validCar();
  if(car==null){finish();return;}carName=car.title;
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BACK);
  LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);pad(content,16,12);scroll.addView(content);
  add(content,sectionHeader(this,"Диагностика ELM327","Мой гараж",this::finish),0);
  add(content,label(this,carName,22,INK,true),12);
  add(content,label(this,"Стационарная проверка. Автоматический протокол OBD-II, только чтение; без очистки ошибок. Первый пилот для сопряжённых Classic Bluetooth SPP.",14,MUTED,false),8);
  selected=label(this,"Адаптер не выбран",14,INK,true);add(content,selected,10);
  select=new Button(this);select.setText("Выбрать адаптер");select.setOnClickListener(v->choose());add(content,select,6);
  start=new Button(this);start.setText("Начать проверку");start.setEnabled(false);start.setOnClickListener(v->scan());add(content,start,6);
  stop=new Button(this);stop.setText("Отменить");stop.setEnabled(false);stop.setOnClickListener(v->cancelNow());add(content,stop,3);
  status=label(this,"Выберите сопряжённый адаптер",14,INK,true);add(content,status,12);
  result=label(this,"",14,INK,false);result.setTextIsSelectable(true);pad(result,12,12);surface(result,PAPER,14,BORDER,false);add(content,result,6);
  Button codes=new Button(this);codes.setText("Расшифровать коды OBD-II");codes.setOnClickListener(v->openReference());add(content,codes,3);
  save=new Button(this);save.setText("Сохранить отчёт в историю автомобиля");save.setEnabled(false);save.setOnClickListener(v->store());add(content,save,6);
  add(content,label(this,"История диагностик",17,INK,true),16);history=label(this,"",13,MUTED,false);add(content,history,6);
  setContentView(scroll);showHistory();
 }
 private WorldRegistry.Item validCar(){
  if(carId==null||carId.length()>128)return null;
  try{WorldRegistry w=WorldRegistry.decode(getSharedPreferences("private_world_v1",MODE_PRIVATE).getString("registry",null));WorldRegistry.Item o=w.get(carId);return o!=null&&"garage".equals(o.category)?o:null;}catch(Exception e){return null;}
 }
 private boolean permitted(){return Build.VERSION.SDK_INT<31||checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED;}
 private void choose(){
  if(running)return;
  if(!permitted()){requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},PERMISSION);return;}
  try {
   BluetoothManager manager=(BluetoothManager)getSystemService(Context.BLUETOOTH_SERVICE);
   BluetoothAdapter adapter=manager==null?null:manager.getAdapter();
   if(adapter==null||!adapter.isEnabled()){status.setText("Включите Bluetooth в настройках телефона");return;}
   List<BluetoothDevice> list=new ArrayList<>(adapter.getBondedDevices());
   if(list.isEmpty()){status.setText("Сначала сопрягите ELM327 в системных настройках Bluetooth");return;}
   list.sort(Comparator.comparing(ObdActivity::adapterLabel));
   String[] labels=new String[list.size()];for(int i=0;i<labels.length;i++)labels[i]=adapterLabel(list.get(i));
   new AlertDialog.Builder(this).setTitle("Выберите именно ELM327").setItems(labels,(dialog,which)->{device=list.get(which);selected.setText("Адаптер: "+labels[which]);start.setEnabled(true);status.setText("Готово к проверке");}).setNegativeButton("Отмена",null).show();
  }catch(SecurityException e){status.setText("Нет разрешения Bluetooth");}
 }
 private static String adapterLabel(BluetoothDevice d){String n=d.getName();return (n==null?"Без названия":n)+" · "+d.getAddress();}
 @Override public void onRequestPermissionsResult(int code,String[] p,int[] grant){super.onRequestPermissionsResult(code,p,grant);if(code==PERMISSION){if(permitted())choose();else status.setText("Доступ не предоставлен. Остальное приложение работает.");}}
 private void scan(){
  if(running||device==null||!permitted()||validCar()==null)return;
  final BluetoothDevice target=device;running=true;cancel.set(false);saved=false;report=null;
  select.setEnabled(false);start.setEnabled(false);stop.setEnabled(true);save.setEnabled(false);result.setText("");
  status.setText("Соединяюсь, адаптер подбирает протокол…");
  IO.execute(()->{
   ObdScan.Report r=ObdScan.run(()->{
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
   },cancel::get);
   runOnUiThread(()->{if(destroyed||isFinishing())return;running=false;stop.setEnabled(false);select.setEnabled(true);start.setEnabled(permitted()&&device!=null);report=r;
    status.setText(r.status==ObdPilot.Kind.OK?"Связь с ЭБУ подтверждена":r.status==ObdPilot.Kind.CANCELLED?"Проверка отменена":"Проверку подтвердить не удалось");
    result.setText(r.details);save.setEnabled(r.status==ObdPilot.Kind.OK);
   });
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
 private void openReference(){
  final java.util.LinkedHashSet<String> found=new java.util.LinkedHashSet<>();
  if(report!=null&&report.status==ObdPilot.Kind.OK){
   java.util.regex.Matcher match=java.util.regex.Pattern.compile("\\b[PBCU][0-3][0-9A-F]{3}\\b").matcher(report.details);
   while(match.find())found.add(match.group());
  }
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
