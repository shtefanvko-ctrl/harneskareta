package org.microcore.genesis.lab;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
/** Restrained tactile surfaces for existing dashboard controls; no navigation side effects. */
final class DashboardSurface {
    private DashboardSurface(){}
    static void card(View view,int radius,boolean pressable){bind(view,radius,false,pressable);}
    static void card(View view,int radius,boolean pressable,ThemePalette palette){LivePalette.clear(view,"background");apply(view,radius,false,pressable,palette);}
    static void badge(View view,int radius,boolean pressable){bind(view,radius,true,pressable);}
    static void badge(View view,int radius,boolean pressable,ThemePalette palette){LivePalette.clear(view,"background");apply(view,radius,true,pressable,palette);}
    private static void bind(View v,int radius,boolean badge,boolean pressable){LivePalette.bind(v,"background",w->apply(w,radius,badge,pressable,ThemeStore.palette(w.getContext())));}
    private static void apply(View view,int radius,boolean badge,boolean pressable,ThemePalette p){
        radius=FlatContentTokens.radius(radius);
        Context c=view.getContext();
        GradientDrawable base=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,FlatContentTokens.surface(p,badge));
        base.setCornerRadius(HomeStyle.dp(c,radius));
        Drawable surface=base;
        if(pressable)surface=new RippleDrawable(ColorStateList.valueOf((p.accentText&0x00ffffff)|0x18000000),surface,HomeStyle.shape(c,HomeStyle.PAPER,radius,0));
        view.setBackground(surface);
        view.setElevation(0);
    }
}
