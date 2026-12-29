package org.microcore.genesis.lab;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Original, simple contour pictograms of service categories, not photographs or stock claims. */
final class ServiceCategoryGlyph extends View {
    private final String id;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    ServiceCategoryGlyph(Context c,String id,int color){super(c);this.id=id;LivePalette.bind(this,"icon",w->{((ServiceCategoryGlyph)w).p.setColor(ThemeStore.foreground(w.getContext(),color));w.invalidate();});p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.75f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    private void path(Canvas c,float... points){Path path=new Path();path.moveTo(points[0],points[1]);for(int i=2;i<points.length;i+=2)path.lineTo(points[i],points[i+1]);c.drawPath(path,p);}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float s=Math.min(getWidth(),getHeight())/32f;c.save();c.translate((getWidth()-32*s)/2f,(getHeight()-32*s)/2f);c.scale(s,s);
        switch(id){
            case "wash": {Path q=new Path();q.moveTo(16,3);q.cubicTo(12,10,7,15,7,21);q.cubicTo(7,32,25,32,25,21);q.cubicTo(25,15,20,10,16,3);c.drawPath(q,p);break;}
            case "fuel":c.drawRoundRect(6,4,20,28,2,2,p);path(c,6,13,20,13);path(c,20,16,24,16,24,25,27,25,27,10,23,6);break;
            case "cooling_heating":{Path q=new Path();q.moveTo(12,19);q.lineTo(12,6);q.quadTo(16,1,20,6);q.lineTo(20,19);q.cubicTo(30,30,2,30,12,19);c.drawPath(q,p);path(c,16,9,16,23);break;}
            case "climate":path(c,16,4,16,28);path(c,5,10,27,22);path(c,5,22,27,10);break;
            case "engine":path(c,5,10,10,10,10,6,19,6,19,10,27,10,27,25,12,25,5,19,5,10);path(c,2,12,2,20);path(c,15,3,15,6);break;
            case "transmission":path(c,8,6,8,26);path(c,16,6,16,26);path(c,24,6,24,26);path(c,8,16,24,16);break;
            case "suspension_steering":path(c,16,2,16,7);path(c,9,7,23,7,9,11,23,15,9,19,23,23,9,26,23,26);path(c,16,26,16,30);break;
            case "exhaust":path(c,3,12,9,12,9,8,23,8,23,12,29,12,29,20,23,20,23,24,9,24,9,20,3,20,3,12);break;
            case "electrical":path(c,18,3,7,17,14,17,13,29,25,13,17,13,18,3);break;
            case "brakes":c.drawCircle(16,16,12,p);c.drawCircle(16,16,6,p);break;
            case "tires":c.drawCircle(16,16,12,p);c.drawCircle(16,16,6,p);path(c,10,16,22,16);path(c,16,10,16,22);break;
            case "alignment":path(c,5,6,5,26);path(c,27,6,27,26);path(c,6,16,26,16);path(c,11,11,6,16,11,21);path(c,21,11,26,16,21,21);break;
            case "body_welding":path(c,5,23,10,28,23,15,18,10,5,23);path(c,24,4,24,9);path(c,27,11,31,11);path(c,20,5,18,2);break;
            case "paint":c.drawRect(4,6,23,14,p);path(c,23,10,28,10,28,18,16,18,16,28);break;
            case "glass":path(c,7,7,25,7,30,25,2,25,7,7);path(c,12,20,21,11);break;
            case "lighting":{Path q=new Path();q.moveTo(11,23);q.lineTo(21,23);q.cubicTo(20,17,25,16,25,11);q.cubicTo(25,0,7,0,7,11);q.cubicTo(7,16,12,17,11,23);c.drawPath(q,p);path(c,12,27,20,27);break;}
            default:c.drawCircle(16,16,10,p);
        }
        c.restore();
    }
}
