package org.microcore.genesis.lab;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Lightweight vector material, resolution independent. Light is fixed at top-left. */
final class CeramicDrawable extends Drawable {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
    private final RectF area=new RectF(),rim=new RectF();
    private final float radius,one;
    private final int top,bottom,edge,light;
    private LinearGradient fill,glint;
    private int alpha=255;
    private ColorFilter filter;
    CeramicDrawable(Context c,int radiusDp,int top,int bottom,int edge,int light){
        radius=HomeStyle.dp(c,radiusDp);one=Math.max(1f,c.getResources().getDisplayMetrics().density);
        this.top=top;this.bottom=bottom;this.edge=edge;this.light=light;
    }
    @Override protected void onBoundsChange(Rect b){
        area.set(b.left,b.top,b.right,b.bottom);
        rim.set(area);rim.inset(one/2,one/2);
        if(b.width()>0&&b.height()>0){
            fill=new LinearGradient(b.left,b.top,b.right,b.bottom,top,bottom,Shader.TileMode.CLAMP);
            glint=new LinearGradient(b.left,b.top,b.right,b.bottom,new int[]{light,0x00ffffff,edge},new float[]{0,.54f,1},Shader.TileMode.CLAMP);
        }
    }
    @Override public void draw(Canvas canvas){
        if(area.isEmpty())return;
        paint.setAlpha(alpha);paint.setColorFilter(filter);paint.setStyle(Paint.Style.FILL);paint.setShader(fill);
        canvas.drawRoundRect(area,radius,radius,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(one);paint.setShader(glint);
        canvas.drawRoundRect(rim,Math.max(0,radius-one/2),Math.max(0,radius-one/2),paint);
        paint.setShader(null);paint.setStyle(Paint.Style.FILL);
    }
    @Override public void setAlpha(int a){alpha=a;invalidateSelf();}
    @Override public void setColorFilter(ColorFilter f){filter=f;invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    @Override public void getOutline(Outline o){o.setRoundRect(getBounds(),radius);o.setAlpha(alpha/255f);}
}
