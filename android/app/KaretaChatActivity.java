package org.microcore.genesis.lab;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;
import android.view.View;
import static org.microcore.genesis.lab.HomeStyle.*;

/** Internal chat entry with truthful unavailable state. No simulated messages,
 * user identity, network traffic, or sending before a real chat backend exists. */
public final class KaretaChatActivity extends ThemedActivity {
    private boolean chosen;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        boolean community="community".equals(getIntent().getStringExtra("chat_scope"));
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);pad(body,16,12);
        body.setClipChildren(false);body.setClipToPadding(false);body.setBackgroundColor(ThemeStore.background(this,BACK));scroll.addView(body);
        add(body,sectionHeader(this,community?"Чаты сообщества":"Чаты Гермеса","KARETA",this::finish),0);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setGravity(Gravity.CENTER_HORIZONTAL);
        DashboardSurface.card(panel,24,false);pad(panel,16,24);
        FrameLayout icon=new FrameLayout(this);DashboardSurface.badge(icon,24,false);
        icon.addView(new HomeStyle.Icon(this,community?"people":"chat",ACCENT),new FrameLayout.LayoutParams(dp(this,44),dp(this,44),Gravity.CENTER));
        panel.addView(icon,new LinearLayout.LayoutParams(dp(this,80),dp(this,80)));
        TextView title=label(this,"Чаты пока не подключены",19,INK,true);title.setGravity(Gravity.CENTER);title.setAccessibilityHeading(true);add(panel,title,12);
        TextView status=label(this,community?"Сообщения появятся после подключения сервиса сообщества.":"Живой диалог пока недоступен. Поиск Кареты работает по доступным справочникам.",14,MUTED,false);status.setGravity(Gravity.CENTER);add(panel,status,8);
        add(body,panel,14);
        add(body,action("contact","Активировать аккаунт","Подтверждение номера",()->finishWith("activate")),12);
        if(!community)add(body,action("search","Поиск в Карете","Локальные справочники",()->finishWith("search")),8);
        else add(body,action("grid","Вернуться в сообщество","Лента и категории",this::finish),8);
        setContentView(scroll);
    }
    private View action(String icon,String title,String detail,Runnable run){
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setMinimumHeight(dp(this,56));DashboardSurface.card(row,20,true);pad(row,10,10);
        row.addView(new HomeStyle.Icon(this,icon,ACCENT),new LinearLayout.LayoutParams(dp(this,32),dp(this,32)));
        LinearLayout copy=new LinearLayout(this);copy.setOrientation(LinearLayout.VERTICAL);pad(copy,10,0);add(copy,label(this,title,15,INK,true),0);add(copy,label(this,detail,12,MUTED,false),3);
        row.addView(copy,new LinearLayout.LayoutParams(0,-2,1));row.addView(new HomeStyle.Icon(this,"chevron",MUTED),new LinearLayout.LayoutParams(dp(this,20),dp(this,20)));
        row.setContentDescription(title);row.setFocusable(true);row.setOnClickListener(v->run.run());return row;
    }
    private void finishWith(String action){if(chosen||isFinishing())return;chosen=true;setResult(RESULT_OK,new Intent().putExtra("chat_action",action));finish();}
}
