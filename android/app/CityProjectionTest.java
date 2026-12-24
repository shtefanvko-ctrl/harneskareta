package org.microcore.genesis.lab;

public final class CityProjectionTest {
    public static void main(String[] args) {
        if (!"50.00500,82.44000".equals(CityProjection.destination(0, 0))
            || !"49.89500,82.68000".equals(CityProjection.destination(1, 1))
            || !CityProjection.destination(.5, .5).endsWith(",82.56000")
            || CityProjection.destination(Double.NaN, .5) != null
            || CityProjection.destination(.5, 1.001) != null) throw new AssertionError("Map destination projection");
        java.util.Locale original = java.util.Locale.getDefault();
        try {
            java.util.Locale.setDefault(java.util.Locale.FRANCE);
            if (!"geo:50.00500,82.44000?z=16".equals(CityProjection.pointUri(0, 0))
                || !"geo:49.89500,82.68000?z=16".equals(CityProjection.pointUri(1, 1))
                || CityProjection.pointUri(-.001, .5) != null
                || CityProjection.pointUri(.5, Double.POSITIVE_INFINITY) != null
                || CityProjection.pointUri(Double.NaN, 0) != null) throw new AssertionError("Map point URI");
        } finally {
            java.util.Locale.setDefault(original);
        }
        double[] point=CityProjection.normalized(49.95,82.56);
        if(point==null||!CityProjection.inside(point[0])||!CityProjection.inside(point[1]))throw new AssertionError("geopoint");
        if(CityProjection.normalized(55,82.56)!=null||CityProjection.normalized(Double.NaN,82.56)!=null)throw new AssertionError("outside map");
        System.out.println("CityProjectionTest passed");
    }
}
