package com.ridehailing.model.vehicle;

/**
 * Intermediate abstract class demonstrating multilevel inheritance: Vehicle -> Cab -> CabEconomy / CabPremium.
 */
public abstract class Cab extends Vehicle {

    protected Cab(String registrationNumber, String model) {
        super(registrationNumber, model);
    }

    protected Cab(String registrationNumber, String model, String colour) {
        super(registrationNumber, model, colour);
    }

    @Override
    public int averageSpeedKmph() {
        return 40;
    }

    @Override
    public int peakSpeedKmph() {
        return 32;
    }

    public boolean hasAirConditioning() {
        return true;
    }

    public abstract int luggageCapacity();

    @Override
    public String toString() {
        return super.toString() + " (AC, luggage=" + luggageCapacity() + ")";
    }
}
