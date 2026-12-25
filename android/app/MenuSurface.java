package org.microcore.genesis.lab;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Tactile ceramic navigation surface. Render only: no navigation or network effects. */
final class MenuSurface {
    static final int TOP=0xfffdfdfc, BOTTOM=0xffefeeeb, EDGE=0xffe6e5e5;
    static final int ACTIVE=HomePalette.ACCENT, INACTIVE=HomePalette.GRAPHITE;
    private enum Appearance { ACTIVE, INACTIVE }
    static void apply(LinearLayout tile, boolean selected){
        Appearance next=selected?Appearance.ACTIVE:Appearance.INACTIVE;
        if(tile.getTag()==next)return;
        Context c=tile.getContext();
        if(tile.getChildCount()!=2)throw new IllegalStateException("Menu tile structure");
        HomeStyle.Icon icon=(HomeStyle.Icon)tile.getChildAt(0);
        TextView label=(TextView)tile.getChildAt(1);
        ThemePalette p=ThemeStore.palette(c);boolean brand=ThemeStore.current(c)==ThemePalette.Theme.BRAND;
        int fg=selected?p.accentText:p.icon;
        icon.setMenuColor(fg);label.setTextColor(fg);
        tile.setSelected(selected);
        tile.setElevation(HomeStyle.dp(c,selected?3:0));
        // Fine white rim and cool-warm ceramic lighting, without a raster dependency.
        Drawable base=selected?(brand?new CeramicDrawable(c,16,TOP,BOTTOM,EDGE,0xffFFFFFF):new CeramicDrawable(c,16,p.paper,p.tint,p.border,p.highlight))
            :HomeStyle.shape(c,HomePalette.PAPER,16,0);
        tile.setBackground(new RippleDrawable(ColorStateList.valueOf((p.accentText&0x00ffffff)|0x22000000),base,HomeStyle.shape(c,HomePalette.PAPER,16,0)));
        tile.setTag(next);
    }
}
