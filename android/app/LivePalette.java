package org.microcore.genesis.lab;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.content.res.ColorStateList;
import java.util.function.Consumer;
/** Typed, view-local repaint only. No reset, focus move, data read or persistence. */
final class LivePalette {
    private LivePalette(){}
    private static int key(View v){int id=v.getResources().getIdentifier("live_palette_bindings","id",v.getContext().getPackageName());if(id==0)throw new IllegalStateException("Missing palette binding id");return id;}
    @SuppressWarnings("unchecked")
    private static PaintBindings<View> bindings(View v,boolean create){
        int key=key(v);Object tag=v.getTag(key);
        if(tag==null&&create){tag=new PaintBindings<View>();v.setTag(key,tag);}
        if(tag!=null&&!(tag instanceof PaintBindings))throw new IllegalStateException("Palette tag collision");
        return (PaintBindings<View>)tag;
    }
    static void bind(View v,String slot,Consumer<View> painter){bindings(v,true).bind(slot,painter,v);}
    static void clear(View v,String slot){PaintBindings<View> p=bindings(v,false);if(p!=null)p.clear(slot);}
    static void text(TextView v,int token){bind(v,"text",w->((TextView)w).setTextColor(ThemeStore.foreground(w.getContext(),token)));}
    static void hint(TextView v,int token){bind(v,"hint",w->((TextView)w).setHintTextColor(ThemeStore.foreground(w.getContext(),token)));}
    static void fixedText(TextView v,int color){clear(v,"text");v.setTextColor(color);}
    static void fill(View v,int token){bind(v,"background",w->w.setBackgroundColor(ThemeStore.background(w.getContext(),token)));}
    static void tint(TextView v,int token){bind(v,"compoundTint",w->((TextView)w).setCompoundDrawableTintList(ColorStateList.valueOf(ThemeStore.foreground(w.getContext(),token))));}
    static ColorStateList enabledColors(View v,int active,int inactive){
        return new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},
            new int[]{ThemeStore.foreground(v.getContext(),inactive),ThemeStore.foreground(v.getContext(),active)});
    }
    static void stateText(TextView v,int active,int inactive){bind(v,"text",w->((TextView)w).setTextColor(enabledColors(w,active,inactive)));}
    static void stateTint(TextView v,int active,int inactive){bind(v,"compoundTint",w->((TextView)w).setCompoundDrawableTintList(enabledColors(w,active,inactive)));}
    static void radio(android.widget.CompoundButton v,int active,int inactive){bind(v,"radioTint",w->((android.widget.CompoundButton)w).setButtonTintList(new ColorStateList(
        new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},
        new int[]{ThemeStore.foreground(w.getContext(),active),ThemeStore.foreground(w.getContext(),inactive)})));}
    static void nativeButton(android.widget.Button v){stateText(v,HomePalette.INK,HomePalette.MUTED);DashboardSurface.card(v,14,true);}
    static void refresh(View... roots){
        java.util.Set<View> seen=java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<View,Boolean>());
        for(View root:roots)refresh(root,seen);
    }
    private static void refresh(View v,java.util.Set<View> seen){
        if(v==null||!seen.add(v))return;
        PaintBindings<View> p=bindings(v,false);if(p!=null)p.refresh(v);
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)refresh(g.getChildAt(i),seen);}
        v.invalidate();
    }
}
