package org.microcore.genesis.lab;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import static org.microcore.genesis.lab.HomeStyle.*;

/** App-owned explanation only. The OS remains responsible for permission decisions. */
final class FirstAccessDialog {
    private final Activity host;
    private Dialog dialog;
    FirstAccessDialog(Activity host){this.host=host;}
    void dismiss(){if(dialog!=null)dialog.dismiss();}
    private LinearLayout item(String icon,String title,String detail){
        LinearLayout row=new LinearLayout(host);row.setGravity(Gravity.CENTER_VERTICAL);
        DashboardSurface.card(row,18,false);pad(row,8,8);
        FrameLayout badge=new FrameLayout(host);DashboardSurface.badge(badge,13,false);
        badge.addView(new HomeStyle.Icon(host,icon,ACCENT),new FrameLayout.LayoutParams(dp(host,24),dp(host,24),Gravity.CENTER));
        row.addView(badge,new LinearLayout.LayoutParams(dp(host,38),dp(host,38)));
        LinearLayout copy=new LinearLayout(host);copy.setOrientation(LinearLayout.VERTICAL);pad(copy,9,0);
        add(copy,label(host,title,15,INK,true),0);add(copy,label(host,detail,13,MUTED,false),3);
        row.addView(copy,new LinearLayout.LayoutParams(0,-2,1));return row;
    }
    void show(Runnable configure,Runnable decline){
        if(host.isFinishing()||host.isDestroyed()||(dialog!=null&&dialog.isShowing()))return;
        final Dialog opened=new Dialog(host);opened.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final boolean[] consumed={false};
        FrameLayout surround=new FrameLayout(host);surround.setClipChildren(false);surround.setClipToPadding(false);pad(surround,8,8);
        LinearLayout panel=new LinearLayout(host);panel.setOrientation(LinearLayout.VERTICAL);DashboardSurface.card(panel,26,false);pad(panel,12,12);
        LinearLayout header=new LinearLayout(host);header.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout badge=new FrameLayout(host);DashboardSurface.badge(badge,15,false);
        badge.addView(new HomeStyle.Icon(host,"activity",ACCENT),new FrameLayout.LayoutParams(dp(host,25),dp(host,25),Gravity.CENTER));
        header.addView(badge,new LinearLayout.LayoutParams(dp(host,40),dp(host,40)));
        TextView title=label(host,"Доступы Кареты",20,INK,true);title.setAccessibilityHeading(true);
        LinearLayout.LayoutParams titleSize=new LinearLayout.LayoutParams(0,-2,1);titleSize.leftMargin=dp(host,10);header.addView(title,titleSize);
        add(panel,header,0);
        add(panel,label(host,"Можно отказаться и пользоваться приложением.",13,MUTED,false),5);
        ScrollView scroll=new ScrollView(host);scroll.setClipChildren(true);scroll.setClipToPadding(true);
        LinearLayout content=new LinearLayout(host);content.setOrientation(LinearLayout.VERTICAL);pad(content,5,6);
        content.setClipChildren(false);content.setClipToPadding(false);
        add(content,item("qr","Камера","Только для QR."),0);
        add(content,item("person","Контакты","Локальный список. Отправка в KARETA требует отдельного согласия."),8);
        add(content,item("pin","Приблизительная геолокация","Определение города на телефоне, без отправки координат."),8);
        add(content,item("bell","Уведомления","Разрешение Android для будущих сообщений; серверная доставка пока не подключена."),8);
        add(content,item("chat","Вход через WhatsApp","Планируется. Чтение SMS и чатов не требуется."),8);
        add(content,item("grid","Справочники Linux","Отдельно на главной: сначала сопряжение, затем подтверждение списка и объёма."),8);
        scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        LinearLayout.LayoutParams scrollSize=new LinearLayout.LayoutParams(-1,0,1);scrollSize.topMargin=dp(host,5);panel.addView(scroll,scrollSize);
        // The two decisions remain visible at large font; neither requires consent.
        LinearLayout buttons=new LinearLayout(host);buttons.setGravity(Gravity.CENTER_VERTICAL);buttons.setOrientation(LinearLayout.VERTICAL);
        TextView next=label(host,"Настроить доступы",15,ACCENT,true);next.setGravity(Gravity.CENTER);next.setMinHeight(dp(host,48));DashboardSurface.card(next,15,true);next.setFocusable(true);
        TextView skip=label(host,"Не сейчас",15,INK,true);skip.setGravity(Gravity.CENTER);skip.setMinHeight(dp(host,48));DashboardSurface.card(skip,15,true);skip.setFocusable(true);
        add(buttons,next,0);add(buttons,skip,6);add(panel,buttons,7);
        Runnable reject=()->{if(consumed[0])return;consumed[0]=true;if(!host.isDestroyed()&&!host.isFinishing())decline.run();};
        skip.setOnClickListener(v->{if(dialog!=opened||!opened.isShowing())return;reject.run();opened.dismiss();});
        next.setOnClickListener(v->{
            if(consumed[0]||dialog!=opened||!opened.isShowing())return;
            consumed[0]=true;opened.dismiss();if(!host.isDestroyed()&&!host.isFinishing())configure.run();
        });
        surround.addView(panel,new FrameLayout.LayoutParams(-1,-1));opened.setContentView(surround);
        opened.setCancelable(true);opened.setCanceledOnTouchOutside(true);
        opened.setOnCancelListener(d->reject.run());
        opened.setOnDismissListener(d->{consumed[0]=true;if(dialog==opened)dialog=null;});
        dialog=opened;
        int[] safe=CityDialogWindow.safe(host,480,680,10,16);
        try{
            opened.show();Window window=opened.getWindow();
            if(window!=null){
                window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                window.setDimAmount(ThemeStore.dialogDim(host));window.setGravity(Gravity.CENTER);
                window.setLayout(safe[0],safe[1]);ThemeStore.dialogBars(window,host);
                surround.post(()->{if(dialog==opened&&opened.isShowing())ThemeStore.dialogBars(window,host);});
            }
        }catch(WindowManager.BadTokenException e){dialog=null;}
    }
}
