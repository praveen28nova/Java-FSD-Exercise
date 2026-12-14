package com.ridehailing.model.vehicle;

import com.ridehailing.model.common.Money;

public final class Auto extends Vehicle {

    private static final Money BASE_FARE = Money.of(25);
    private static final Money PER_KM_RATE = Money.of(11);
    private static final Money PER_MIN_RATE = Money.of(1);
    private static final Money MIN_FARE = Money.of(35);

    public Auto(String registrationNumber, String model) {
        super(registrationNumber, model);
    }

    public Auto(String registrationNumber, String model, String colour) {
        super(registrationNumber, model, colour);
    }

    @Override
    public VehicleType getType() {
        return VehicleType.AUTO;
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
        return 3;
    }

    @Override
    public int averageSpeedKmph() {
        return 30;
    }

    @Override
    public int peakSpeedKmph() {
        return 22;
    }
}
