package org.microcore.genesis.lab;
import android.app.Activity;
import android.os.Build;
import android.view.*;
/** Common floating-dialog dimensions excluding actual stable system bars/cutouts. */
final class CityDialogWindow {
    private CityDialogWindow(){}
    static int[] safe(Activity host,int capWidthDp,int capHeightDp,int marginHorizontalDp,int marginVerticalDp){
        android.util.DisplayMetrics display=host.getResources().getDisplayMetrics();
        int width=display.widthPixels,height=display.heightPixels,left=0,right=0,top=HomeStyle.dp(host,24),bottom=HomeStyle.dp(host,48);
        if(Build.VERSION.SDK_INT>=30){
            WindowMetrics metrics=host.getWindowManager().getCurrentWindowMetrics();
            width=metrics.getBounds().width();height=metrics.getBounds().height();
            android.graphics.Insets bars=metrics.getWindowInsets().getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            left=bars.left;right=bars.right;top=bars.top;bottom=bars.bottom;
        }else{
            WindowInsets bars=host.getWindow().getDecorView().getRootWindowInsets();
            if(bars!=null){left=bars.getStableInsetLeft();right=bars.getStableInsetRight();top=bars.getStableInsetTop();bottom=bars.getStableInsetBottom();}
        }
        return new int[]{CityDialogMetrics.extent(width,left,right,HomeStyle.dp(host,marginHorizontalDp),HomeStyle.dp(host,capWidthDp)),
            CityDialogMetrics.extent(height,top,bottom,HomeStyle.dp(host,marginVerticalDp),HomeStyle.dp(host,capHeightDp))};
    }
}
