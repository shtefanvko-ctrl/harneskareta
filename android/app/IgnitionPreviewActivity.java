package org.microcore.genesis.lab;
import android.app.Activity;import android.content.*;import android.net.*;import android.os.Bundle;import android.provider.Settings;
import android.widget.*;import java.io.*;import java.net.*;import java.util.concurrent.ExecutorService;import java.util.concurrent.Executors;
import static org.microcore.genesis.lab.HomeStyle.*;
/** Bench preview only. A deliberate status read on the ESP32 AP; no state-changing HTTP routes. */
public final class IgnitionPreviewActivity extends Activity{
 private final ExecutorService io=Executors.newSingleThreadExecutor();private TextView status,rpmValue;private Button check;
 private volatile boolean closed;
 @Override public void onCreate(Bundle b){super.onCreate(b);ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BACK);
  LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);pad(content,16,12);scroll.addView(content);
  add(content,sectionHeader(this,"Стенд катушек","KARETA · ESP32",this::finish),0);
  add(content,label(this,"Режим проверки интерфейса. Силовое питание и катушка должны быть отключены. Управление выходами недоступно.",14,WARNING,true),12);
  add(content,label(this,"Подключите Wi-Fi KARETA-ESP32 в настройках телефона. Интернет не нужен.",14,MUTED,false),8);
  Button wifi=new Button(this);wifi.setText("Настройки Wi-Fi");wifi.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)));add(content,wifi,6);
  check=new Button(this);check.setText("Проверить связь с ESP32");check.setOnClickListener(v->verify());add(content,check,6);
  status=label(this,"Связь не проверена",14,INK,true);add(content,status,10);
  add(content,label(this,"Расчётный режим · не команда стенду",18,INK,true),16);
  rpmValue=label(this,"",16,INK,true);add(content,rpmValue,6);
  SeekBar rpm=new SeekBar(this);rpm.setMax(59);rpm.setProgress(9);add(content,rpm,4);
  rpm.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean user){renderRpm(100+n*100);}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
  renderRpm(1000);setContentView(scroll);
 }
 private void renderRpm(int rpm){double period=60000.0/rpm;rpmValue.setText(String.format(java.util.Locale.ROOT,"%d об/мин · A/B %.1f Гц каждый\nРасчётный период %.1f мс · сдвиг %.1f мс",rpm,rpm/60.0,period,period/2));}
 private void verify(){if(closed)return;check.setEnabled(false);status.setText("Проверяем локальную Wi-Fi сеть…");
  io.execute(()->{String result;try{fetch();result="Получен ответ KARETA-ESP32 API 1: выходы заявлены отключёнными. Это не проверка силовой части.";}catch(Exception e){result="Нет подтверждённого ответа стенда. Проверьте Wi-Fi и прошивку панели; выходы не управляются.";}
   final String message=result;runOnUiThread(()->{if(!closed){status.setText(message);check.setEnabled(true);}});});
 }
 private void fetch()throws Exception{
  ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);if(cm==null)throw new IOException("network unavailable");
  Network selected=null;
  for(Network n:cm.getAllNetworks()){
   NetworkCapabilities caps=cm.getNetworkCapabilities(n);LinkProperties lp=cm.getLinkProperties(n);
   if(caps==null||lp==null||!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)||caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))continue;
   boolean local=false;for(LinkAddress a:lp.getLinkAddresses())if(IgnitionPreviewStatus.local(a.getAddress().getHostAddress(),a.getPrefixLength()))local=true;
   if(local){if(selected!=null)throw new IOException("ambiguous Wi-Fi");selected=n;}
  }
  if(selected==null||closed)throw new IOException("ESP32 AP missing");
  HttpURLConnection c=(HttpURLConnection)selected.openConnection(new URL("http://"+IgnitionPreviewStatus.HOST+IgnitionPreviewStatus.PATH),java.net.Proxy.NO_PROXY);
  final long deadline=android.os.SystemClock.elapsedRealtime()+5500;
  try{c.setInstanceFollowRedirects(false);c.setRequestMethod("GET");c.setConnectTimeout(1800);c.setReadTimeout(1800);c.setUseCaches(false);
   if(c.getResponseCode()!=200||android.os.SystemClock.elapsedRealtime()>deadline||c.getContentType()==null||!c.getContentType().toLowerCase(java.util.Locale.ROOT).startsWith("application/json"))throw new IOException("status refused");
   try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[256];for(int len;(len=in.read(buf))!=-1;){if(closed||android.os.SystemClock.elapsedRealtime()>deadline||out.size()+len>IgnitionPreviewStatus.MAX)throw new IOException("status too large");out.write(buf,0,len);}if(closed||android.os.SystemClock.elapsedRealtime()>deadline)throw new IOException("status deadline");IgnitionPreviewStatus.validate(out.toByteArray());}
  }finally{c.disconnect();}
 }
 @Override protected void onDestroy(){closed=true;io.shutdownNow();super.onDestroy();}
}
