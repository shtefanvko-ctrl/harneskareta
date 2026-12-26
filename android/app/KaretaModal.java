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

/** Themed, scrollable native modal for app choices. System consent dialogs remain native. */
final class KaretaModal {
    static final class Action {
        final String icon, title, detail;
        final Runnable perform;
        Action(String icon,String title,String detail,Runnable perform) {
            this.icon=icon;this.title=title;this.detail=detail;this.perform=perform;
        }
    }
    private final Activity activity;
    private Dialog dialog;
    KaretaModal(Activity activity){this.activity=activity;}
    boolean isShowing(){return dialog!=null&&dialog.isShowing();}
    void dismiss(){if(dialog!=null)dialog.dismiss();}
    void show(String icon,String title,String caption,Action... actions) {
        if(activity.isFinishing()||activity.isDestroyed()||isShowing())return;
        final Dialog opened=new Dialog(activity);
        opened.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final boolean[] consumed={false};
        FrameLayout surround=new FrameLayout(activity);
        surround.setClipChildren(false);surround.setClipToPadding(false);
        pad(surround,8,8);
        LinearLayout panel=new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setClipChildren(true);panel.setClipToPadding(true);
        DashboardSurface.card(panel,26,false);pad(panel,16,15);
        int[] safe=CityDialogWindow.safe(activity,480,680,10,16);
        final int scrollCap=Math.max(1,safe[1]-dp(activity,46));
        ScrollView scroll=new ScrollView(activity){
            @Override protected void onMeasure(int widthSpec,int heightSpec){
                int mode=View.MeasureSpec.getMode(heightSpec);
                int size=mode==View.MeasureSpec.UNSPECIFIED?scrollCap:Math.min(scrollCap,View.MeasureSpec.getSize(heightSpec));
                super.onMeasure(widthSpec,View.MeasureSpec.makeMeasureSpec(size,View.MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);scroll.setClipToPadding(true);scroll.setClipChildren(true);
        LinearLayout content=new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        // The outer viewport still clips scrolling; give individual card shadows breathing room.
        content.setClipChildren(false);content.setClipToPadding(false);pad(content,6,6);
        LinearLayout header=new LinearLayout(activity);header.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout badge=new FrameLayout(activity);DashboardSurface.badge(badge,17,false);
        badge.addView(new HomeStyle.Icon(activity,icon,ACCENT),new FrameLayout.LayoutParams(dp(activity,28),dp(activity,28),Gravity.CENTER));
        header.addView(badge,new LinearLayout.LayoutParams(dp(activity,48),dp(activity,48)));
        TextView heading=label(activity,title,20,INK,true);heading.setAccessibilityHeading(true);
        LinearLayout.LayoutParams headingParams=new LinearLayout.LayoutParams(0,-2,1);headingParams.leftMargin=dp(activity,12);
        header.addView(heading,headingParams);add(content,header,0);
        if(caption!=null&&!caption.isEmpty())add(content,label(activity,caption,13,MUTED,false),8);
        for(Action action:actions){
            LinearLayout row=new LinearLayout(activity);row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(activity,60));pad(row,10,10);DashboardSurface.card(row,18,action.perform!=null);
            FrameLayout mark=new FrameLayout(activity);DashboardSurface.badge(mark,14,false);
            mark.addView(new HomeStyle.Icon(activity,action.icon,ACCENT),new FrameLayout.LayoutParams(dp(activity,24),dp(activity,24),Gravity.CENTER));
            row.addView(mark,new LinearLayout.LayoutParams(dp(activity,40),dp(activity,40)));
            LinearLayout copy=new LinearLayout(activity);copy.setOrientation(LinearLayout.VERTICAL);pad(copy,10,0);
            add(copy,label(activity,action.title,15,INK,true),0);
            if(action.detail!=null&&!action.detail.isEmpty())add(copy,label(activity,action.detail,12,MUTED,false),3);
            row.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
            if(action.perform!=null){
                row.addView(new HomeStyle.Icon(activity,"chevron",MUTED),new LinearLayout.LayoutParams(dp(activity,18),dp(activity,18)));
                row.setContentDescription(action.title+(action.detail==null||action.detail.isEmpty()?"":". "+action.detail));row.setFocusable(true);
                row.setOnClickListener(v->{
                if(consumed[0]||dialog!=opened||!opened.isShowing())return;
                consumed[0]=true;opened.dismiss();
                if(!activity.isFinishing()&&!activity.isDestroyed())action.perform.run();
                });
            }
            add(content,row,12);
        }
        TextView close=label(activity,"Закрыть",15,ACCENT,true);close.setGravity(Gravity.CENTER);close.setMinHeight(dp(activity,48));
        DashboardSurface.card(close,16,true);close.setFocusable(true);
        close.setOnClickListener(v->opened.dismiss());add(content,close,14);
        scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        FrameLayout viewport=new FrameLayout(activity){
            @Override protected void dispatchDraw(android.graphics.Canvas canvas){
                int mark=canvas.save();canvas.clipRect(0,0,getWidth(),getHeight());
                super.dispatchDraw(canvas);canvas.restoreToCount(mark);
            }
        };
        viewport.setClipChildren(true);viewport.setClipToPadding(true);
        viewport.addView(scroll,new FrameLayout.LayoutParams(-1,-2));
        panel.addView(viewport,new LinearLayout.LayoutParams(-1,-2));surround.addView(panel,new FrameLayout.LayoutParams(-1,-2));
        opened.setContentView(surround);opened.setCancelable(true);opened.setCanceledOnTouchOutside(true);
        opened.setOnDismissListener(d->{consumed[0]=true;if(dialog==opened)dialog=null;});
        dialog=opened;
        try {
            opened.show();
            Window window=opened.getWindow();
            if(window!=null){
                window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                window.setDimAmount(ThemeStore.dialogDim(activity));window.setGravity(Gravity.CENTER);
                window.setLayout(safe[0],WindowManager.LayoutParams.WRAP_CONTENT);
                ThemeStore.dialogBars(window,activity);
                surround.post(()->{if(dialog==opened&&opened.isShowing())ThemeStore.dialogBars(window,activity);});
            }
        }catch(WindowManager.BadTokenException ex){dialog=null;}
    }
}
