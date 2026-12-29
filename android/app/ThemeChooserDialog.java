package org.microcore.genesis.lab;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.TextView;
import static org.microcore.genesis.lab.HomeStyle.*;

/** Visual choice only: changing the preview never writes the theme preference. */
final class ThemeChooserDialog {
    interface Apply { boolean accept(ThemePalette.Theme theme); }
    private final Activity host;
    private Dialog dialog;
    ThemeChooserDialog(Activity host){this.host=host;}
    void dismiss(){if(dialog!=null)dialog.dismiss();}
    private View swatch(int fill,int edge,boolean exact){
        View v=new View(host);
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{exact?fill:blend(fill,Color.WHITE,.13f),fill});
        d.setCornerRadius(dp(host,6));d.setStroke(dp(host,1),edge);v.setBackground(d);return v;
    }
    private static int blend(int a,int b,float t){
        return Color.rgb(Math.round(Color.red(a)*(1-t)+Color.red(b)*t),
            Math.round(Color.green(a)*(1-t)+Color.green(b)*t),Math.round(Color.blue(a)*(1-t)+Color.blue(b)*t));
    }
    void show(String[] names,java.util.function.Consumer<ThemePalette.Theme> preview,Apply apply,Runnable cancelPreview){
        if(host.isFinishing()||host.isDestroyed()||(dialog!=null&&dialog.isShowing()))return;
        ThemePalette.Theme[] themes=ThemePalette.Theme.values();
        if(names.length!=themes.length)throw new IllegalArgumentException("theme labels");
        final ThemeChoiceDraft draft=new ThemeChoiceDraft(ThemeStore.current(host));
        Dialog opened=new Dialog(host);opened.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout surround=new FrameLayout(host);surround.setClipChildren(false);surround.setClipToPadding(false);pad(surround,8,8);
        LinearLayout panel=new LinearLayout(host);panel.setOrientation(LinearLayout.VERTICAL);pad(panel,10,10);
        DashboardSurface.card(panel,26,false);
        int[] safe=CityDialogWindow.safe(host,460,680,10,16);
        final int cap=Math.max(1,safe[1]-dp(host,34));
        ScrollView scroll=new ScrollView(host){
            @Override protected void onMeasure(int ws,int hs){
                int size=View.MeasureSpec.getMode(hs)==View.MeasureSpec.UNSPECIFIED?cap:Math.min(cap,View.MeasureSpec.getSize(hs));
                super.onMeasure(ws,View.MeasureSpec.makeMeasureSpec(size,View.MeasureSpec.AT_MOST));
            }
        };
        scroll.setClipChildren(true);scroll.setClipToPadding(true);
        LinearLayout content=new LinearLayout(host);content.setOrientation(LinearLayout.VERTICAL);
        content.setClipChildren(false);content.setClipToPadding(false);pad(content,5,5);
        LinearLayout header=new LinearLayout(host);header.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout badge=new FrameLayout(host);DashboardSurface.badge(badge,15,false);
        HomeStyle.Icon gridIcon=new HomeStyle.Icon(host,"grid",ACCENT);
        badge.addView(gridIcon,new FrameLayout.LayoutParams(dp(host,25),dp(host,25),Gravity.CENTER));
        header.addView(badge,new LinearLayout.LayoutParams(dp(host,40),dp(host,40)));
        TextView title=label(host,"Темы оформления",19,INK,true);title.setAccessibilityHeading(true);
        LinearLayout.LayoutParams titleSize=new LinearLayout.LayoutParams(0,-2,1);titleSize.leftMargin=dp(host,9);header.addView(title,titleSize);
        add(content,header,0);
        RadioButton[] choices=new RadioButton[themes.length];
        LinearLayout[] rows=new LinearLayout[themes.length];
        // Paint explicit staged tokens on the existing modal views only; never persist on selection.
        final Runnable[] repaint=new Runnable[1];
        for(int i=0;i<themes.length;i++){
            final int index=i;ThemePalette sample=ThemePalette.select(themes[i]);
            LinearLayout row=new LinearLayout(host);rows[i]=row;row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(host,49));pad(row,3,2);DashboardSurface.card(row,15,true);
            RadioButton radio=new RadioButton(host);choices[i]=radio;
            radio.setText(names[i]);radio.setTextSize(14);radio.setTextColor(ThemeStore.foreground(host,INK));
            radio.setButtonTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},
                new int[]{ThemeStore.foreground(host,ACCENT),ThemeStore.foreground(host,MUTED)}));
            radio.setChecked(themes[i]==draft.selected());radio.setMinimumHeight(dp(host,44));
            radio.setSingleLine(false);radio.setFocusable(true);
            row.addView(radio,new LinearLayout.LayoutParams(0,-2,1));
            LinearLayout colors=new LinearLayout(host);colors.setGravity(Gravity.CENTER_VERTICAL);
            colors.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            int[] swatches={sample.background,sample.paper,ThemeChoiceDraft.swatch(sample)};
            for(int chipIndex=0;chipIndex<swatches.length;chipIndex++){
                int color=swatches[chipIndex];
                LinearLayout.LayoutParams chip=new LinearLayout.LayoutParams(dp(host,14),dp(host,22));chip.leftMargin=dp(host,2);
                colors.addView(swatch(color,sample.border,chipIndex==2&&sample.dark),chip);
            }
            row.addView(colors,new LinearLayout.LayoutParams(-2,-2));
            Runnable choose=()->{if(dialog!=opened||!opened.isShowing())return;
                if(draft.choose(themes[index]))preview.accept(themes[index]);repaint[0].run();
                Window w=opened.getWindow();if(w!=null){w.setDimAmount(ThemeStore.dialogDim(host));ThemeStore.dialogBars(w,host);}};
            radio.setOnClickListener(v->choose.run());row.setOnClickListener(v->choose.run());
            add(content,row,5);
        }
        LinearLayout buttons=new LinearLayout(host);buttons.setGravity(Gravity.CENTER_VERTICAL);
        TextView cancel=label(host,"Отмена",14,INK,true);cancel.setGravity(Gravity.CENTER);cancel.setMinimumHeight(dp(host,48));
        DashboardSurface.card(cancel,15,true);cancel.setFocusable(true);
        cancel.setOnClickListener(v->opened.dismiss());buttons.addView(cancel,new LinearLayout.LayoutParams(0,-2,1));
        TextView commit=label(host,"Применить",14,ACCENT,true);commit.setGravity(Gravity.CENTER);commit.setMinimumHeight(dp(host,48));
        DashboardSurface.card(commit,15,true);commit.setFocusable(true);
        commit.setOnClickListener(v->{
            if(dialog!=opened||!opened.isShowing()||host.isFinishing()||host.isDestroyed())return;
            ThemePalette.Theme next=draft.beginApply();if(next==null)return;
            boolean saved=apply.accept(next);
            if(draft.complete(saved))opened.dismiss();
            else repaint[0].run();
        });
        LinearLayout.LayoutParams commitSize=new LinearLayout.LayoutParams(0,-2,1);commitSize.leftMargin=dp(host,6);buttons.addView(commit,commitSize);
        add(content,buttons,9);
        repaint[0]=()->{
            ThemePalette.Theme chosen=draft.selected();ThemePalette palette=ThemePalette.select(chosen);
            DashboardSurface.card(panel,26,false,palette);
            DashboardSurface.badge(badge,15,false,palette);
            gridIcon.setMenuColor(ThemeRoles.foreground(chosen,HomePalette.icon(ACCENT)));
            LivePalette.fixedText(title,palette.ink);
            for(int j=0;j<choices.length;j++){
                RadioButton radio=choices[j];
                DashboardSurface.card(rows[j],15,true,palette);
                LivePalette.fixedText(radio,palette.ink);
                radio.setButtonTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},
                    new int[]{palette.accentText,palette.muted}));
                radio.setChecked(themes[j]==chosen);
            }
            DashboardSurface.card(cancel,15,true,palette);LivePalette.fixedText(cancel,palette.ink);
            DashboardSurface.card(commit,15,true,palette);LivePalette.fixedText(commit,palette.accentText);
        };
        repaint[0].run();
        scroll.addView(content,new ScrollView.LayoutParams(-1,-2));panel.addView(scroll,new LinearLayout.LayoutParams(-1,-2));
        surround.addView(panel,new FrameLayout.LayoutParams(-1,-2));opened.setContentView(surround);
        opened.setCancelable(true);opened.setCanceledOnTouchOutside(true);
        opened.setOnDismissListener(d->{draft.dismiss();if(dialog==opened){dialog=null;cancelPreview.run();}});
        dialog=opened;
        try{
            opened.show();Window window=opened.getWindow();
            if(window!=null){
                window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                window.setDimAmount(ThemeStore.dialogDim(host));window.setGravity(Gravity.CENTER);
                window.setLayout(safe[0],WindowManager.LayoutParams.WRAP_CONTENT);
                ThemeStore.dialogBars(window,host);
                surround.post(()->{if(dialog==opened&&opened.isShowing())ThemeStore.dialogBars(window,host);});
            }
        }catch(WindowManager.BadTokenException e){draft.dismiss();if(dialog==opened){dialog=null;cancelPreview.run();}}
    }
}
