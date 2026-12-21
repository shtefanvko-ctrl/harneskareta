package org.microcore.genesis.lab;

public final class CityProjectionTest {
    public static void main(String[] args) {
        if (!"50.00500,82.44000".equals(CityProjection.destination(0, 0))
            || !"49.89500,82.68000".equals(CityProjection.destination(1, 1))
            || !CityProjection.destination(.5, .5).endsWith(",82.56000")
            || CityProjection.destination(Double.NaN, .5) != null
            || CityProjection.destination(.5, 1.001) != null) throw new AssertionError("Map destination projection");
        System.out.println("CityProjectionTest passed");
    }
}
