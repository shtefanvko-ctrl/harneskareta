package org.microcore.genesis.lab;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import static org.microcore.genesis.lab.HomeStyle.*;

/** Quiet, source-bound community surface. A missing source is not a fabricated post or roster. */
final class CommunityFeedSurface {
    private CommunityFeedSurface(){}
    static final String CHAT_TITLE="Чаты сообщества";
    static final String REPAIR_UNAVAILABLE_TITLE="Работы пока не загружены";
    static final String QUESTIONS_UNAVAILABLE_TITLE="Вопросы пока не загружены";
    static final String CHAT_SUBTITLE="Внутри Кареты";
    static final String UNAVAILABLE_SUBTITLE="Лента появится после подключения источника.";
    private static LinearLayout row(Context c,String glyph,String title,String subtitle,boolean active){
        LinearLayout row=new LinearLayout(c);row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClipChildren(false);row.setClipToPadding(false);pad(row,12,9);
        row.setMinimumHeight(dp(c,62));DashboardSurface.card(row,14,active);
        // The icon is bare, not another button or a concentric badge.
        HomeStyle.Icon icon=new HomeStyle.Icon(c,glyph,active?ACCENT:MUTED);
        row.addView(icon,new LinearLayout.LayoutParams(dp(c,28),dp(c,28)));
        LinearLayout labels=new LinearLayout(c);labels.setOrientation(LinearLayout.VERTICAL);
        add(labels,label(c,title,15,INK,true),0);
        add(labels,label(c,subtitle,12,MUTED,false),3);
        LinearLayout.LayoutParams width=new LinearLayout.LayoutParams(0,-2,1);width.leftMargin=dp(c,10);
        row.addView(labels,width);
        if(active)row.addView(new HomeStyle.Icon(c,"chevron",MUTED),new LinearLayout.LayoutParams(dp(c,18),dp(c,18)));
        return row;
    }
    static View chats(Context c,Runnable action){
        LinearLayout card=row(c,"chat",CHAT_TITLE,CHAT_SUBTITLE,true);
        card.setContentDescription(CHAT_TITLE);card.setFocusable(true);
        card.setOnClickListener(v->action.run());return card;
    }
    static View unavailable(Context c,boolean questions){
        // No fictitious person, post, timestamp, counter or engagement action.
        return row(c,"grid",questions?QUESTIONS_UNAVAILABLE_TITLE:REPAIR_UNAVAILABLE_TITLE,UNAVAILABLE_SUBTITLE,false);
    }
}
