package org.microcore.genesis.lab;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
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
        DashboardSurface.card(v,radius,click);
    }
    static View profile(Context c) {
        LinearLayout hero=new LinearLayout(c);hero.setOrientation(LinearLayout.VERTICAL);hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setClipChildren(false);hero.setClipToPadding(false);pad(hero,2,2);
        FrameLayout artwork=new FrameLayout(c);artwork.setClipChildren(false);artwork.setClipToPadding(false);
        View banner=new View(c);LivePalette.bind(banner,"background",w->{Context context=w.getContext();ThemePalette palette=ThemeStore.palette(context);boolean brand=ThemeStore.current(context)==ThemePalette.Theme.BRAND;
            GradientDrawable gradient=new GradientDrawable(GradientDrawable.Orientation.TL_BR,brand?new int[]{0xffffd4bf,0xffffecd5,0xfff6d9d0}
                :new int[]{palette.tint,palette.paper,palette.border});gradient.setCornerRadius(dp(context,24));w.setBackground(gradient);});
        artwork.addView(banner,new FrameLayout.LayoutParams(-1,dp(c,72)));
        LinearLayout badge=new LinearLayout(c);badge.setGravity(Gravity.CENTER);ceramic(badge,28,false);
        badge.addView(new HomeStyle.Icon(c,"person",ACCENT),new LinearLayout.LayoutParams(dp(c,36),dp(c,36)));
        FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(dp(c,64),dp(c,64),Gravity.TOP|Gravity.CENTER_HORIZONTAL);pos.topMargin=dp(c,32);artwork.addView(badge,pos);
        hero.addView(artwork,new LinearLayout.LayoutParams(-1,dp(c,100)));
        TextView title=label(c,"Мой аккаунт",23,INK,true);title.setGravity(Gravity.CENTER);title.setAccessibilityHeading(true);add(hero,title,2);
        TextView detail=label(c,"Локальный профиль KARETA",13,MUTED,false);detail.setGravity(Gravity.CENTER);add(hero,detail,3);
        int preference=ThemeStore.setupRole(c);if(FirstSetupFlow.validRole(preference)&&preference!=FirstSetupFlow.CLIENT){TextView local=label(c,"Предпочтение: "+FirstSetupFlow.ROLES[preference]+" · клиентский интерфейс",12,MUTED,false);local.setGravity(Gravity.CENTER);add(hero,local,3);}
        return hero;
    }
    // Two compact columns when available; a full-width horizontal card when
    // display size or font scale would split long Russian labels.
    static boolean stackCards(Context c) {
        android.content.res.Configuration config=c.getResources().getConfiguration();
        int screen=config.screenWidthDp;
        if(screen<=0)screen=Math.round(c.getResources().getDisplayMetrics().widthPixels/
            c.getResources().getDisplayMetrics().density);
        float minCard=138f*Math.max(1f,config.fontScale);
        return (screen-42f)/2f<minCard;
    }
    static View tile(Context c,String icon,String caption,String detail,Runnable action){
        boolean stacked=stackCards(c);
        LinearLayout card=new LinearLayout(c);
        card.setOrientation(stacked?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        card.setGravity(stacked?Gravity.CENTER_VERTICAL:Gravity.START);
        card.setMinimumHeight(dp(c,stacked?72:100));pad(card,12,10);
        ceramic(card,20,true);
        FrameLayout mark=new FrameLayout(c);DashboardSurface.badge(mark,15,false);
        mark.addView(new HomeStyle.Icon(c,icon,ACCENT),new FrameLayout.LayoutParams(dp(c,29),dp(c,29),Gravity.CENTER));
        card.addView(mark,new LinearLayout.LayoutParams(dp(c,44),dp(c,44)));
        LinearLayout text=new LinearLayout(c);text.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams copy=stacked?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2);
        if(stacked)copy.leftMargin=dp(c,12);else copy.topMargin=dp(c,8);
        TextView title=label(c,caption,14,INK,true);
        title.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
        title.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        add(text,title,0);add(text,label(c,detail,12,MUTED,false),3);
        card.addView(text,copy);
        card.setFocusable(true);card.setContentDescription(caption);card.setOnClickListener(v->action.run());return card;
    }
    static View pair(Context c,View left,View right){
        boolean stacked=stackCards(c);
        LinearLayout row=new LinearLayout(c);
        row.setOrientation(stacked?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);row.setClipToPadding(false);row.setClipChildren(false);
        LinearLayout.LayoutParams a=stacked?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-1,1);
        LinearLayout.LayoutParams b=stacked?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-1,1);
        if(stacked)b.topMargin=dp(c,10);else b.leftMargin=dp(c,10);
        row.addView(left,a);row.addView(right,b);return row;
    }
    static View setting(Context c,String icon,String caption,String detail,Runnable action){
        LinearLayout row=new LinearLayout(c);row.setGravity(Gravity.CENTER_VERTICAL);row.setMinimumHeight(dp(c,60));pad(row,10,8);DashboardSurface.card(row,18,true);
        FrameLayout mark=new FrameLayout(c);DashboardSurface.badge(mark,14,false);
        mark.addView(new HomeStyle.Icon(c,icon,ACCENT),new FrameLayout.LayoutParams(dp(c,24),dp(c,24),Gravity.CENTER));
        row.addView(mark,new LinearLayout.LayoutParams(dp(c,40),dp(c,40)));
        LinearLayout copy=new LinearLayout(c);copy.setOrientation(LinearLayout.VERTICAL);pad(copy,10,0);add(copy,label(c,caption,14,INK,true),0);add(copy,label(c,detail,12,MUTED,false),3);
        row.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(new HomeStyle.Icon(c,"chevron",MUTED),new LinearLayout.LayoutParams(dp(c,20),dp(c,20)));
        row.setFocusable(true);row.setContentDescription(caption);row.setOnClickListener(v->action.run());return row;
    }
}
