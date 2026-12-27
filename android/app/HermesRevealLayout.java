package org.microcore.genesis.lab;

import android.content.Context;
import android.graphics.Canvas;
import android.view.View;
import android.widget.FrameLayout;

/** Measures the whole panel at its natural height; reveals it in the header flow. */
final class HermesRevealLayout extends FrameLayout {
    private float reveal=1f;
    private int fullHeight;
    private final int gap;
    HermesRevealLayout(Context context,int gapPx){
        super(context);
        gap=gapPx;
        setClipChildren(false);
        setClipToPadding(false);
    }
    float reveal(){return reveal;}
    int fullHeight(){return fullHeight;}
    void setReveal(float value){
        float next=HermesGesture.clamp(value);
        if(reveal==next)return;
        reveal=next;
        // A partially visible prompt must not expose offscreen touch targets
        // to accessibility services. Its complete controls return at rest.
        setImportantForAccessibility(next==1f?View.IMPORTANT_FOR_ACCESSIBILITY_AUTO:View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        requestLayout();
        invalidate();
    }
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        super.onMeasure(widthSpec,heightSpec);
        fullHeight=getChildCount()==0?0:getChildAt(0).getMeasuredHeight()+gap;
        int width=getMeasuredWidth();
        setMeasuredDimension(width,Math.round(fullHeight*reveal));
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        if(getChildCount()==0)return;
        View panel=getChildAt(0);
        int top=getHeight()-panel.getMeasuredHeight();
        panel.layout(0,top,getWidth(),top+panel.getMeasuredHeight());
    }
    @Override protected void dispatchDraw(Canvas canvas){
        if(reveal<=0f)return;
        if(reveal==1f){super.dispatchDraw(canvas);return;}
        int save=canvas.save();
        canvas.clipRect(0,0,getWidth(),getHeight());
        super.dispatchDraw(canvas);
        canvas.restoreToCount(save);
    }
}
