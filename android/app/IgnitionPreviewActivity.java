package org.microcore.genesis.lab;
import android.app.Activity;import android.content.*;import android.net.*;import android.os.Bundle;import android.provider.Settings;
import android.widget.*;import android.view.View;import android.view.Gravity;import android.graphics.Canvas;import android.graphics.Paint;import android.graphics.RectF;import android.content.res.ColorStateList;import java.io.*;import java.net.*;import java.util.concurrent.ExecutorService;import java.util.concurrent.Executors;
import static org.microcore.genesis.lab.HomeStyle.*;
/** Bench preview only. A deliberate status read on the ESP32 AP; no state-changing HTTP routes. */
public final class IgnitionPreviewActivity extends ThemedActivity{
 private final ExecutorService io=Executors.newSingleThreadExecutor();private TextView status,rpmValue;private Button check;private RpmDial dial;
 private volatile boolean closed;
 @Override public void onCreate(Bundle b){super.onCreate(b);ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(ThemeStore.background(scroll.getContext(),BACK));
  LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setClipChildren(false);content.setClipToPadding(false);pad(content,16,12);scroll.addView(content);
  LinearLayout heading=sectionHeader(this,"Стенд катушек","KARETA · ESP32",this::finish);DashboardSurface.card(heading,20,false);add(content,heading,0);
  TextView warning=label(this,"Режим проверки интерфейса. Силовое питание и катушка должны быть отключены. Управление выходами недоступно.",14,INK,true);
  DashboardSurface.card(warning,16,false);pad(warning,12,10);icon(warning,"bell",ThemeStore.foreground(this,WARNING));add(content,warning,12);
  TextView network=label(this,"Подключите Wi-Fi KARETA-ESP32 в настройках телефона. Интернет не нужен.",14,MUTED,false);
  DashboardSurface.card(network,16,false);pad(network,12,10);add(content,network,8);
  Button wifi=tactileButton("Настройки Wi-Fi","tools",false);wifi.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)));add(content,wifi,6);
  check=tactileButton("Проверить связь с ESP32","chip",true);check.setOnClickListener(v->verify());add(content,check,6);
  status=label(this,"Связь не проверена",14,INK,true);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);DashboardSurface.card(status,16,false);pad(status,12,10);add(content,status,10);
  LinearLayout preview=new LinearLayout(this);preview.setOrientation(LinearLayout.VERTICAL);preview.setClipChildren(false);preview.setClipToPadding(false);DashboardSurface.card(preview,20,false);pad(preview,12,10);
  add(preview,label(this,"Расчётный режим · не команда стенду",18,INK,true),0);
  dial=new RpmDial(this);preview.addView(dial,new LinearLayout.LayoutParams(-1,dp(this,108)));
  rpmValue=label(this,"",16,INK,true);rpmValue.setGravity(Gravity.CENTER);add(preview,rpmValue,6);
  SeekBar rpm=new SeekBar(this);rpm.setMax(59);rpm.setProgress(9);rpm.setMinHeight(dp(this,48));rpm.setContentDescription("Расчётные обороты, от 100 до 6000 в минуту; стендом не управляет");add(preview,rpm,8);
  rpm.setProgressTintList(ColorStateList.valueOf(ThemeStore.foreground(this,ACCENT)));rpm.setThumbTintList(ColorStateList.valueOf(ThemeStore.foreground(this,ACCENT)));
  rpm.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean user){renderRpm(100+n*100);}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
  add(content,preview,16);
  scroll.setClipToPadding(true);scroll.setOnApplyWindowInsetsListener((view,insets)->{
   ThemeStore.protectNavigation(view,insets);
   int left=insets.getSystemWindowInsetLeft(),top=insets.getSystemWindowInsetTop(),right=insets.getSystemWindowInsetRight(),bottom=insets.getSystemWindowInsetBottom();
   if(android.os.Build.VERSION.SDK_INT>=30){android.graphics.Insets safe=insets.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout()|android.view.WindowInsets.Type.ime());left=safe.left;top=safe.top;right=safe.right;bottom=safe.bottom;}
   view.setPadding(left,top,right,bottom);return insets.consumeSystemWindowInsets();
  });
  renderRpm(1000);setContentView(scroll);scroll.requestApplyInsets();
 }
 private Button tactileButton(String text,String symbol,boolean primary){
  Button button=new Button(this);button.setAllCaps(false);button.setText(text);button.setTextSize(15);button.setMinHeight(dp(this,48));button.setSingleLine(false);button.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
  ColorStateList colors=new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{ThemeStore.foreground(this,MUTED),ThemeStore.foreground(this,primary?ACCENT:INK)});
  button.setTextColor(colors);DashboardSurface.card(button,16,true);pad(button,12,9);
  int id=getResources().getIdentifier("ms_"+symbol,"drawable",getPackageName());if(id!=0){android.graphics.drawable.Drawable mark=getDrawable(id).mutate();mark.setTintList(colors);mark.setBounds(0,0,dp(this,22),dp(this,22));button.setCompoundDrawablesRelative(mark,null,null,null);button.setCompoundDrawablePadding(dp(this,10));}return button;
 }
 private void icon(TextView view,String symbol,int color){
  int id=getResources().getIdentifier("ms_"+symbol,"drawable",getPackageName());if(id!=0){android.graphics.drawable.Drawable mark=getDrawable(id).mutate();mark.setTint(color);mark.setBounds(0,0,dp(this,22),dp(this,22));view.setCompoundDrawablesRelative(mark,null,null,null);view.setCompoundDrawablePadding(dp(this,10));}
 }
 /** Decorative arc only; the unchanged native SeekBar remains the calculation control. */
 private static final class RpmDial extends View{
  private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private final RectF arc=new RectF();private int value=1000;
  RpmDial(Context context){super(context);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);setFocusable(false);setClickable(false);}
  void show(int rpm){value=rpm;invalidate();}
  @Override protected void onDraw(Canvas canvas){
   super.onDraw(canvas);float width=getWidth(),height=getHeight(),r=Math.min(width*.42f,height*.76f);if(r<=0)return;
   float x=width/2f,y=height*.86f;arc.set(x-r,y-r,x+r,y+r);
   paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeWidth(dp(getContext(),9));
   paint.setColor(ThemeStore.foreground(getContext(),MUTED));canvas.drawArc(arc,180,180,false,paint);
   paint.setColor(ThemeStore.foreground(getContext(),ACCENT));canvas.drawArc(arc,180,180f*(value-100)/5900f,false,paint);
   paint.setStyle(Paint.Style.FILL);float angle=(float)Math.toRadians(180f+180f*(value-100)/5900f);canvas.drawCircle(x+r*(float)Math.cos(angle),y+r*(float)Math.sin(angle),dp(getContext(),5),paint);
  }
 }
 private void renderRpm(int rpm){double period=60000.0/rpm;rpmValue.setText(String.format(java.util.Locale.ROOT,"%d об/мин · A/B %.1f Гц каждый\nРасчётный период %.1f мс · сдвиг %.1f мс",rpm,rpm/60.0,period,period/2));dial.show(rpm);}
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
   if(c.getResponseCode()!=200||android.os.SystemClock.elapsedRealtime()>deadline||!IgnitionPreviewStatus.jsonMediaType(c.getContentType()))throw new IOException("status refused");
   try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[256];for(int len;(len=in.read(buf))!=-1;){if(closed||android.os.SystemClock.elapsedRealtime()>deadline||out.size()+len>IgnitionPreviewStatus.MAX)throw new IOException("status too large");out.write(buf,0,len);}if(closed||android.os.SystemClock.elapsedRealtime()>deadline)throw new IOException("status deadline");IgnitionPreviewStatus.validate(out.toByteArray());}
  }finally{c.disconnect();}
 }
 @Override protected void onDestroy(){closed=true;io.shutdownNow();super.onDestroy();}
}
