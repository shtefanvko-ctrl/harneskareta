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
    private static final int DARK=0xff191c20,LIGHT=0xfff2f2f3,SUB=0xffa5aab0,ORANGE=0xfffc6606;
    private TextView copy(String title,int size,int color,boolean strong,boolean initial){
        if(!initial)return label(host,title,size,color,strong);
        TextView v=new TextView(host);v.setText(title);v.setTextSize(size);v.setTextColor(color);
        if(strong)v.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);return v;
    }
    private void initialAction(TextView v,int fill){
        android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(host,10));v.setBackground(d);
    }
    private LinearLayout item(String icon,String title,String detail,boolean initial){
        LinearLayout row=new LinearLayout(host);row.setGravity(Gravity.CENTER_VERTICAL);
        if(!initial)DashboardSurface.card(row,18,false);pad(row,8,8);
        FrameLayout badge=new FrameLayout(host);if(!initial)DashboardSurface.badge(badge,13,false);
        HomeStyle.Icon glyph=new HomeStyle.Icon(host,icon,ACCENT);if(initial)glyph.setMenuColor(ORANGE);
        badge.addView(glyph,new FrameLayout.LayoutParams(dp(host,24),dp(host,24),Gravity.CENTER));
        row.addView(badge,new LinearLayout.LayoutParams(dp(host,38),dp(host,38)));
        LinearLayout copy=new LinearLayout(host);copy.setOrientation(LinearLayout.VERTICAL);pad(copy,9,0);
        add(copy,copy(title,15,initial?LIGHT:INK,true,initial),0);add(copy,copy(detail,13,initial?SUB:MUTED,false,initial),3);
        row.addView(copy,new LinearLayout.LayoutParams(0,-2,1));return row;
    }
    void show(Runnable configure,Runnable decline,boolean initial){
        if(host.isFinishing()||host.isDestroyed()||(dialog!=null&&dialog.isShowing()))return;
        final Dialog opened=new Dialog(host);opened.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final boolean[] consumed={false};
        FrameLayout surround=new FrameLayout(host);surround.setClipChildren(false);surround.setClipToPadding(false);if(initial)surround.setBackgroundColor(DARK);else pad(surround,8,8);
        LinearLayout panel=new LinearLayout(host);panel.setOrientation(LinearLayout.VERTICAL);if(initial)panel.setBackgroundColor(DARK);else DashboardSurface.card(panel,26,false);pad(panel,12,12);
        LinearLayout header=new LinearLayout(host);header.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout badge=new FrameLayout(host);if(!initial)DashboardSurface.badge(badge,15,false);
        HomeStyle.Icon headerGlyph=new HomeStyle.Icon(host,"activity",ACCENT);if(initial)headerGlyph.setMenuColor(ORANGE);
        badge.addView(headerGlyph,new FrameLayout.LayoutParams(dp(host,25),dp(host,25),Gravity.CENTER));
        header.addView(badge,new LinearLayout.LayoutParams(dp(host,40),dp(host,40)));
        TextView title=copy("Доступы Кареты",20,initial?LIGHT:INK,true,initial);title.setAccessibilityHeading(true);
        LinearLayout.LayoutParams titleSize=new LinearLayout.LayoutParams(0,-2,1);titleSize.leftMargin=dp(host,10);header.addView(title,titleSize);
        add(panel,header,0);
        if(initial){add(panel,copy("Правила и доступы",16,LIGHT,true,true),4);add(panel,copy("Официальные правила пока готовятся. Разрешения добровольны.",12,SUB,false,true),4);}
        add(panel,copy("Можно отказаться и пользоваться приложением.",13,initial?SUB:MUTED,false,initial),5);
        ScrollView scroll=new ScrollView(host);scroll.setClipChildren(true);scroll.setClipToPadding(true);
        LinearLayout content=new LinearLayout(host);content.setOrientation(LinearLayout.VERTICAL);pad(content,5,6);
        content.setClipChildren(false);content.setClipToPadding(false);
        add(content,item("qr","Камера","Только для QR.",initial),0);
        add(content,item("person","Контакты","Локальный список. Отправка в KARETA требует отдельного согласия.",initial),8);
        add(content,item("pin","Приблизительная геолокация","Определение города на телефоне, без отправки координат.",initial),8);
        add(content,item("bell","Уведомления","Разрешение Android для будущих сообщений; серверная доставка пока не подключена.",initial),8);
        add(content,item("chat","Вход через WhatsApp","Планируется. Чтение SMS и чатов не требуется.",initial),8);
        add(content,item("grid","Справочники Linux","Отдельно на главной: сначала сопряжение, затем подтверждение списка и объёма.",initial),8);
        scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        LinearLayout.LayoutParams scrollSize=new LinearLayout.LayoutParams(-1,0,1);scrollSize.topMargin=dp(host,5);panel.addView(scroll,scrollSize);
        // The two decisions remain visible at large font; neither requires consent.
        LinearLayout buttons=new LinearLayout(host);buttons.setGravity(Gravity.CENTER_VERTICAL);buttons.setOrientation(LinearLayout.VERTICAL);
        TextView next=copy("Настроить доступы",15,initial?DARK:ACCENT,true,initial);next.setGravity(Gravity.CENTER);next.setMinHeight(dp(host,48));if(initial)initialAction(next,ORANGE);else DashboardSurface.card(next,15,true);next.setFocusable(true);
        TextView skip=copy("Не сейчас",15,initial?LIGHT:INK,true,initial);skip.setGravity(Gravity.CENTER);skip.setMinHeight(dp(host,48));if(initial)initialAction(skip,0xff25292d);else DashboardSurface.card(skip,15,true);skip.setFocusable(true);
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
                window.setBackgroundDrawable(new ColorDrawable(initial?DARK:Color.TRANSPARENT));
                window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                window.setDimAmount(ThemeStore.dialogDim(host));window.setGravity(Gravity.CENTER);
                if(initial){
                    window.setLayout(-1,-1);window.setStatusBarColor(DARK);window.setNavigationBarColor(DARK);window.getDecorView().setSystemUiVisibility(0);
                    if(android.os.Build.VERSION.SDK_INT>=30){window.setDecorFitsSystemWindows(true);if(window.getInsetsController()!=null)window.getInsetsController().setSystemBarsAppearance(0,android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);}
                }else{window.setLayout(safe[0],safe[1]);ThemeStore.dialogBars(window,host);
                    surround.post(()->{if(dialog==opened&&opened.isShowing())ThemeStore.dialogBars(window,host);});}
            }
        }catch(WindowManager.BadTokenException e){dialog=null;}
    }
}
