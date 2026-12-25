package org.microcore.genesis.lab;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import static org.microcore.genesis.lab.HomeStyle.*;

/** Reference-inspired calm profile with ceramic controls. Visual only; no invented identity/status. */
final class AccountSurface {
    static final int WARM=0xffb44203, PALE=0xfffff1e7;
    static void ceramic(View v,int radius,boolean click){
        Context c=v.getContext();
        ThemePalette p=ThemeStore.palette(c);
        boolean brand=ThemeStore.current(c)==ThemePalette.Theme.BRAND;
        CeramicDrawable d=brand?new CeramicDrawable(c,radius,0xffffffff,0xfff1f0ee,0xffdeddda,0xffffffff)
            :new CeramicDrawable(c,radius,p.paper,p.tint,p.border,p.highlight);
        v.setBackground(click?new RippleDrawable(ColorStateList.valueOf((p.accentText&0x00ffffff)|0x18000000),d,shape(c,PAPER,radius,0)):d);
        v.setElevation(dp(c,2));
    }
    static View profile(Context c) {
        LinearLayout hero=new LinearLayout(c);hero.setOrientation(LinearLayout.VERTICAL);hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setClipChildren(false);hero.setClipToPadding(false);pad(hero,2,2);
        FrameLayout artwork=new FrameLayout(c);artwork.setClipChildren(false);artwork.setClipToPadding(false);
        View banner=new View(c);ThemePalette palette=ThemeStore.palette(c);boolean brand=ThemeStore.current(c)==ThemePalette.Theme.BRAND;
        GradientDrawable gradient=new GradientDrawable(GradientDrawable.Orientation.TL_BR,brand?new int[]{0xffffd4bf,0xffffecd5,0xfff6d9d0}
            :new int[]{palette.tint,palette.paper,palette.border});gradient.setCornerRadius(dp(c,24));banner.setBackground(gradient);
        artwork.addView(banner,new FrameLayout.LayoutParams(-1,dp(c,72)));
        LinearLayout badge=new LinearLayout(c);badge.setGravity(Gravity.CENTER);ceramic(badge,28,false);
        badge.addView(new HomeStyle.Icon(c,"person",WARM),new LinearLayout.LayoutParams(dp(c,36),dp(c,36)));
        FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(dp(c,64),dp(c,64),Gravity.TOP|Gravity.CENTER_HORIZONTAL);pos.topMargin=dp(c,32);artwork.addView(badge,pos);
        hero.addView(artwork,new LinearLayout.LayoutParams(-1,dp(c,100)));
        TextView title=label(c,"Мой аккаунт",23,INK,true);title.setGravity(Gravity.CENTER);title.setAccessibilityHeading(true);add(hero,title,2);
        TextView detail=label(c,"Локальный профиль KARETA",13,MUTED,false);detail.setGravity(Gravity.CENTER);add(hero,detail,3);
        return hero;
    }
    static View tile(Context c,String icon,String caption,String detail,Runnable action){
        LinearLayout card=new LinearLayout(c);card.setOrientation(LinearLayout.VERTICAL);card.setGravity(Gravity.START);card.setMinimumHeight(dp(c,100));pad(card,12,10);
        ceramic(card,20,true);
        card.addView(new HomeStyle.Icon(c,icon,WARM),new LinearLayout.LayoutParams(dp(c,34),dp(c,34)));
        TextView title=label(c,caption,14,INK,true);add(card,title,8);
        add(card,label(c,detail,12,MUTED,false),3);
        card.setFocusable(true);card.setContentDescription(caption);card.setOnClickListener(v->action.run());return card;
    }
    static View pair(Context c,View left,View right){
        LinearLayout row=new LinearLayout(c);row.setGravity(Gravity.CENTER_VERTICAL);row.setClipToPadding(false);row.setClipChildren(false);
        LinearLayout.LayoutParams a=new LinearLayout.LayoutParams(0,-1,1),b=new LinearLayout.LayoutParams(0,-1,1);b.leftMargin=dp(c,10);
        row.addView(left,a);row.addView(right,b);return row;
    }
    static View setting(Context c,String icon,String caption,String detail,Runnable action){
        LinearLayout row=new LinearLayout(c);row.setGravity(Gravity.CENTER_VERTICAL);row.setMinimumHeight(dp(c,56));pad(row,10,8);surface(row,PAPER,16,0,true);
        row.addView(new HomeStyle.Icon(c,icon,GRAPHITE),new LinearLayout.LayoutParams(dp(c,28),dp(c,28)));
        LinearLayout copy=new LinearLayout(c);copy.setOrientation(LinearLayout.VERTICAL);pad(copy,10,0);add(copy,label(c,caption,14,INK,true),0);add(copy,label(c,detail,12,MUTED,false),3);
        row.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(new HomeStyle.Icon(c,"chevron",MUTED),new LinearLayout.LayoutParams(dp(c,20),dp(c,20)));
        row.setFocusable(true);row.setContentDescription(caption);row.setOnClickListener(v->action.run());return row;
    }
}
