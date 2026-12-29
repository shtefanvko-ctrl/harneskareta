package org.microcore.genesis.lab;
/** Conservative presentation policy, measured in the available window (not screen). */
final class FirstAccessLayout {
    private FirstAccessLayout(){}
    static boolean pinActions(float width,float height,float fontScale){
        if(!Float.isFinite(width)||!Float.isFinite(height)||!Float.isFinite(fontScale)||width<=0||height<=0||fontScale<=0)return false;
        // Long labels may wrap twice or more. Reserve space for the scroll
        // viewport as well as controls and panel padding.
        return width>=320&&height>=480&&fontScale<=1.4f;
    }
}
