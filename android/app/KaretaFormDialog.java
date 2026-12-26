package org.microcore.genesis.lab;
import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.*;
import android.widget.*;
import static org.microcore.genesis.lab.HomeStyle.*;

/** App-owned tactile input form; validation stays with its domain callback. */
final class KaretaFormDialog extends Dialog {
    private final Activity host;
    private final Button save;
    private boolean saving;
    KaretaFormDialog(Activity host,String icon,String title,LinearLayout fields){
        super(host);this.host=host;requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout surround=new FrameLayout(host);surround.setClipChildren(false);pad(surround,8,8);
        LinearLayout panel=new LinearLayout(host);panel.setOrientation(LinearLayout.VERTICAL);panel.setClipChildren(true);panel.setClipToPadding(true);
        DashboardSurface.card(panel,24,false);pad(panel,14,14);
        int[] safe=CityDialogWindow.safe(host,480,680,10,16);
        final int maxHeight=Math.max(1,safe[1]-dp(host,46));
        ScrollView scroll=new ScrollView(host){
            @Override protected void onMeasure(int w,int h){
                int cap=View.MeasureSpec.getMode(h)==View.MeasureSpec.UNSPECIFIED?maxHeight:Math.min(maxHeight,View.MeasureSpec.getSize(h));
                super.onMeasure(w,View.MeasureSpec.makeMeasureSpec(Math.max(0,cap),View.MeasureSpec.AT_MOST));
            }
        };
        scroll.setClipChildren(true);scroll.setClipToPadding(true);
        LinearLayout body=new LinearLayout(host);body.setOrientation(LinearLayout.VERTICAL);body.setClipChildren(true);body.setClipToPadding(true);pad(body,3,3);
        LinearLayout heading=new LinearLayout(host);heading.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout mark=new FrameLayout(host);DashboardSurface.badge(mark,15,false);
        mark.addView(new HomeStyle.Icon(host,icon,ACCENT),new FrameLayout.LayoutParams(dp(host,28),dp(host,28),Gravity.CENTER));
        heading.addView(mark,new LinearLayout.LayoutParams(dp(host,46),dp(host,46)));
        TextView text=label(host,title,19,INK,true);text.setAccessibilityHeading(true);pad(text,9,0);
        heading.addView(text,new LinearLayout.LayoutParams(0,-2,1));add(body,heading,0);
        pad(fields,2,4);for(int i=0;i<fields.getChildCount();i++){
            View child=fields.getChildAt(i);
            if(child instanceof EditText){
                EditText edit=(EditText)child;edit.setTextSize(16);edit.setTextColor(ThemeStore.foreground(host,INK));edit.setHintTextColor(ThemeStore.foreground(host,MUTED));edit.setMinHeight(dp(host,52));
                DashboardSurface.card(edit,15,false);pad(edit,12,10);
            }
            if(child.getLayoutParams() instanceof LinearLayout.LayoutParams&&i>0)((LinearLayout.LayoutParams)child.getLayoutParams()).topMargin=dp(host,8);
        }
        add(body,fields,8);
        save=button("Сохранить",true);add(body,save,12);
        Button cancel=button("Отмена",false);cancel.setOnClickListener(v->dismiss());add(body,cancel,6);
        scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        FrameLayout viewport=new FrameLayout(host){
            @Override protected void dispatchDraw(android.graphics.Canvas c){int m=c.save();c.clipRect(0,0,getWidth(),getHeight());super.dispatchDraw(c);c.restoreToCount(m);}
        };viewport.setClipChildren(true);viewport.setClipToPadding(true);viewport.addView(scroll,new FrameLayout.LayoutParams(-1,-2));
        panel.addView(viewport,new LinearLayout.LayoutParams(-1,-2));surround.addView(panel,new FrameLayout.LayoutParams(-1,-2));
        setContentView(surround);setCancelable(true);setCanceledOnTouchOutside(false);
        panel.setFocusableInTouchMode(true);panel.requestFocus();
        Window w=getWindow();if(w!=null){w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.setGravity(Gravity.CENTER);w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);w.setDimAmount(ThemeStore.dialogDim(host));w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);}
    }
    private Button button(String text,boolean primary){
        Button b=new Button(host);b.setAllCaps(false);b.setText(text);b.setTextSize(15);b.setMinHeight(dp(host,48));b.setGravity(Gravity.CENTER);b.setTextColor(ThemeStore.foreground(host,primary?ACCENT:INK));
        if(primary)DashboardSurface.badge(b,16,true);else DashboardSurface.card(b,16,true);
        pad(b,12,9);return b;
    }
    void onSave(Runnable run){save.setOnClickListener(v->{if(saving||!isShowing()||host.isFinishing()||host.isDestroyed())return;saving=true;try{run.run();}finally{saving=false;}});}
    @Override protected void onStart(){super.onStart();Window w=getWindow();if(w!=null){int[] safe=CityDialogWindow.safe(host,480,680,10,16);w.setLayout(safe[0],WindowManager.LayoutParams.WRAP_CONTENT);ThemeStore.dialogBars(w,host);w.getDecorView().post(()->{if(isShowing())ThemeStore.dialogBars(w,host);});}}
}
