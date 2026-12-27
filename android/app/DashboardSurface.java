package org.microcore.genesis.lab;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
/** Restrained tactile surfaces for existing dashboard controls; no navigation side effects. */
final class DashboardSurface {
    private DashboardSurface(){}
    static void card(View view,int radius,boolean pressable){apply(view,radius,false,pressable);}
    static void badge(View view,int radius,boolean pressable){apply(view,radius,true,pressable);}
    private static void apply(View view,int radius,boolean badge,boolean pressable){
        radius=Math.min(radius,16);
        Context c=view.getContext();ThemePalette p=ThemeStore.palette(c);DashboardTones t=DashboardTones.of(p);
        Drawable surface=badge?new CeramicDrawable(c,radius,t.iconTop,t.iconBottom,t.iconEdge,t.iconGlint)
            :new CeramicDrawable(c,radius,t.top,t.bottom,t.edge,t.glint);
        if(pressable)surface=new RippleDrawable(ColorStateList.valueOf((p.accentText&0x00ffffff)|0x18000000),surface,HomeStyle.shape(c,HomeStyle.PAPER,radius,0));
        view.setBackground(surface);
        view.setElevation(HomeStyle.dp(c,badge?1:2));
    }
}
