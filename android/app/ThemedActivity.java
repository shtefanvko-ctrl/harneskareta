package org.microcore.genesis.lab;
import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;

/** Installs matching native widget and dialog theme before inflation. */
abstract class ThemedActivity extends Activity {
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
        setTheme(dark?android.R.style.Theme_Material_NoActionBar:android.R.style.Theme_Material_Light_NoActionBar);
        super.onCreate(state);
        ThemeStore.bars(this);
    }
    @Override public void onWindowFocusChanged(boolean hasFocus){
        super.onWindowFocusChanged(hasFocus);
        if(hasFocus)getWindow().getDecorView().post(()->{if(hasWindowFocus())ThemeStore.bars(this);});
    }
}
