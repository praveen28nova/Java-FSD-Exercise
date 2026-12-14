package com.ridehailing.model.vehicle;

import com.ridehailing.model.common.Money;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Abstract base for all vehicles. Demonstrates template-method polymorphism via final calculateBaseFare().
 */
public abstract class Vehicle {

    private static final Pattern TN_PLATE_PATTERN = Pattern.compile("^TN-\\d{2}-[A-Z]{1,2}-\\d{4}$");
    private static final double CONGESTED_PEAK_SPEED_MULTIPLIER = 0.60;

    private final String registrationNumber;
    private final String model;
    private final String colour;

    protected Vehicle(String registrationNumber, String model) {
        this(registrationNumber, model, "White");
    }

    protected Vehicle(String registrationNumber, String model, String colour) {
        if (registrationNumber == null || !TN_PLATE_PATTERN.matcher(registrationNumber.trim()).matches()) {
            throw new IllegalArgumentException("Invalid Tamil Nadu plate number: " + registrationNumber);
        }
        if (model == null || model.isBlank()) {
            throw new IllegalArgumentException("Vehicle model cannot be blank");
        }
        if (colour == null || colour.isBlank()) {
            throw new IllegalArgumentException("Vehicle colour cannot be blank");
        }
        this.registrationNumber = registrationNumber.trim();
        this.model = model.trim();
        this.colour = colour.trim();
    }

    public String getRegistrationNumber() {
        return registrationNumber;
    }

    public String getModel() {
        return model;
    }

    public String getColour() {
        return colour;
    }

    public abstract VehicleType getType();

    public abstract Money baseFare();

    public abstract Money perKmRate();

    public abstract Money perMinuteRate();

    public abstract Money minimumFare();

    public abstract int seatCapacity();

    public abstract int averageSpeedKmph();

    public abstract int peakSpeedKmph();

    public final Money calculateBaseFare(double distanceKm, long minutes) {
        if (Double.isNaN(distanceKm) || distanceKm < 0.0) {
            throw new IllegalArgumentException("Distance cannot be negative: " + distanceKm);
        }
        if (minutes < 0) {
            throw new IllegalArgumentException("Minutes cannot be negative: " + minutes);
        }
        BigDecimal distComponent = perKmRate().asBigDecimal().multiply(BigDecimal.valueOf(distanceKm));
        BigDecimal timeComponent = perMinuteRate().asBigDecimal().multiply(BigDecimal.valueOf(minutes));
        Money total = Money.of(baseFare().asBigDecimal().add(distComponent).add(timeComponent));
        return total.max(minimumFare());
    }

    public long travelMinutes(double distanceKm, boolean peakHour, boolean congestedZone) {
        if (Double.isNaN(distanceKm) || distanceKm < 0.0) {
            throw new IllegalArgumentException("Distance cannot be negative: " + distanceKm);
        }
        double speed = peakHour ? peakSpeedKmph() : averageSpeedKmph();
        if (peakHour && congestedZone) {
            speed = speed * CONGESTED_PEAK_SPEED_MULTIPLIER;
        }
        long minutes = (long) Math.ceil((distanceKm / speed) * 60.0);
        return Math.max(1L, minutes);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Vehicle other)) return false;
        return registrationNumber.equals(other.registrationNumber);
    }

    @Override
    public int hashCode() {
        return Objects.hash(registrationNumber);
    }

    @Override
    public String toString() {
        return getType().getDisplayName() + " [" + registrationNumber + ", " + model + ", " + colour + "]";
    }
}
