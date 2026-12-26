package org.microcore.genesis.lab;
/** Bounds in physical pixels, excluding system bars and a deliberate outer margin. */
final class CityDialogMetrics {
    private CityDialogMetrics(){}
    static int extent(int full,int leadingInset,int trailingInset,int margin,int cap){
        long usable=(long)full-Math.max(0,leadingInset)-Math.max(0,trailingInset)-2L*Math.max(0,margin);
        return (int)Math.max(1,Math.min((long)Math.max(1,cap),usable));
    }
}
