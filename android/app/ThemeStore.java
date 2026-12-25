package org.microcore.genesis.lab;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;

/** Local visual preference only. No catalog, authentication or business side effects. */
final class ThemeStore {
    private ThemeStore(){}
    static final String PREFS="kareta_visual_theme_v1", KEY="theme";
    private static SharedPreferences prefs(Context context){return context.getApplicationContext().getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
    static ThemePalette.Theme current(Context context){
        try{return ThemeSelection.restore(prefs(context).getString(KEY,null)).active;}
        catch(ClassCastException invalid){return ThemePalette.Theme.BRAND;}
    }
    static ThemePalette palette(Context context){return ThemePalette.select(current(context));}
    static int background(Context context,int token){return ThemeRoles.background(current(context),token);}
    static int foreground(Context context,int token){return ThemeRoles.foreground(current(context),token);}
    enum Change { UNCHANGED, SAVED, FAILED }
    static Change select(Context context,ThemePalette.Theme requested){
        ThemeSelection prior=ThemeSelection.restore(current(context).name());
        ThemeSelection next=prior.choose(requested);
        if(next==prior)return Change.UNCHANGED; // no write for repeated selection
        return prefs(context).edit().putString(KEY,next.stored()).commit()?Change.SAVED:Change.FAILED;
    }
    static void bars(Activity activity){
        ThemePalette p=palette(activity);
        activity.getWindow().setStatusBarColor(p.background);
        activity.getWindow().setNavigationBarColor(p.background);
        View decor=activity.getWindow().getDecorView();
        // Do not mix deprecated visibility flags with InsetsController on modern Android.
        if(android.os.Build.VERSION.SDK_INT>=30){
            android.view.WindowInsetsController controller=activity.getWindow().getInsetsController();
            if(controller!=null){
                int appearance=android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    |android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(p.dark?0:appearance,appearance);
            }
        }else{
            int mask=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            int flags=decor.getSystemUiVisibility();
            decor.setSystemUiVisibility(p.dark ? flags&~mask : flags|mask);
        }
    }
}
