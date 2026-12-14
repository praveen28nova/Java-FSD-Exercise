package com.ridehailing.service;

import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.common.ServiceArea;
import com.ridehailing.model.ride.FareEstimate;
import com.ridehailing.model.ride.FareReceipt;
import com.ridehailing.model.ride.OutstandingFee;
import com.ridehailing.model.vehicle.Auto;
import com.ridehailing.model.vehicle.Bike;
import com.ridehailing.model.vehicle.CabEconomy;
import com.ridehailing.model.vehicle.CabPremium;
import com.ridehailing.model.vehicle.Vehicle;
import com.ridehailing.model.vehicle.VehicleType;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * Computes surge multipliers, fare estimates, and itemised FareReceipts using BigDecimal.
 */
public final class FareService {

    public static final String COUPON_FIRSTRIDE = "FIRSTRIDE";
    private static final BigDecimal MAX_SURGE = new BigDecimal("2.0");
    private static final Money FIRSTRIDE_MIN_TRIP = Money.of(100);
    private static final Money FIRSTRIDE_DISCOUNT = Money.of(50);

    public BigDecimal calculateSurge(Location pickup,
                                       LocalDateTime at,
                                       int openRequestsNearPickup,
                                       int freeCaptainsNearPickup) {
        Objects.requireNonNull(pickup, "Pickup cannot be null");
        Objects.requireNonNull(at, "Time cannot be null");
        if (openRequestsNearPickup < 0 || freeCaptainsNearPickup < 0) {
            throw new IllegalArgumentException("Demand and supply counts cannot be negative");
        }

        BigDecimal surge = BigDecimal.ONE;
        if (ServiceArea.isPeakHour(at)) {
            surge = surge.add(new BigDecimal("0.1"));
            if (ServiceArea.isHotspot(pickup)) {
                surge = surge.add(new BigDecimal("0.3"));
            }
        }

        int demand = openRequestsNearPickup + 1;
        int supply = freeCaptainsNearPickup;
        if (supply == 0) {
            surge = surge.add(new BigDecimal("0.5"));
        } else if (demand > supply) {
            BigDecimal ratio = BigDecimal.valueOf(demand - supply)
                    .divide(BigDecimal.valueOf(supply), 6, RoundingMode.HALF_UP);
            surge = surge.add(new BigDecimal("0.25").multiply(ratio));
        }

        BigDecimal rounded = surge.setScale(1, RoundingMode.HALF_UP);
        return rounded.compareTo(MAX_SURGE) > 0 ? MAX_SURGE : rounded;
    }

    public FareEstimate estimateFare(VehicleType type,
                                     Location pickup,
                                     Location drop,
                                     LocalDateTime at,
                                     int openRequestsNearPickup,
                                     int freeCaptainsNearPickup) {
        Vehicle prototype = prototypeVehicle(type);
        double distanceKm = pickup.distanceTo(drop);
        boolean peak = ServiceArea.isPeakHour(at);
        boolean congested = ServiceArea.isCongestedZone(pickup) || ServiceArea.isCongestedZone(drop);
        long minutes = prototype.travelMinutes(distanceKm, peak, congested);
        BigDecimal surge = calculateSurge(pickup, at, openRequestsNearPickup, freeCaptainsNearPickup);

        FareReceipt receipt = buildReceipt(
                prototype,
                distanceKm,
                minutes,
                0L,
                surge,
                ServiceArea.isNightHour(at),
                null,
                List.of()
        );
        return new FareEstimate(type, distanceKm, minutes, surge, receipt.getTotal());
    }

    public FareReceipt buildReceipt(Vehicle vehicle,
                                    double distanceKm,
                                    long durationMinutes,
                                    long waitingMinutes,
                                    BigDecimal surgeMultiplier,
                                    boolean nightStart,
                                    String couponCode,
                                    List<OutstandingFee> previousFees) {
        Objects.requireNonNull(vehicle, "Vehicle cannot be null");
        Objects.requireNonNull(surgeMultiplier, "Surge multiplier cannot be null");
        if (waitingMinutes < 0) {
            throw new IllegalArgumentException("Waiting minutes cannot be negative");
        }

        Money baseFare = vehicle.baseFare();
        Money distanceFare = Money.of(vehicle.perKmRate().asBigDecimal().multiply(BigDecimal.valueOf(distanceKm)));
        Money timeFare = Money.of(vehicle.perMinuteRate().asBigDecimal().multiply(BigDecimal.valueOf(durationMinutes)));
        Money fareBeforeSurge = vehicle.calculateBaseFare(distanceKm, durationMinutes);

        Money waitingCharge = waitingMinutes > 3 ? Money.of(waitingMinutes - 3) : Money.ZERO;
        BigDecimal surgeExtraFactor = surgeMultiplier.subtract(BigDecimal.ONE).max(BigDecimal.ZERO);
        Money surgeCharge = fareBeforeSurge.times(surgeExtraFactor);
        Money nightCharge = nightStart ? fareBeforeSurge.plus(surgeCharge).percent(20) : Money.ZERO;

        Money preliminaryTripFare = fareBeforeSurge.plus(waitingCharge).plus(surgeCharge).plus(nightCharge);
        Money couponDiscount = Money.ZERO;
        String appliedCoupon = null;
        if (couponCode != null && COUPON_FIRSTRIDE.equalsIgnoreCase(couponCode.trim())) {
            if (preliminaryTripFare.isGreaterThanOrEqual(FIRSTRIDE_MIN_TRIP)
                    && preliminaryTripFare.isGreaterThan(vehicle.minimumFare())) {
                Money maxAllowedDiscount = preliminaryTripFare.minus(vehicle.minimumFare());
                couponDiscount = FIRSTRIDE_DISCOUNT.min(maxAllowedDiscount);
                appliedCoupon = COUPON_FIRSTRIDE;
            }
        }

        return new FareReceipt(
                baseFare,
                distanceFare,
                timeFare,
                fareBeforeSurge,
                waitingCharge,
                surgeMultiplier,
                surgeCharge,
                nightCharge,
                appliedCoupon,
                couponDiscount,
                previousFees
        );
    }

    public static boolean isKnownCoupon(String couponCode) {
        return couponCode != null && COUPON_FIRSTRIDE.equalsIgnoreCase(couponCode.trim());
    }

    public static Vehicle prototypeVehicle(VehicleType type) {
        return switch (type) {
            case BIKE -> new Bike("TN-00-AA-0001", "Prototype Bike");
            case AUTO -> new Auto("TN-00-AA-0002", "Prototype Auto");
            case CAB_ECONOMY -> new CabEconomy("TN-00-AA-0003", "Prototype Sedan");
            case CAB_PREMIUM -> new CabPremium("TN-00-AA-0004", "Prototype SUV");
        };
    }
}
