package com.ridehailing.service;

import com.ridehailing.exception.CaptainBusyException;
import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.exception.NoCaptainAvailableException;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.common.ServiceArea;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.ride.CancellationReason;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.ride.RideRequest;
import com.ridehailing.model.user.Captain;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Matches eligible captains nearest-first and handles up to 3 rejections before failing.
 */
public final class MatchingService {

    public static final double MATCH_RADIUS_KM = 7.5;
    public static final int MAX_REJECTIONS = 3;

    public String ineligibilityReason(Captain captain, RideRequest request, LocalDateTime now) {
        return ineligibilityReason(captain, request, null, now);
    }

    public String ineligibilityReason(Captain captain, RideRequest request, Ride ride, LocalDateTime now) {
        Objects.requireNonNull(captain, "Captain cannot be null");
        Objects.requireNonNull(request, "RideRequest cannot be null");
        Objects.requireNonNull(now, "Time cannot be null");

        if (!captain.getStatus().canReceiveOffers()) {
            return switch (captain.getStatus()) {
                case KYC_PENDING -> "KYC pending";
                case OFFLINE -> "offline";
                case ON_RIDE -> "on another ride";
                case AVAILABLE -> null;
            };
        }
        if (!captain.isFreeAt(now)) {
            return "busy until " + captain.getFreeSince().toLocalTime();
        }
        if (captain.getVehicle().getType() != request.getVehicleType()) {
            return "drives " + captain.getVehicle().getType().getDisplayName()
                    + " (needs " + request.getVehicleType().getDisplayName() + ")";
        }
        double distanceKm = captain.getLocation().distanceTo(request.getPickup());
        if (distanceKm > MATCH_RADIUS_KM) {
            return String.format("too far (%.1f km at %s)", distanceKm, captain.getLocation().getName());
        }
        if (request.getPaymentMethod() == PaymentMethod.CASH && captain.isBlockedForCash()) {
            return "blocked for cash rides (owes " + captain.getDuesOwed() + ")";
        }
        if (ride != null && ride.isCaptainExcluded(captain)) {
            return "already rejected or cancelled this ride";
        }
        return null;
    }

    public List<String> dispatch(Ride ride, List<Captain> allCaptains, LocalDateTime now)
            throws NoCaptainAvailableException, InvalidRideStatusException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        Objects.requireNonNull(allCaptains, "Captains list cannot be null");
        Objects.requireNonNull(now, "Time cannot be null");

        RideRequest request = ride.getRequest();
        List<Captain> candidates = new ArrayList<>();
        List<String> offerLog = new ArrayList<>();

        for (Captain captain : allCaptains) {
            String reason = ineligibilityReason(captain, request, ride, now);
            if (reason == null) {
                candidates.add(captain);
            } else if (captain.getVehicle().getType() == request.getVehicleType()) {
                offerLog.add("Skipped " + captain.getName() + " (" + captain.getId() + "): " + reason);
            }
        }

        candidates.sort(Comparator
                .comparingDouble((Captain c) -> c.getLocation().distanceTo(request.getPickup()))
                .thenComparing(Captain::getId));

        double tripDistanceKm = request.getPickup().distanceTo(request.getDrop());
        int rejections = 0;

        for (Captain candidate : candidates) {
            if (rejections >= MAX_REJECTIONS) {
                break;
            }
            candidate.recordOfferReceived();
            double pickupDist = candidate.getLocation().distanceTo(request.getPickup());

            if (tripDistanceKm > candidate.getMaxPreferredTripKm()) {
                rejections++;
                ride.excludeCaptain(candidate);
                offerLog.add(String.format("Offered %s (%s, %.2f km away) -> REJECTED (trip %.1f km > preferred max %.1f km)",
                        candidate.getName(), candidate.getId(), pickupDist,
                        tripDistanceKm, candidate.getMaxPreferredTripKm()));
                continue;
            }

            try {
                candidate.acceptRide(ride.getId(), now);
            } catch (CaptainBusyException ex) {
                offerLog.add("Offered " + candidate.getName() + " -> unavailable (" + ex.getMessage() + ")");
                continue;
            }

            boolean peak = ServiceArea.isPeakHour(now);
            boolean congested = ServiceArea.isCongestedZone(candidate.getLocation())
                    || ServiceArea.isCongestedZone(request.getPickup());
            long etaMinutes = candidate.getVehicle().travelMinutes(pickupDist, peak, congested);
            LocalDateTime eta = now.plusMinutes(etaMinutes);
            ride.assignCaptain(candidate, now, eta);
            offerLog.add(String.format("Offered %s (%s, %.2f km away) -> ACCEPTED (ETA %d min at %s)",
                    candidate.getName(), candidate.getId(), pickupDist, etaMinutes, eta.toLocalTime()));
            return offerLog;
        }

        ride.cancel(CancellationReason.NO_CAPTAIN_AVAILABLE, CancellationReason.Party.SYSTEM, Money.ZERO, now);
        throw new NoCaptainAvailableException("No eligible captain accepted " + ride.getId()
                + " (rejections: " + rejections + ")");
    }
}
