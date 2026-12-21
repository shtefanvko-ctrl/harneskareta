package org.microcore.genesis.lab;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

final class HomeStyle {
    static final int BACK = 0xfff4f6fa;
    static final int PAPER = 0xffffffff;
    static final int INK = 0xff17233c;
    static final int MUTED = 0xff506079;
    static final int BORDER = 0xffdbe2ee;
    static final int ACCENT = 0xff2448b6;
    static final int TINT = 0xffe9efff;
    static final int GOOD = 0xff10634c;
    static final int WARNING = 0xff8b410b;

    static int dp(Context c, int value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable shape(Context c, int fill, int radius, int border) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(c, radius));
        if (border != 0) d.setStroke(dp(c, 1), border);
        return d;
    }

    static void surface(View view, int fill, int radius, int border, boolean pressable) {
        Context c = view.getContext();
        GradientDrawable base = shape(c, fill, radius, border);
        view.setBackground(pressable ? new RippleDrawable(
            ColorStateList.valueOf(0x222448b6), base, shape(c, PAPER, radius, 0)) : base);
    }

    static TextView label(Context c, String text, int size, int color, boolean strong) {
        TextView v = new TextView(c);
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setFontFeatureSettings("kern");
        if (strong) v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return v;
    }

    static void pad(View v, int h, int y) {
        Context c = v.getContext();
        v.setPadding(dp(c,h), dp(c,y), dp(c,h), dp(c,y));
    }

    static void add(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin = dp(parent.getContext(), top);
        parent.addView(child, lp);
    }

    static final class Icon extends View {
        final String kind;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Icon(Context c, String kind, int color) {
            super(c);
            this.kind = kind;
            p.setColor(color);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.7f);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        private void line(Canvas c,float... xy) {
            Path path=new Path();
            path.moveTo(xy[0],xy[1]);
            for(int i=2;i<xy.length;i+=2) path.lineTo(xy[i],xy[i+1]);
            c.drawPath(path,p);
        }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float scale = Math.min(getWidth(), getHeight())/32f;
            c.save();
            c.translate((getWidth()-32*scale)/2f,(getHeight()-32*scale)/2f);
            c.scale(scale,scale);
            c.translate(4,4);
            switch(kind) {
                case "qr":
                    line(c,3,8,3,3,8,3); line(c,16,3,21,3,21,8);
                    line(c,3,16,3,21,8,21); line(c,16,21,21,21,21,16);
                    c.drawRect(8,8,11,11,p); c.drawRect(14,8,17,11,p);
                    c.drawRect(8,14,11,17,p); line(c,14,17,14,14,17,14);
                    break;
                case "car":
                    line(c,4,17,4,11,7,6,17,6,20,11,20,17,4,17); line(c,5,11,19,11);
                    line(c,6,17,6,19); line(c,18,17,18,19); line(c,7,14,8,14); line(c,16,14,17,14);
                    break;
                case "tools":
                    line(c,4,19,13,10,13,6,16,3,18,3,16,7,18,9,21,7,21,10,18,13,14,13,6,21,4,19);
                    break;
                case "chip":
                    c.drawRoundRect(6,6,18,18,2,2,p); c.drawRect(9,9,15,15,p);
                    for(int n=8;n<=16;n+=4){ line(c,n,3,n,6); line(c,n,18,n,21); line(c,3,n,6,n); line(c,18,n,21,n); }
                    break;
                case "activity":
                    line(c,2,12,6,12,9,6,13,18,16,12,22,12); break;
                case "open":
                    line(c,7,17,17,7); line(c,10,7,17,7,17,14); break;
                default:
                    c.drawCircle(12,12,8,p); c.drawOval(8,4,16,20,p); line(c,4,12,20,12);
            }
            c.restore();
        }
    }
}
