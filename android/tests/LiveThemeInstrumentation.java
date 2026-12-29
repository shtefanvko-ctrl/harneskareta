package org.microcore.ci.livetheme;

import android.app.Activity;
import android.app.Dialog;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Objects;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.json.*;

/** CI-only signed companion; never enters the release application. */
public final class LiveThemeInstrumentation extends Instrumentation {
    private Activity host;
    private Throwable failure;
    private int checks;
    @Override public void onCreate(Bundle arguments) { super.onCreate(arguments); start(); }
    private void require(boolean condition,String message) { checks++; if(!condition) throw new AssertionError(message); }
    private static Object field(Object target,String name) throws Exception {
        Field f=target.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(target);
    }
    private static Object call(Object target,String name,Class<?>[] signature,Object... args) throws Exception {
        Method m=target.getClass().getDeclaredMethod(name,signature);m.setAccessible(true);return m.invoke(target,args);
    }
    private interface UI {void run() throws Exception;}
    private void ui(UI action) throws Exception {
        failure=null;
        runOnMainSync(()->{try{action.run();}catch(Throwable x){failure=x;}});
        if(failure!=null)throw new AssertionError("UI probe",failure);
        waitForIdleSync();
    }
    private Object theme(String name,Context context) throws Exception {
        Class<?> store=host.getClassLoader().loadClass("org.microcore.genesis.lab.ThemeStore");
        Method m=store.getDeclaredMethod(name,Context.class);m.setAccessible(true);return m.invoke(null,context);
    }
    private String saved(){return host.getSharedPreferences("kareta_visual_theme_v1",Context.MODE_PRIVATE).getString("theme",null);}
    private int background(View root){
        Drawable d=root.getBackground();
        require(d!=null&&root.getWidth()>0&&root.getHeight()>0,"unmeasured root background");
        Bitmap sample=Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888);
        try{d.draw(new Canvas(sample));return sample.getPixel(0,0);}finally{sample.recycle();}
    }
    private Dialog chooser() throws Exception {
        Object c=field(host,"themeChooser");
        Dialog d=(Dialog)field(c,"dialog");require(d!=null&&d.isShowing(),"chooser missing");return d;
    }
    private View find(View root,String text){
        if(root instanceof TextView&&text.contentEquals(((TextView)root).getText())&&root.isClickable())return root;
        if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int i=0;i<g.getChildCount();i++){View v=find(g.getChildAt(i),text);if(v!=null)return v;}}
        return null;
    }
    private void click(String text)throws Exception{
        View v=find(chooser().getWindow().getDecorView(),text);
        require(v!=null&&v.isEnabled()&&v.performClick(),"cannot click "+text);
    }
    private void checkStable(View root,ViewGroup section,View page,int tab,ScrollView scroll,int y,EditText edit)throws Exception{
        require(!host.isDestroyed()&&!host.isFinishing(),"Activity recreated or finished");
        require(field(host,"liveRoot")==root&&field(host,"sectionHost")==section&&section.getChildAt(0)==page,"view replaced "+tab);
        require((Integer)field(host,"currentTab")==tab,"tab changed");
        if(scroll!=null)require(scroll.getScrollY()==y,"scroll lost tab="+tab+" expected="+y+" actual="+scroll.getScrollY());
        if(edit!=null)require("CI-LIVE-THEME".contentEquals(edit.getText())&&edit.getSelectionStart()==3&&edit.getSelectionEnd()==7,"query/selection changed");
    }
    private View described(View root,String text) {
        if(text.contentEquals(root.getContentDescription()==null?"":root.getContentDescription())&&root.isClickable())return root;
        if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int i=0;i<g.getChildCount();i++){View v=described(g.getChildAt(i),text);if(v!=null)return v;}}
        return null;
    }
    private void clickDescription(Activity activity,String description)throws Exception{
        ui(()->{View v=described(activity.getWindow().getDecorView(),description);require(v!=null&&v.isEnabled(),"missing "+description);v.requestRectangleOnScreen(new android.graphics.Rect(0,0,v.getWidth(),v.getHeight()),true);require(v.performClick(),"cannot click "+description);});
    }
    private void clickLabel(Activity activity,String text)throws Exception{
        ui(()->{View v=find(activity.getWindow().getDecorView(),text);require(v!=null&&v.isEnabled()&&v.performClick(),"cannot click "+text);});
    }
    private void awaitMaster(Activity master)throws Exception{
        long end=android.os.SystemClock.elapsedRealtime()+10000;
        for(;;){
            final boolean[] ready={false};
            ui(()->ready[0]=!Boolean.TRUE.equals(field(master,"busy")));
            if(ready[0]){ui(()->require(field(master,"snapshot")!=null,"demo store unavailable"));return;}
            if(android.os.SystemClock.elapsedRealtime()>=end)throw new AssertionError("master worker did not finish");
            Thread.sleep(80);
        }
    }
    private String demoRaw(){return getTargetContext().getSharedPreferences("shared_demo_session_v1",Context.MODE_PRIVATE).getString("state",null);}
    private void testMasterDemo()throws Exception{
        final String cls="org.microcore.genesis.lab.MasterSettingsActivity";
        Instrumentation.ActivityMonitor monitor=addMonitor(cls,null,false);
        Activity master=null;
        try{
            // Start only through the actual account action. No account capability
            // or production backend is involved.
            clickDescription(host,"Демо-кабинет мастера");
            master=waitForMonitorWithTimeout(monitor,10000);
            require(master!=null&&master.getClass().getName().equals(cls),"master activity did not open");
            final Activity m=master;awaitMaster(m);
            clickDescription(m,"Мои услуги");
            ui(()->require((Integer)field(m,"page")==1,"profession drilldown missing"));
            clickDescription(m,"Выбрать Автоэлектрик");awaitMaster(m);
            ui(()->require(described(m.getWindow().getDecorView(),"Убрать Автоэлектрик")!=null,"profession selection not repainted"));
            String before=demoRaw();require(before!=null,"settings not persisted");
            JSONObject stored=new JSONObject(before);
            require(stored.getJSONObject("master_settings").getJSONArray("professions").toString().contains("auto_electric"),"profession not saved");
            String orders=stored.getJSONArray("master").toString(),parts=stored.getJSONArray("parts").toString();
            ui(m::onBackPressed);
            clickDescription(m,"Мой график");
            ui(()->require((Integer)field(m,"page")==4,"calendar missing"));
            LocalDate chosen=LocalDate.now().plusMonths(1).withDayOfMonth(1);
            clickLabel(m,"›");
            String date=DateTimeFormatter.ofPattern("d MMMM yyyy",new Locale("ru","RU")).format(chosen);
            clickDescription(m,date);
            ui(()->require(chosen.equals(field(m,"date")),"wrong selected date"));
            clickDescription(m,"Выходной");awaitMaster(m);
            JSONObject after=new JSONObject(demoRaw());JSONArray days=after.getJSONObject("master_settings").getJSONArray("days");
            int offset=(int)java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(after.getString("anchor")),chosen);
            boolean off=false;for(int i=0;i<days.length();i++){JSONArray d=days.getJSONArray(i);if(d.getInt(0)==offset&&d.getInt(1)==0)off=true;}
            require(off,"day off not stored");
            require(orders.equals(after.getJSONArray("master").toString())&&parts.equals(after.getJSONArray("parts").toString()),"calendar edit changed order or parts");
            ui(m::onBackPressed);ui(()->require((Integer)field(m,"page")==0,"return from calendar failed"));ui(m::finish);
            sendStatus(0,receipt("MASTER_SETTINGS_NATIVE_PASS account route, profession, future dated day off, orders preserved"));
        }finally{removeMonitor(monitor);if(master!=null&&!master.isFinishing()){final Activity m=master;ui(m::finish);}}
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            Intent intent=new Intent(Intent.ACTION_MAIN).setClassName(getTargetContext().getPackageName(),"org.microcore.genesis.lab.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            host=startActivitySync(intent);waitForIdleSync();
            for(int index=0;index<5;index++){
                final int tab=index;final View[] root=new View[1],page=new View[1];final ViewGroup[] section=new ViewGroup[1];final ScrollView[] scroll=new ScrollView[1];final EditText[] edit=new EditText[1];
                final int[] y=new int[1],color=new int[1]; final String[] persisted=new String[1],original=new String[1]; final boolean[] focus=new boolean[1];
                ui(()->call(host,"showTab",new Class<?>[]{int.class},tab));
                ui(()->{
                    root[0]=(View)field(host,"liveRoot");section[0]=(ViewGroup)field(host,"sectionHost");page[0]=section[0].getChildAt(0);
                    if(page[0] instanceof ScrollView){scroll[0]=(ScrollView)page[0];scroll[0].scrollTo(0,160);}
                    if(tab==1){
                        edit[0]=(EditText)field(field(host,"masterPane"),"query");
                        edit[0].setText("CI-LIVE-THEME");edit[0].requestFocus();edit[0].setSelection(3,7);
                        ((InputMethodManager)host.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(edit[0].getWindowToken(),0);
                    }
                });
                ui(()->{
                    y[0]=scroll[0]==null?0:scroll[0].getScrollY();if(tab==0)require(y[0]>0,"home scroll fixture did not move");
                    focus[0]=edit[0]!=null&&edit[0].hasFocus();if(edit[0]!=null)require(focus[0],"master focus fixture failed");
                    color[0]=background(root[0]);persisted[0]=saved();original[0]=theme("saved",host).toString();
                    call(host,"openThemeChooser",new Class<?>[0]);
                });
                final String next="GRAPHITE".equals(original[0])?"BRAND":"GRAPHITE";
                final String label="GRAPHITE".equals(next)?"Тёмный графит":"Фирменная Карета";
                final int expected="GRAPHITE".equals(next)?0xff191c20:0xfff5f5f3;
                ui(()->click(label));
                ui(()->{
                    checkStable(root[0],section[0],page[0],tab,scroll[0],y[0],edit[0]);
                    require(next.equals(theme("current",host).toString()),"preview not visible");
                    require(original[0].equals(theme("current",host.getApplicationContext()).toString()),"preview leaked");
                    require(Objects.equals(saved(),persisted[0]),"selection persisted");
                    require(background(root[0])!=color[0],"host background did not change");
                    require(background(root[0])==expected,"incorrect staged host color");
                    click("Отмена");
                });
                ui(()->{
                    checkStable(root[0],section[0],page[0],tab,scroll[0],y[0],edit[0]);
                    require(original[0].equals(theme("current",host).toString())&&Objects.equals(saved(),persisted[0])&&background(root[0])==color[0],"cancel did not restore");
                    if(focus[0])require(edit[0].hasFocus(),"master focus lost on cancel");
                    call(host,"openThemeChooser",new Class<?>[0]);
                });
                ui(()->click(label));ui(()->click("Применить"));
                ui(()->{
                    checkStable(root[0],section[0],page[0],tab,scroll[0],y[0],edit[0]);
                    require(next.equals(saved())&&next.equals(theme("saved",host).toString()),"Apply not persisted");
                    require(background(root[0])!=color[0],"Apply lost host repaint");
                    if(focus[0])require(edit[0].hasFocus(),"master focus lost on apply");
                    if(edit[0]!=null)edit[0].setText("");
                });
                sendStatus(0,receipt("tab="+tab+" PASS"));
            }
            testMasterDemo();
            result.putString("stream","LIVE_THEME_NATIVE_PASS five tabs; "+checks+" checks; actual View identity, query/selection/focus, scroll, owner-only draft and save/cancel.\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable error){
            result.putString("stream","LIVE_THEME_NATIVE_FAIL "+android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED,result);
        }
    }
    private static Bundle receipt(String value){Bundle b=new Bundle();b.putString("stream",value+"\n");return b;}
}
