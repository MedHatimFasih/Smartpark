package ma.emsi.smartpark.parking.service;

/** Distance entre deux points GPS (formule de haversine), en mètres. */
public final class GeoDistance {

    private static final double EARTH_RADIUS_METERS = 6_371_000;

    private GeoDistance() {
    }

    public static double meters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_METERS * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    /** Écart de latitude (en degrés) qui correspond à une distance. */
    public static double latitudeDelta(double meters) {
        return Math.toDegrees(meters / EARTH_RADIUS_METERS);
    }

    /** Écart de longitude (en degrés) qui correspond à une distance, à cette latitude. */
    public static double longitudeDelta(double meters, double latitude) {
        double cos = Math.max(Math.cos(Math.toRadians(latitude)), 0.01);
        return Math.toDegrees(meters / (EARTH_RADIUS_METERS * cos));
    }
}
