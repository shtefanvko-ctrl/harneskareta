package org.microcore.genesis.lab;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

final class HomeStyle {
    static final int BACK = HomePalette.BACK;
    static final int PAPER = HomePalette.PAPER;
    static final int INK = HomePalette.INK;
    static final int MUTED = HomePalette.MUTED;
    static final int BORDER = HomePalette.BORDER;
    static final int ACCENT = HomePalette.ACCENT;
    static final int BRAND = HomePalette.BRAND;
    static final int GRAPHITE = HomePalette.GRAPHITE;
    static final int SOFT = HomePalette.SOFT;
    static final int TINT = HomePalette.TINT;
    static final int GOOD = HomePalette.GOOD;
    static final int WARNING = HomePalette.WARNING;

    static int dp(Context c, int value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable shape(Context c, int fill, int radius, int border) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(ThemeStore.background(c,fill));
        d.setCornerRadius(dp(c, radius));
        if (border != 0) d.setStroke(dp(c, 1), ThemeStore.background(c,border));
        return d;
    }

    static void surface(View view, int fill, int radius, int border, boolean pressable) {
        LivePalette.bind(view,"background",w->{
            Context c=w.getContext();GradientDrawable base=shape(c,fill,radius,border);
            w.setBackground(pressable?new RippleDrawable(
                ColorStateList.valueOf(ThemeStore.current(c)==ThemePalette.Theme.BRAND?0x18fc6606:(ThemeStore.palette(c).accentText&0x00ffffff)|0x18000000),base,shape(c,PAPER,radius,0)):base);
        });
    }

    static TextView label(Context c, String text, int size, int color, boolean strong) {
        TextView v = new TextView(c);
        v.setText(text);
        v.setTextSize(size);
        LivePalette.text(v,color);
        v.setFontFeatureSettings("kern");
        v.setTypeface(BodyFontStore.currentFace(c,strong));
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

    static final class SectionBackAction {
        final Runnable run;
        SectionBackAction(Runnable run){this.run=run;}
    }
    static void sharedSectionBack(Context c,View control,Runnable goBack){
        // Other activities own their own header and never lose this action.
        if(c instanceof MainActivity)control.setTag(new SectionBackAction(goBack));
    }
    static LinearLayout sectionHeader(Context c, String title, String subtitle, Runnable goBack) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        surface(row, PAPER, 20, 0, false);
        pad(row, 8, 4);
        TextView back = label(c, "‹", 30, ACCENT, true);
        back.setGravity(android.view.Gravity.CENTER);
        back.setContentDescription("Назад");
        back.setFocusable(true);
        surface(back, SOFT, 24, 0, true);
        back.setOnClickListener(v -> goBack.run());
        sharedSectionBack(c,back,goBack);
        row.addView(back, new LinearLayout.LayoutParams(dp(c, 48), dp(c, 48)));
        LinearLayout titles = new LinearLayout(c);
        titles.setOrientation(LinearLayout.VERTICAL);
        pad(titles, 12, 4);
        TextView name = label(c, title, 20, INK, true);
        name.setAccessibilityHeading(true);
        titles.addView(name);
        titles.addView(label(c, subtitle, 13, MUTED, false));
        row.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        return row;
    }

    static String catalogKind(String section) {
        return CatalogSnapshot.SERVICES.equals(section) ? "Услуга"
            : CatalogSnapshot.MASTERS.equals(section) ? "Мастер" : "Организация";
    }

    static String catalogIcon(String section) {
        return CatalogSnapshot.SERVICES.equals(section) ? "tools"
            : CatalogSnapshot.MASTERS.equals(section) ? "people" : "building";
    }

