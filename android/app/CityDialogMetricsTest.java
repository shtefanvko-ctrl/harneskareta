package org.microcore.genesis.lab;
final class CityDialogMetricsTest {
    public static void main(String[] args){
        if(CityDialogMetrics.extent(640,24,48,12,680)!=544)throw new AssertionError("320x640 navigation safe");
        if(CityDialogMetrics.extent(800,24,48,12,680)!=680)throw new AssertionError("480dp cap");
        if(CityDialogMetrics.extent(640,24,300,12,680)!=292)throw new AssertionError("IME visible area");
        if(CityDialogMetrics.extent(240,24,48,12,680)!=144)throw new AssertionError("never force dialog beyond small viewport");
        if(CityDialogMetrics.extent(32,24,48,12,680)!=1)throw new AssertionError("degenerate bounds");
        System.out.println("PASS city modal safe system/IME bounds and responsive cap");
    }
}
