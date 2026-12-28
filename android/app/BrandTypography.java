package org.microcore.genesis.lab;
import android.content.Context;
import android.graphics.Typeface;
/** Licensed wordmark only. Approved Furore is not bundled until redistribution is verified. */
final class BrandTypography {
    private static Typeface face;
    private BrandTypography(){}
    static synchronized Typeface wordmark(Context c){
        if(face==null){
            try{face=new Typeface.Builder(c.getAssets(),"fonts/fredoka.ttf").setFontVariationSettings("'wght' 700, 'wdth' 100").setWeight(700).build();}
            catch(RuntimeException e){face=null;}
            if(face==null)face=Typeface.DEFAULT_BOLD;
        }
        return face;
    }
    static Typeface heading(Context c){return Typeface.DEFAULT_BOLD;}
}
