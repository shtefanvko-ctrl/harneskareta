package org.microcore.genesis.lab;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.widget.LinearLayout;

/** Owner-approved icon-only shell. Selection is visible and accessible; no individual rim. */
final class MenuSurface {
    private enum Appearance { ACTIVE, INACTIVE }
    static void flatControl(View view){
        view.setElevation(0);
        LivePalette.bind(view,"background",w->{Context c=w.getContext();ThemePalette p=ThemeStore.palette(c);w.setBackground(new RippleDrawable(ColorStateList.valueOf((p.accentText&0xffffff)|0x18000000),null,HomeStyle.shape(c,HomePalette.PAPER,12,0)));});
    }
    static void apply(LinearLayout tile,boolean selected){
        Appearance next=selected?Appearance.ACTIVE:Appearance.INACTIVE;
        if(tile.getTag()==next)return;
        if(tile.getChildCount()!=1||!(tile.getChildAt(0) instanceof HomeStyle.Icon))throw new IllegalStateException("Icon-only menu structure");
        ((HomeStyle.Icon)tile.getChildAt(0)).setMenuRole(selected);
        tile.setSelected(selected);tile.setElevation(0);
        LivePalette.bind(tile,"background",w->{Context c=w.getContext();ThemePalette p=ThemeStore.palette(c);Drawable marker=selected?new Underline(c,p.accentText):null;
            w.setBackground(new RippleDrawable(ColorStateList.valueOf((p.accentText&0xffffff)|0x22000000),marker,HomeStyle.shape(c,HomePalette.PAPER,12,0)));});
        tile.setTag(next);
    }
    private static final class Underline extends Drawable {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int gap,line,half;
        Underline(Context c,int color){paint.setColor(color);gap=HomeStyle.dp(c,3);line=Math.max(1,HomeStyle.dp(c,2));half=HomeStyle.dp(c,10);}
        @Override public void draw(Canvas canvas){Rect b=getBounds();float x=b.exactCenterX(),y=b.bottom-gap;canvas.drawRoundRect(x-half,y-line,x+half,y,line/2f,line/2f,paint);}
        @Override public void setAlpha(int value){paint.setAlpha(value);invalidateSelf();}
        @Override public void setColorFilter(ColorFilter f){paint.setColorFilter(f);invalidateSelf();}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
}
