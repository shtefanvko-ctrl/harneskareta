package org.microcore.genesis.lab;

import java.util.Locale;

final class CityProjection {
    private static final double WEST = 82.44, EAST = 82.68, SOUTH = 49.895, NORTH = 50.005;
    private static final double TOP = merc(NORTH), BOTTOM = merc(SOUTH);
    private CityProjection() {}

    private static double merc(double lat) {
        return Math.log(Math.tan(Math.PI / 4 + Math.toRadians(lat) / 2));
    }

    static boolean inside(double n) { return Double.isFinite(n) && n >= 0 && n <= 1; }

    static String pointUri(double x, double y) {
        String point = destination(x, y);
        return point == null ? null : "geo:" + point + "?z=16";
    }

    static String destination(double x, double y) {
        if (!inside(x) || !inside(y)) return null;
        double lon = WEST + x * (EAST - WEST);
        double lat = Math.toDegrees(2 * Math.atan(Math.exp(TOP - y * (TOP - BOTTOM))) - Math.PI / 2);
        return String.format(Locale.ROOT, "%.5f,%.5f", lat, lon);
    }
}
