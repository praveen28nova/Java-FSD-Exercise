package com.ridehailing.model.user;

import com.ridehailing.model.common.Location;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Abstract base entity for Customers and Captains. Identity equality is fixed by ID.
 */
public abstract class User {

    private static final Pattern PHONE_PATTERN = Pattern.compile("^\\+91 \\d{5} \\d{5}$");

    private final String id;
    private final String name;
    private final String phone;
    private Location location;
    private int ratingCount;
    private int ratingTotal;

    protected User(String id, String name, String phone, Location location) {
        this(id, name, phone, location, 0, 0);
    }

    protected User(String id, String name, String phone, Location location, int ratingCount, int ratingTotal) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("User id cannot be blank");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("User name cannot be blank");
        }
        if (phone == null || !PHONE_PATTERN.matcher(phone.trim()).matches()) {
            throw new IllegalArgumentException("Phone must match '+91 XXXXX XXXXX': " + phone);
        }
        if (ratingCount < 0 || ratingTotal < 0) {
            throw new IllegalArgumentException("Ratings cannot be negative");
        }
        this.id = id.trim();
        this.name = name.trim();
        this.phone = phone.trim();
        this.location = Objects.requireNonNull(location, "Location cannot be null");
        this.ratingCount = ratingCount;
        this.ratingTotal = ratingTotal;
    }

    public abstract String getRole();

    protected final void moveTo(Location newLocation) {
        this.location = Objects.requireNonNull(newLocation, "New location cannot be null");
    }

    public void receiveRating(int stars) {
        if (stars < 1 || stars > 5) {
            throw new IllegalArgumentException("Rating stars must be between 1 and 5: " + stars);
        }
        this.ratingCount++;
        this.ratingTotal += stars;
    }

    public double getAverageRating() {
        return ratingCount == 0 ? 0.0 : (double) ratingTotal / ratingCount;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getPhone() {
        return phone;
    }

    public Location getLocation() {
        return location;
    }

    public int getRatingCount() {
        return ratingCount;
    }

    public int getRatingTotal() {
        return ratingTotal;
    }

    @Override
    public final boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof User other)) return false;
        return id.equals(other.id);
    }

    @Override
    public final int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return getRole() + " " + name + " (" + id + ")";
    }
}
