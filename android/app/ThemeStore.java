package org.microcore.genesis.lab;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;

/** Local visual preference only. No catalog, authentication or business side effects. */
final class ThemeStore {
    private ThemeStore(){}
    static final String PREFS="kareta_visual_theme_v1", KEY=VisualPreferenceState.THEME;
    private static final VisualPreferenceState confirmed=new VisualPreferenceState();
    private static final ScopedThemePreview preview=new ScopedThemePreview();
    private static Activity owner(Context c){
        while(c!=null){if(c instanceof Activity)return (Activity)c;
            if(!(c instanceof android.content.ContextWrapper))return null;
            Context next=((android.content.ContextWrapper)c).getBaseContext();if(next==c)return null;c=next;}
        return null;
    }
    static boolean preview(Activity host,ThemePalette.Theme next){return preview.choose(host,saved(host),next);}
    static boolean cancelPreview(Activity host){return preview.cancel(host);}
    static ThemePalette.Theme saved(Context c){return confirmed.theme(backend(c));}
    private static VisualPreferenceState.Backend backend(Context context){
        final Context app=context.getApplicationContext();
        return new VisualPreferenceState.Backend(){
            private SharedPreferences prefs(){return app.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
            @Override public String read(String key){return prefs().getString(key,null);}
            @Override public boolean write(String key,String value){return prefs().edit().putString(key,value).commit();}
            @Override public boolean writeSetup(String theme,String font,String role){return prefs().edit().putString(VisualPreferenceState.THEME,theme).putString(VisualPreferenceState.FONT,font).putString(VisualPreferenceState.ROLE,role).commit();}
        };
    }
    static int setupRole(Context c){return confirmed.setupRole(backend(c));}
    static Change completeSetup(Context c,FirstSetupFlow choice){return Change.valueOf(confirmed.completeSetup(backend(c),choice).name());}
    static ThemePalette.Theme current(Context context){return preview.visible(owner(context),saved(context));}
    static BodyFont currentFont(Context context){return confirmed.font(backend(context));}
    static Change selectFont(Context context,BodyFont font){return Change.valueOf(confirmed.selectFont(backend(context),font).name());}
    static ThemePalette palette(Context context){return ThemePalette.select(current(context));}
    // Android 15 dims the host's light three-button protection surface too.
    // Keep a floating graphite dialog's system glyphs readable without changing
    // the real modal/host palette. Light palettes retain the original depth.
    static float dialogDim(Context context){return palette(context).dark?.16f:.36f;}
    static int background(Context context,int token){return ThemeRoles.background(current(context),token);}
    static int foreground(Context context,int token){return ThemeRoles.foreground(current(context),token);}
    enum Change { UNCHANGED, SAVED, FAILED }
    static Change select(Context context,ThemePalette.Theme requested){
        return Change.valueOf(confirmed.selectTheme(backend(context),requested).name());
    }
    private static final int NAV_PROTECTION=0xffeceff2;
    private static boolean threeButtonProtection(ThemePalette palette,android.view.WindowInsets insets){
        if(!palette.dark||android.os.Build.VERSION.SDK_INT<35)return false;
        if(insets==null)return true; // conservative before the first insets dispatch
        android.graphics.Insets t=insets.getInsets(android.view.WindowInsets.Type.tappableElement());
        return t.bottom>0||t.left>0||t.right>0;
    }
    // Android 15 three-button SystemUI can retain dark glyphs despite the app's
    // requested dark appearance. Protect only that system-owned tappable inset,
    // never the app's navigation cards or the gesture navigation area.
    static void protectNavigation(View root,android.view.WindowInsets insets){
        ThemePalette p=palette(root.getContext());
        // The view controller is attached by this point; don't depend solely on
        // the controller available before creation of the first decor surface.
        if(android.os.Build.VERSION.SDK_INT>=30){
            android.view.WindowInsetsController controller=root.getWindowInsetsController();
            if(controller!=null)applyAppearance(controller,p,threeButtonProtection(p,insets),imeVisible(insets));
        }
        if(!threeButtonProtection(p,insets)||insets==null){
            if(root.getBackground() instanceof NavigationProtection)root.setBackgroundColor(p.background);
            return;
        }
        android.graphics.Insets t=insets.getInsets(android.view.WindowInsets.Type.tappableElement());
        android.graphics.drawable.Drawable prior=root.getBackground();
        if(prior instanceof NavigationProtection && ((NavigationProtection)prior).matches(p.background,t.left,t.right,t.bottom))return;
        root.setBackground(new NavigationProtection(p.background,t.left,t.right,t.bottom));
    }
    private static final class NavigationProtection extends android.graphics.drawable.Drawable {
        private final int surface;
        private final int left,right,bottom;
        private final android.graphics.Paint paint=new android.graphics.Paint();
        private int alpha=255;
        NavigationProtection(int surface,int left,int right,int bottom){this.surface=surface;this.left=left;this.right=right;this.bottom=bottom;}
        boolean matches(int color,int l,int r,int b){return surface==color&&left==l&&right==r&&bottom==b;}
        @Override public void draw(android.graphics.Canvas canvas){
            android.graphics.Rect r=getBounds();
            paint.setColor(surface);paint.setAlpha(alpha);canvas.drawRect(r,paint);
            paint.setColor(NAV_PROTECTION);paint.setAlpha(alpha);
            if(bottom>0)canvas.drawRect(r.left,Math.max(r.top,r.bottom-bottom),r.right,r.bottom,paint);
            if(left>0)canvas.drawRect(r.left,r.top,Math.min(r.right,r.left+left),r.bottom,paint);
            if(right>0)canvas.drawRect(Math.max(r.left,r.right-right),r.top,r.right,r.bottom,paint);
        }
        @Override public void setAlpha(int alpha){this.alpha=alpha;invalidateSelf();}
        @Override public void setColorFilter(android.graphics.ColorFilter f){paint.setColorFilter(f);invalidateSelf();}
        @Override public int getOpacity(){return alpha==255?android.graphics.PixelFormat.OPAQUE:android.graphics.PixelFormat.TRANSLUCENT;}
    }
    private static boolean imeVisible(android.view.WindowInsets insets){
        return android.os.Build.VERSION.SDK_INT>=30&&insets!=null&&insets.isVisible(android.view.WindowInsets.Type.ime());
    }
    private static void applyAppearance(android.view.WindowInsetsController controller,ThemePalette p,boolean protectedBar,boolean ime){
        int status=android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
        int nav=android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        // Do not force dark glyphs onto the IME's dark navigation strip.
        controller.setSystemBarsAppearance((p.dark?0:status)|(!ime&&(!p.dark||protectedBar)?nav:0),status|nav);
    }
    // Floating app-owned dialogs must request the same system glyph appearance as
    // their Activity. Otherwise the IME/dialog transition can leave SystemUI using
    // white glyphs on a light host, even after its own window regains focus.
    static void dialogBars(android.view.Window window,Activity host){
        if(window==null||host.isDestroyed())return;
        ThemePalette p=palette(host);View decor=window.getDecorView();
        boolean protectedBar=threeButtonProtection(p,host.getWindow().getDecorView().getRootWindowInsets());
        if(android.os.Build.VERSION.SDK_INT>=30){
            android.view.WindowInsetsController c=decor.getWindowInsetsController();
            if(c==null)c=window.getInsetsController();
            if(c!=null)applyAppearance(c,p,protectedBar,imeVisible(decor.getRootWindowInsets()));
        }else{
            int status=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR,nav=View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            int flags=decor.getSystemUiVisibility()&~(status|nav);
            decor.setSystemUiVisibility(flags|(p.dark?0:status|nav));
        }
    }
    // Initial full-screen content is dark, but the host may own the actual
    // system insets on API 35. Do not dim those insets or force the wrong glyph
    // polarity. Keep the host's verified system-bar appearance independent of
    // the dark presentation. No effect on ordinary floating dialogs or IME.
    static void initialPresentationBars(android.view.Window window,Activity host){
        if(window==null||host.isDestroyed())return;
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(0f);
        ThemePalette p=palette(host);
        window.setStatusBarColor(p.background);
        window.setNavigationBarColor(threeButtonProtection(p,host.getWindow().getDecorView().getRootWindowInsets())?NAV_PROTECTION:p.background);
        if(android.os.Build.VERSION.SDK_INT>=30)window.setDecorFitsSystemWindows(true);
        dialogBars(window,host);
    }
    /** Full-screen first-setup uses the staged palette, not the last saved theme. */
    static void presentationBars(android.view.Window window,Activity host,ThemePalette p){
        if(window==null||host.isDestroyed()||p==null)return;
        View decor=window.getDecorView();
        android.view.WindowInsets insets=decor.getRootWindowInsets();
        if(insets==null)insets=host.getWindow().getDecorView().getRootWindowInsets();
        boolean protectedBar=threeButtonProtection(p,insets);
        window.setStatusBarColor(p.background);
        window.setNavigationBarColor(protectedBar?NAV_PROTECTION:p.background);
        if(android.os.Build.VERSION.SDK_INT>=30){
            window.setDecorFitsSystemWindows(true);
            android.view.WindowInsetsController controller=window.getInsetsController();
            if(controller!=null)applyAppearance(controller,p,protectedBar,imeVisible(insets));
        }else{
            int mask=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            int flags=decor.getSystemUiVisibility();
            decor.setSystemUiVisibility(p.dark?flags&~mask:flags|mask);
        }
    }
    static void bars(Activity activity){
        ThemePalette p=palette(activity);
        View decor=activity.getWindow().getDecorView();
        boolean protectedBar=threeButtonProtection(p,decor.getRootWindowInsets());
        activity.getWindow().setStatusBarColor(p.background);
        activity.getWindow().setNavigationBarColor(protectedBar?NAV_PROTECTION:p.background);
        // Do not mix deprecated visibility flags with InsetsController on modern Android.
        if(android.os.Build.VERSION.SDK_INT>=30){
            android.view.WindowInsetsController controller=activity.getWindow().getInsetsController();
            if(controller!=null){
                applyAppearance(controller,p,protectedBar,imeVisible(decor.getRootWindowInsets()));
            }
        }else{
            int mask=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            int flags=decor.getSystemUiVisibility();
            decor.setSystemUiVisibility(p.dark ? flags&~mask : flags|mask);
        }
    }
}
