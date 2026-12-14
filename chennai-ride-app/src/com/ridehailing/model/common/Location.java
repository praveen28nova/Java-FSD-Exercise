package com.ridehailing.model.common;

import java.util.Objects;

/**
 * Immutable geographic coordinate with a descriptive label.
 * Two locations are equal when their coordinates match regardless of label.
 */
public final class Location {

    private static final double EARTH_RADIUS_KM = 6371.0;

    private final String name;
    private final double latitude;
    private final double longitude;

    public Location(String name, double latitude, double longitude) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Location name cannot be blank");
        }
        if (Double.isNaN(latitude) || latitude < -90.0 || latitude > 90.0) {
            throw new IllegalArgumentException("Invalid latitude: " + latitude);
        }
        if (Double.isNaN(longitude) || longitude < -180.0 || longitude > 180.0) {
            throw new IllegalArgumentException("Invalid longitude: " + longitude);
        }
        this.name = name.trim();
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public String getName() {
        return name;
    }

    public double getLatitude() {
        return latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public double distanceTo(Location other) {
        Objects.requireNonNull(other, "Target location cannot be null");
        double lat1 = Math.toRadians(this.latitude);
        double lat2 = Math.toRadians(other.latitude);
        double dLat = Math.toRadians(other.latitude - this.latitude);
        double dLon = Math.toRadians(other.longitude - this.longitude);

        double a = Math.sin(dLat / 2.0) * Math.sin(dLat / 2.0)
                + Math.cos(lat1) * Math.cos(lat2) * Math.sin(dLon / 2.0) * Math.sin(dLon / 2.0);
        double c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));
        return EARTH_RADIUS_KM * c;
    }

    public boolean isWithinKm(Location other, double km) {
        if (km < 0) {
            throw new IllegalArgumentException("Distance km cannot be negative");
        }
        return distanceTo(other) <= km;
    }

    public boolean isWithinMeters(Location other, double meters) {
        if (meters < 0) {
            throw new IllegalArgumentException("Distance meters cannot be negative");
        }
        return distanceTo(other) * 1000.0 <= meters;
    }

    public Location pointTowards(Location dest, double fraction, String pointName) {
        Objects.requireNonNull(dest, "Destination location cannot be null");
        if (Double.isNaN(fraction) || fraction < 0.0 || fraction > 1.0) {
            throw new IllegalArgumentException("Fraction must be between 0.0 and 1.0: " + fraction);
        }
        double lat = this.latitude + (dest.latitude - this.latitude) * fraction;
        double lon = this.longitude + (dest.longitude - this.longitude) * fraction;
        return new Location(pointName, lat, lon);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Location other)) return false;
        return Double.compare(this.latitude, other.latitude) == 0
                && Double.compare(this.longitude, other.longitude) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(Double.valueOf(latitude), Double.valueOf(longitude));
    }

    @Override
    public String toString() {
        return String.format("%s (%.4f, %.4f)", name, latitude, longitude);
    }
}
