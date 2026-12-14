package com.ridehailing.model.common;

import com.ridehailing.exception.OutOfServiceAreaException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * Defines Chennai Metro service boundaries, hotspots, congested zones, and peak/night hours.
 */
public final class ServiceArea {

    public static final double MIN_LAT = 12.80;
    public static final double MAX_LAT = 13.20;
    public static final double MIN_LON = 80.00;
    public static final double MAX_LON = 80.32;

    private static final double HOTSPOT_RADIUS_KM = 1.5;
    private static final double CONGESTED_RADIUS_KM = 3.0;

    private static final List<Location> HOTSPOTS = List.of(
            ChennaiPlaces.CHENNAI_CENTRAL,
            ChennaiPlaces.KOYAMBEDU,
            ChennaiPlaces.CHENNAI_AIRPORT
    );

    private static final List<Location> CONGESTED_ZONES = List.of(
            ChennaiPlaces.T_NAGAR,
            ChennaiPlaces.KOYAMBEDU,
            ChennaiPlaces.PERUNGUDI,
            ChennaiPlaces.SHOLINGANALLUR
    );

    private ServiceArea() {
    }

    public static boolean contains(Location location) {
        Objects.requireNonNull(location, "Location cannot be null");
        double lat = location.getLatitude();
        double lon = location.getLongitude();
        return lat >= MIN_LAT && lat <= MAX_LAT && lon >= MIN_LON && lon <= MAX_LON;
    }

    public static void validateInside(Location location, String label) throws OutOfServiceAreaException {
        if (!contains(location)) {
            throw new OutOfServiceAreaException(
                    label + " location '" + location.getName() + "' is outside Chennai Metro service area");
        }
    }

    public static boolean isHotspot(Location location) {
        Objects.requireNonNull(location, "Location cannot be null");
        for (Location hotspot : HOTSPOTS) {
            if (location.isWithinKm(hotspot, HOTSPOT_RADIUS_KM)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isCongestedZone(Location location) {
        Objects.requireNonNull(location, "Location cannot be null");
        for (Location zone : CONGESTED_ZONES) {
            if (location.isWithinKm(zone, CONGESTED_RADIUS_KM)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isPeakHour(LocalDateTime time) {
        Objects.requireNonNull(time, "Time cannot be null");
        int hour = time.getHour();
        return (hour >= 8 && hour < 11) || (hour >= 17 && hour < 21);
    }

    public static boolean isNightHour(LocalDateTime time) {
        Objects.requireNonNull(time, "Time cannot be null");
        int hour = time.getHour();
        return hour >= 23 || hour < 5;
    }
}