    static class Icon extends View {
        final String kind;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final android.graphics.drawable.Drawable material;
        Icon(Context c, String kind, int color) {
            super(c);
            this.kind = kind;
            int id=c.getResources().getIdentifier("ms_"+kind,"drawable",c.getPackageName());
            material=id==0?null:c.getDrawable(id).mutate();
            LivePalette.bind(this,"icon",w->((Icon)w).paintColor(ThemeStore.foreground(w.getContext(),HomePalette.icon(color))));
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.7f);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        private void paintColor(int color){p.setColor(color);if(material!=null)material.setTint(color);invalidate();}
        void setMenuColor(int color){LivePalette.clear(this,"icon");paintColor(color);}
        void setMenuRole(boolean selected){LivePalette.bind(this,"icon",w->{ThemePalette p=ThemeStore.palette(w.getContext());((Icon)w).paintColor(selected?p.accentText:p.icon);});}
        private void line(Canvas c,float... xy) {
            Path path=new Path();
            path.moveTo(xy[0],xy[1]);
            for(int i=2;i<xy.length;i+=2) path.lineTo(xy[i],xy[i+1]);
            c.drawPath(path,p);
        }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            if(material!=null){
                int size=Math.min(getWidth(),getHeight());int inset=Math.round(size*.03f);
                int x=(getWidth()-size)/2,y=(getHeight()-size)/2;
                material.setBounds(x+inset,y+inset,x+size-inset,y+size-inset);
                material.draw(c);return;
            }
            float scale = Math.min(getWidth(), getHeight())/32f;
            c.save();
            c.translate((getWidth()-32*scale)/2f,(getHeight()-32*scale)/2f);
            c.scale(scale,scale);
            c.translate(4,4);
            switch(kind) {
                case "person":
                    c.drawCircle(12,7,4,p); c.drawArc(4,12,20,23,180,180,false,p);
                    line(c,4,18,4,22,20,22,20,18); break;
                case "bell":
                    line(c,4,18,7,15,7,9,9,5,12,4,15,5,17,9,17,15,20,18,4,18);
                    line(c,10,21,14,21); break;
                case "grid":
                    c.drawRoundRect(3,3,10,10,1,1,p); c.drawRoundRect(14,3,21,10,1,1,p);
                    c.drawRoundRect(3,14,10,21,1,1,p); c.drawRoundRect(14,14,21,21,1,1,p); break;
                case "shop":
                    c.drawRoundRect(3,8,21,21,2,2,p); c.drawRoundRect(8,3,16,8,1,1,p);
                    line(c,3,13,21,13); line(c,10,13,10,16,14,16,14,13); break;
                case "menu":
                    line(c,5,6,19,6); line(c,5,12,19,12); line(c,5,18,19,18);
                    break;
                case "spark":
                    line(c,12,2,14,10,22,12,14,14,12,22,10,14,2,12,10,10,12,2); break;
                case "chevron":
                    line(c,9,5,16,12,9,19); break;
                case "pin":
                    c.drawCircle(12,9,5,p); c.drawCircle(12,9,1.5f,p);
                    line(c,8,12,12,20,16,12);
                    break;
                case "route":
                    line(c,5,18,12,18,12,6,19,6); line(c,15,3,19,6,15,9);
                    break;
                case "people":
                    c.drawCircle(9,7,3,p); c.drawCircle(17,8,2.5f,p);
                    c.drawArc(3,12,15,22,180,180,false,p); c.drawArc(13,13,22,22,200,160,false,p);
                    break;
                case "orders":
                    c.drawRoundRect(5,5,19,22,2,2,p); c.drawRoundRect(9,2,15,7,1,1,p);
                    line(c,9,11,15,11); line(c,9,15,15,15); line(c,9,19,13,19); break;
                case "building":
                    line(c,3,21,21,21); c.drawRoundRect(5,3,12,21,1,1,p);
                    c.drawRoundRect(12,9,19,21,1,1,p); line(c,8,7,8,9); line(c,8,12,8,14); line(c,15,13,15,15); break;
                case "contact":
                    c.drawRoundRect(4,4,20,20,2,2,p); c.drawCircle(12,9,2.5f,p);
                    c.drawArc(7,12,17,19,190,160,false,p);
                    break;
                case "hermes":
                    c.drawRoundRect(4,7,20,18,3,3,p);
                    line(c,7,18,7,21,11,18); line(c,12,7,12,4);
                    c.drawCircle(12,3.7f,.7f,p);
                    c.drawCircle(9,12,1,p); c.drawCircle(15,12,1,p);
                    break;
                case "house":
                    line(c,3,11,12,4,21,11); line(c,6,10,6,20,18,20,18,10);
                    line(c,10,20,10,14,14,14,14,20);
                    break;
                case "chat":
                    c.drawRoundRect(4,5,20,17,3,3,p); line(c,7,17,7,21,12,17);
                    line(c,8,10,16,10); line(c,8,13,13,13);
                    break;
                case "search":
                    c.drawCircle(10,10,5.5f,p); line(c,14,14,20,20);
                    break;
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
