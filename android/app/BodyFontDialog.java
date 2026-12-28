package org.microcore.genesis.lab;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import static org.microcore.genesis.lab.HomeStyle.*;

/** Preview is not an edit: only the explicit Apply action is allowed to persist. */
final class BodyFontDialog {
    interface Apply{void accept(BodyFont value);}
    private final Activity host;
    private Dialog dialog;
    BodyFontDialog(Activity host){this.host=host;}
    void dismiss(){if(dialog!=null)dialog.dismiss();}
    void show(Apply apply){
        if(host.isFinishing()||host.isDestroyed()||(dialog!=null&&dialog.isShowing()))return;
        Dialog opened=new Dialog(host);opened.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final BodyFont[] chosen={BodyFontStore.current(host)};
        final boolean[] consumed={false};
        LinearLayout panel=new LinearLayout(host);panel.setOrientation(LinearLayout.VERTICAL);pad(panel,12,10);
        DashboardSurface.card(panel,24,false);
        TextView title=label(host,"Шрифт оформления",19,INK,true);title.setAccessibilityHeading(true);add(panel,title,0);
        int[] safe=CityDialogWindow.safe(host,460,680,12,16);
        ScrollView scroll=new ScrollView(host);scroll.setFillViewport(false);
        LinearLayout body=new LinearLayout(host);body.setOrientation(LinearLayout.VERTICAL);pad(body,2,4);
        TextView sample=label(host,"Предпросмотр\nМой автомобиль\n12\u00a0500\u00a0₸\nҚызмет көрсету",16,INK,false);
        sample.setTypeface(BodyFontStore.face(host,chosen[0],false));pad(sample,10,9);DashboardSurface.card(sample,12,false);
        // Short screens and enlarged fonts keep preview in the scrolling region.
        boolean pinned=safe[1]>=dp(host,440)&&host.getResources().getConfiguration().fontScale<=1.6f;
        if(pinned)add(panel,sample,5);else add(body,sample,3);
        RadioGroup radios=new RadioGroup(host);radios.setOrientation(RadioGroup.VERTICAL);
        java.util.HashMap<Integer,BodyFont> ids=new java.util.HashMap<>();
        int initial=-1;
        for(BodyFont f:BodyFont.values()){
            RadioButton radio=new RadioButton(host);int id=View.generateViewId();radio.setId(id);ids.put(id,f);
            radio.setText(f.label);radio.setTextSize(15);radio.setTextColor(ThemeStore.foreground(host,INK));
            radio.setTypeface(BodyFontStore.face(host,f,false));radio.setMinimumHeight(dp(host,48));radio.setSingleLine(false);
            radio.setButtonTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},
                new int[]{ThemeStore.foreground(host,ACCENT),ThemeStore.foreground(host,MUTED)}));
            radios.addView(radio,new RadioGroup.LayoutParams(-1,-2));if(f==chosen[0])initial=id;
        }
        radios.check(initial);
        radios.setOnCheckedChangeListener((group,id)->{BodyFont next=ids.get(id);if(!consumed[0]&&dialog==opened&&next!=null){chosen[0]=next;sample.setTypeface(BodyFontStore.face(host,next,false));}});
        add(body,radios,2);scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout footer=new LinearLayout(host);footer.setGravity(Gravity.CENTER_VERTICAL);
        TextView cancel=label(host,"Отмена",14,INK,true);cancel.setGravity(Gravity.CENTER);cancel.setMinimumHeight(dp(host,48));cancel.setFocusable(true);DashboardSurface.card(cancel,12,true);
        TextView commit=label(host,"Применить",14,ACCENT,true);commit.setGravity(Gravity.CENTER);commit.setMinimumHeight(dp(host,48));commit.setFocusable(true);DashboardSurface.card(commit,12,true);
        footer.addView(cancel,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(host,6);footer.addView(commit,lp);add(panel,footer,6);
        cancel.setOnClickListener(v->opened.dismiss());
        commit.setOnClickListener(v->{if(consumed[0]||dialog!=opened||!opened.isShowing())return;consumed[0]=true;opened.dismiss();if(!host.isFinishing()&&!host.isDestroyed())apply.accept(chosen[0]);});
        opened.setContentView(panel);opened.setCancelable(true);opened.setCanceledOnTouchOutside(true);
        opened.setOnDismissListener(d->{consumed[0]=true;if(dialog==opened)dialog=null;});dialog=opened;
        try{opened.show();Window w=opened.getWindow();if(w!=null){
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.setLayout(safe[0],safe[1]);w.setGravity(Gravity.CENTER);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);w.setDimAmount(ThemeStore.dialogDim(host));ThemeStore.dialogBars(w,host);
            panel.post(()->{if(dialog==opened&&opened.isShowing())ThemeStore.dialogBars(w,host);});
        }}catch(WindowManager.BadTokenException e){dialog=null;}
    }
}
