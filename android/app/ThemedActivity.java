package org.microcore.genesis.lab;
import android.app.Activity;
import android.os.Bundle;

/** Installs matching native widget and dialog theme before inflation. */
abstract class ThemedActivity extends Activity {
    @Override protected void onCreate(Bundle state){
        boolean dark=ThemeStore.palette(this).dark;
        setTheme(dark?android.R.style.Theme_Material_NoActionBar:android.R.style.Theme_Material_Light_NoActionBar);
        super.onCreate(state);
        ThemeStore.bars(this);
    }
    @Override public void onWindowFocusChanged(boolean hasFocus){
        super.onWindowFocusChanged(hasFocus);
        if(hasFocus)ThemeStore.bars(this);
    }
}
