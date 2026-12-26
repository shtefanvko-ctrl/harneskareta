package org.microcore.genesis.lab;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Lightweight vector material, resolution independent. Light is fixed at top-left. */
final class CeramicDrawable extends Drawable {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
    private final RectF area=new RectF(),rim=new RectF(),inner=new RectF();
    private final float radius,one;
    private final int top,bottom,edge,light;
    private LinearGradient fill,glint,contact;
    private boolean pressed;
    private int alpha=255;
    private ColorFilter filter;
    CeramicDrawable(Context c,int radiusDp,int top,int bottom,int edge,int light){
        radius=HomeStyle.dp(c,radiusDp);one=Math.max(1f,c.getResources().getDisplayMetrics().density);
        this.top=top;this.bottom=bottom;this.edge=edge;this.light=light;
    }
    @Override protected void onBoundsChange(Rect b){
        area.set(b.left,b.top,b.right,b.bottom);
        rim.set(area);rim.inset(one/2,one/2);
        inner.set(area);inner.inset(one*1.5f,one*1.5f);
        updateShaders();
    }
    private void updateShaders(){
        if(area.isEmpty())return;
        int shade=DashboardTones.mix(edge,0xff000000,.18);
        int shine=light;
        if(pressed){int swap=shade;shade=shine;shine=swap;}
        int first=pressed?bottom:top,last=pressed?top:bottom;
        // Main face stays within contrast-verified endpoints. The narrower rim catches
        // directional light; the outer edge carries a separate contact shadow.
        fill=new LinearGradient(area.left,area.top,area.right,area.bottom,
                new int[]{first,DashboardTones.mix(first,last,.30),last},new float[]{0,.45f,1},Shader.TileMode.CLAMP);
        glint=new LinearGradient(area.left,area.top,area.right,area.bottom,
                new int[]{shine,DashboardTones.mix(shine,edge,.52),shade},new float[]{0,.44f,1},Shader.TileMode.CLAMP);
        contact=new LinearGradient(area.left,area.top,area.left,area.bottom,
                new int[]{pressed?shade:light,edge,pressed?light:shade},new float[]{0,.53f,1},Shader.TileMode.CLAMP);
    }
    @Override public void draw(Canvas canvas){
        if(area.isEmpty())return;
        paint.setAlpha(alpha);paint.setColorFilter(filter);paint.setStyle(Paint.Style.FILL);paint.setShader(fill);
        canvas.drawRoundRect(area,radius,radius,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(one);paint.setShader(contact);
        canvas.drawRoundRect(rim,Math.max(0,radius-one/2),Math.max(0,radius-one/2),paint);
        if(!inner.isEmpty()){
            paint.setStrokeWidth(one);paint.setShader(glint);
            canvas.drawRoundRect(inner,Math.max(0,radius-one*1.5f),Math.max(0,radius-one*1.5f),paint);
        }
        paint.setShader(null);paint.setStyle(Paint.Style.FILL);
    }
    @Override public boolean isStateful(){return true;}
    @Override protected boolean onStateChange(int[] state){
        boolean down=false;
        for(int value:state)if(value==android.R.attr.state_pressed){down=true;break;}
        if(down==pressed)return false;
        pressed=down;updateShaders();invalidateSelf();return true;
    }
    @Override public void setAlpha(int a){alpha=a;invalidateSelf();}
    @Override public void setColorFilter(ColorFilter f){filter=f;invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    @Override public void getOutline(Outline o){o.setRoundRect(getBounds(),radius);o.setAlpha(alpha/255f);}
}
