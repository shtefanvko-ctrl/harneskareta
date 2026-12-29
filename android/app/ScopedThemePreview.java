package org.microcore.genesis.lab;
import java.lang.ref.WeakReference;
/** Ephemeral theme preview belongs only to the activity that owns the chooser. */
final class ScopedThemePreview {
    private WeakReference<Object> owner=new WeakReference<>(null);
    private ThemePalette.Theme value;
    synchronized ThemePalette.Theme visible(Object request,ThemePalette.Theme saved){
        return request!=null&&owner.get()==request&&value!=null?value:saved;
    }
    synchronized boolean choose(Object request,ThemePalette.Theme saved,ThemePalette.Theme next){
        if(request==null||next==null)return false;
        Object prior=owner.get();
        if(prior!=null&&prior!=request)return false;
        if(next==visible(request,saved))return false;
        owner=new WeakReference<>(request);value=next;return true;
    }
    synchronized boolean cancel(Object request){
        if(request==null||owner.get()!=request)return false;
        owner.clear();value=null;return true;
    }
}
