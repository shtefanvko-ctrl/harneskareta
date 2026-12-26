package org.microcore.genesis.lab;
import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Build;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;

/** Installs matching native widget and dialog theme before inflation. */
abstract class ThemedActivity extends Activity {
    private Runnable removeBarsListener;
    private final Runnable refreshBars=()->{
        if(!isFinishing()&&!isDestroyed()&&hasWindowFocus())ThemeStore.bars(this);
    };
    @Override protected void attachBaseContext(Context base){
        // Only this Activity's configuration, never the system or phone-wide theme.
        Configuration config=new Configuration(base.getResources().getConfiguration());
        boolean dark=ThemeStore.palette(base).dark;
        config.uiMode=(config.uiMode&~Configuration.UI_MODE_NIGHT_MASK)
            |(dark?Configuration.UI_MODE_NIGHT_YES:Configuration.UI_MODE_NIGHT_NO);
        super.attachBaseContext(base.createConfigurationContext(config));
    }
    @Override protected void onCreate(Bundle state){
        boolean dark=ThemeStore.palette(this).dark;
        int configured=getResources().getIdentifier(dark?"KaretaWindowDark":"KaretaWindowLight",
            "style",getPackageName());
        setTheme(configured!=0?configured:(dark?android.R.style.Theme_Material_NoActionBar:android.R.style.Theme_Material_Light_NoActionBar));
        super.onCreate(state);
        ThemeStore.bars(this);
    }
    @Override public void onAttachedToWindow(){
        super.onAttachedToWindow();
        ThemeStore.bars(this);
        if(Build.VERSION.SDK_INT>=30)removeBarsListener=Api30.listen(this);
        queueBars();
    }
    @Override public void onDetachedFromWindow(){
        getWindow().getDecorView().removeCallbacks(refreshBars);
        if(removeBarsListener!=null){removeBarsListener.run();removeBarsListener=null;}
        super.onDetachedFromWindow();
    }
    // Keep API30-only controller types out of instance fields on API28-29.
    private static final class Api30 {
        static Runnable listen(ThemedActivity activity){
            WindowInsetsController controller=activity.getWindow().getInsetsController();
            if(controller==null)return null;
            WindowInsetsController.OnControllableInsetsChangedListener listener=(ignored,types)->{
                if((types&WindowInsets.Type.systemBars())!=0)activity.queueBars();
            };
            controller.addOnControllableInsetsChangedListener(listener);
            return ()->controller.removeOnControllableInsetsChangedListener(listener);
        }
    }
    @Override protected void onPostResume(){
        super.onPostResume();
        queueBars();
    }
    private void queueBars(){
        View decor=getWindow().getDecorView();
        decor.removeCallbacks(refreshBars);
        decor.postOnAnimation(refreshBars);
        // A floating dialog or the keyboard may transfer the system bars after
        // the initial focus callback. Reassert the selected appearance on a few
        // bounded later frames; no polling and never while another window owns focus.
        decor.postDelayed(refreshBars,120);
        decor.postDelayed(refreshBars,450);
    }
    @Override public void onWindowFocusChanged(boolean hasFocus){
        super.onWindowFocusChanged(hasFocus);
        if(hasFocus){ThemeStore.bars(this);queueBars();}
    }
}
