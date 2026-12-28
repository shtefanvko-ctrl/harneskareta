package org.microcore.genesis.lab;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import static org.microcore.genesis.lab.HomeStyle.*;

/** Separate, skippable cosmetic welcome. No network, permission or consent side effect. */
final class LaunchIntroDialog {
    private static final int DARK=0xff191c20,WHITE=0xfff2f3f4,ORANGE=0xfffc6606;
    private final Activity host;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ArrayList<View> letters=new ArrayList<>();
    private Dialog dialog;
    LaunchIntroDialog(Activity a){host=a;}
    private TextView text(String value,float size,int color,Typeface face){
        TextView v=new TextView(host);v.setText(value);v.setTextSize(size);v.setTextColor(color);
        v.setGravity(Gravity.CENTER);v.setTypeface(face);return v;
    }
    private LinearLayout glyphs(String value,float sp,int color,Typeface face,int maxPx){
        LinearLayout row=new LinearLayout(host);row.setGravity(Gravity.CENTER);row.setClipChildren(false);row.setClipToPadding(false);
        row.setContentDescription(value);row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setTypeface(face);
        float px=TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,sp,host.getResources().getDisplayMetrics());
        p.setTextSize(px);float needed=0;
        for(int i=0;i<value.length();i++)needed+=Math.ceil(p.measureText(value.substring(i,i+1)))+dp(host,1)+1;
        // Stable final positions, room for 1.15x transient expansion, no shifting center.
        px*=Math.min(1f,maxPx/(Math.max(1f,needed)*1.15f));
        // Rounding each glyph up can exceed the estimate at extreme font scale.
        // Re-evaluate exact allocated widths, with a bounded correction before layout.
        for(int pass=0;pass<8;pass++){
            p.setTextSize(px);float used=0;
            for(int i=0;i<value.length();i++)used+=Math.max(1,(int)Math.ceil(p.measureText(value.substring(i,i+1)))+dp(host,1));
            if(used*1.15f<=maxPx)break;
            px*=Math.min(.98f,maxPx/(used*1.15f)*.98f);
        }
        p.setTextSize(px);
        for(int i=0;i<value.length();i++){
            String ch=value.substring(i,i+1);
            TextView v=text(ch,sp,color,face);v.setTextSize(TypedValue.COMPLEX_UNIT_PX,px);
            v.setSingleLine(true);v.setIncludeFontPadding(false);v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            int width=Math.max(1,(int)Math.ceil(p.measureText(ch))+dp(host,1));
            row.addView(v,new LinearLayout.LayoutParams(width,-2));letters.add(v);
        }
        return row;
    }
    void dismiss(){if(dialog!=null)dialog.dismiss();else stop();}
    private void stop(){handler.removeCallbacksAndMessages(null);for(View v:letters)v.animate().cancel();letters.clear();}
    void show(Runnable start){
        if(host.isFinishing()||host.isDestroyed()||dialog!=null)return;
        Dialog opened=new Dialog(host);opened.requestWindowFeature(Window.FEATURE_NO_TITLE);opened.setCancelable(false);
        LinearLayout root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(DARK);pad(root,14,12);
        ScrollView scroll=new ScrollView(host);scroll.setFillViewport(true);scroll.setClipChildren(false);
        LinearLayout content=new LinearLayout(host);content.setOrientation(LinearLayout.VERTICAL);content.setGravity(Gravity.CENTER);
        content.setClipChildren(false);content.setClipToPadding(false);
        int iconRes=host.getResources().getIdentifier("kareta_logo_icon","drawable",host.getPackageName());
        ImageView icon=new ImageView(host);boolean approved=iconRes!=0;
        if(!approved)iconRes=host.getResources().getIdentifier("kareta_placeholder","drawable",host.getPackageName());
        if(iconRes!=0)icon.setImageResource(iconRes);
        icon.setContentDescription(approved?"Оригинальная иконка Кареты":"Тестовая иконка Кареты");icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        content.addView(icon,new LinearLayout.LayoutParams(dp(host,96),dp(host,96)));
        int maxPx=Math.max(dp(host,1),CityDialogWindow.safe(host,1000,1000,14,12)[0]-dp(host,10));
        add(content,glyphs("KARETA.KZ",35,ORANGE,BrandTypography.wordmark(host),maxPx),15);
        add(content,glyphs("СЕРВИС УСЛУГ",21,WHITE,BrandTypography.heading(host),maxPx),10);
        TextView slogan=text("Полный контроль вашего авто и дома",17,WHITE,Typeface.DEFAULT);
        add(content,slogan,16);
        scroll.addView(content,new ScrollView.LayoutParams(-1,-1));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        TextView button=text("Начать",17,DARK,Typeface.DEFAULT_BOLD);button.setMinHeight(dp(host,48));button.setFocusable(true);
        GradientDrawable bg=new GradientDrawable();bg.setColor(ORANGE);bg.setCornerRadius(dp(host,10));button.setBackground(bg);
        add(root,button,8);
        boolean[] used={false};button.setOnClickListener(v->{if(used[0]||dialog!=opened||host.isDestroyed()||host.isFinishing())return;used[0]=true;opened.dismiss();start.run();});
        opened.setContentView(root);opened.setOnDismissListener(d->{if(dialog==opened){dialog=null;stop();}});dialog=opened;
        try{
            opened.show();Window w=opened.getWindow();if(w!=null){
                w.setBackgroundDrawable(new ColorDrawable(DARK));w.setLayout(-1,-1);w.setStatusBarColor(DARK);w.setNavigationBarColor(DARK);w.getDecorView().setSystemUiVisibility(0);
                if(Build.VERSION.SDK_INT>=30){w.setDecorFitsSystemWindows(true);if(w.getInsetsController()!=null)w.getInsetsController().setSystemBarsAppearance(0,android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);}
            }
        }catch(android.view.WindowManager.BadTokenException e){dialog=null;stop();return;}
        if(ValueAnimator.areAnimatorsEnabled())for(int i=0;i<letters.size();i++){
            View v=letters.get(i);v.setAlpha(0f);v.setScaleX(1.15f);v.setScaleY(1.15f);
            handler.postDelayed(()->{if(dialog==opened&&opened.isShowing())v.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(150).start();},100L+43L*i);
        }
    }
}
