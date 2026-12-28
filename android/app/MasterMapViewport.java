package org.microcore.genesis.lab;
/** A scrollable preview consumes only the central viewport; map and nav remain independent. */
final class MasterMapViewport {
    static int height(int viewport,int attribution,int minimum,int maximum){
        int low=Math.max(1,minimum),high=Math.max(low,maximum);
        long space=(long)Math.max(0,viewport)-Math.max(0,attribution);
        return (int)Math.min(high,Math.max(low,space));
    }
    private MasterMapViewport(){}
}
