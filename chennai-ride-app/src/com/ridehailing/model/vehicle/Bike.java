package com.ridehailing.model.vehicle;

import com.ridehailing.model.common.Money;

public final class Bike extends Vehicle {

    private static final Money BASE_FARE = Money.of(15);
    private static final Money PER_KM_RATE = Money.of(5);
    private static final Money PER_MIN_RATE = Money.of("0.50");
    private static final Money MIN_FARE = Money.of(25);

    public Bike(String registrationNumber, String model) {
        super(registrationNumber, model);
    }

    public Bike(String registrationNumber, String model, String colour) {
        super(registrationNumber, model, colour);
    }

    @Override
    public VehicleType getType() {
        return VehicleType.BIKE;
    }

    @Override
    public Money baseFare() {
        return BASE_FARE;
    }

    @Override
    public Money perKmRate() {
        return PER_KM_RATE;
    }

    @Override
    public Money perMinuteRate() {
        return PER_MIN_RATE;
    }

    @Override
    public Money minimumFare() {
        return MIN_FARE;
    }

    @Override
    public int seatCapacity() {
        return 1;
    }

    @Override
    public int averageSpeedKmph() {
        return 35;
    }

    @Override
    public int peakSpeedKmph() {
        return 28;
    }
}
