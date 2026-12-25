package org.microcore.genesis.lab;
import android.app.Activity;import android.graphics.*;import android.view.View;import static org.microcore.genesis.lab.HomeStyle.*;
/** Small verified preview, optional marker belongs to same geo snapshot. */
final class CatalogMapPreview extends View{
 private final CatalogMapAsset.Binding binding;private CatalogMapAsset asset;private final double[] point;
 private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
 private final int emptyText;
 CatalogMapPreview(Activity host,String expected,double[] xy){super(host);emptyText=ThemeStore.foreground(host,MUTED);point=xy;binding=new CatalogMapAsset.Binding(this,expected,a->{asset=a;invalidate();});}
 void showSource(){String message=asset==null?"Проверенная карта пока недоступна.":asset.source+"\n"+asset.attribution;new android.app.AlertDialog.Builder(getContext()).setTitle("Источник карты").setMessage(message).setPositiveButton("Закрыть",null).show();}
 @Override protected void onAttachedToWindow(){super.onAttachedToWindow();binding.refresh();}
 @Override protected void onDetachedFromWindow(){binding.clear();super.onDetachedFromWindow();}
 @Override protected void onWindowVisibilityChanged(int visibility){super.onWindowVisibilityChanged(visibility);if(binding!=null){if(visibility==VISIBLE)binding.refresh();else binding.clear();}}
 @Override protected void onDraw(Canvas canvas){
  super.onDraw(canvas);
  if(asset==null){brush.setColor(emptyText);brush.setTextSize(dp(getContext(),12));canvas.drawText("Карта недоступна",dp(getContext(),8),dp(getContext(),25),brush);return;}
  Bitmap image=asset.image;float scale=Math.min((float)getWidth()/image.getWidth(),(float)getHeight()/image.getHeight());float w=scale*image.getWidth(),h=scale*image.getHeight(),x=(getWidth()-w)/2,y=(getHeight()-h)/2;
  canvas.drawBitmap(image,null,new RectF(x,y,x+w,y+h),brush);
  if(point!=null){float px=x+(float)point[0]*w,py=y+(float)point[1]*h;brush.setColor(PAPER);canvas.drawCircle(px,py,dp(getContext(),9),brush);brush.setColor(BRAND);canvas.drawCircle(px,py,dp(getContext(),6),brush);}
 }
}
