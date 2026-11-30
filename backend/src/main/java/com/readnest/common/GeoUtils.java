package com.readnest.common;

/** Distance helpers for "libraries near me". */
public final class GeoUtils {

    private GeoUtils() {}

    /** Great-circle distance between two points in kilometres (Haversine formula). */
    public static double distanceKm(double lat1, double lng1, double lat2, double lng2) {
        double r = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * r * Math.asin(Math.sqrt(a));
    }

    public static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }
}
