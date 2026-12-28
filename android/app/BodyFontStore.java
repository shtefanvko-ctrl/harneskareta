package org.microcore.genesis.lab;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import java.util.EnumMap;

/** Private styling only. Never transmits choice or changes the brand typography. */
final class BodyFontStore {
    private static final String KEY="body_font";
    private static final EnumMap<BodyFont,Typeface[]> cache=new EnumMap<>(BodyFont.class);
    private BodyFontStore(){}
    private static SharedPreferences prefs(Context c){return c.getApplicationContext().getSharedPreferences(ThemeStore.PREFS,Context.MODE_PRIVATE);}
    static BodyFont current(Context c){
        try{return BodyFont.restore(prefs(c).getString(KEY,null));}catch(ClassCastException invalid){return BodyFont.IBM_PLEX;}
    }
    static ThemeStore.Change select(Context c,BodyFont font){
        if(font==null||font==current(c))return ThemeStore.Change.UNCHANGED;
        return prefs(c).edit().putString(KEY,font.name()).commit()?ThemeStore.Change.SAVED:ThemeStore.Change.FAILED;
    }
    static Typeface currentFace(Context c,boolean strong){return face(c,current(c),strong);}
    static synchronized Typeface face(Context c,BodyFont font,boolean strong){
        Typeface[] faces=cache.get(font);
        if(faces==null){faces=new Typeface[2];cache.put(font,faces);}
        int n=strong?1:0,weight=strong?700:400;
        if(faces[n]==null){
            try{faces[n]=new Typeface.Builder(c.getAssets(),font.asset).setFontVariationSettings("'wght' "+weight).setWeight(weight).build();}
            catch(RuntimeException ignored){faces[n]=null;}
            if(faces[n]==null)faces[n]=strong?Typeface.DEFAULT_BOLD:Typeface.DEFAULT;
        }
        return faces[n];
    }
}
