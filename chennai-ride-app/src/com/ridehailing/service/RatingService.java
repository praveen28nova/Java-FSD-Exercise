package com.ridehailing.service;

import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.ride.RideStatus;
import com.ridehailing.model.user.Captain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public final class RatingService {

    public void rateCaptain(Ride ride, int stars) throws InvalidRideStatusException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        if (ride.getStatus() != RideStatus.COMPLETED) {
            throw new InvalidRideStatusException("Only COMPLETED rides can be rated (was " + ride.getStatus() + ")");
        }
        if (ride.isCustomerRatedCaptain()) {
            throw new IllegalStateException("Customer has already rated captain for " + ride.getId());
        }
        ride.getCaptain().receiveRating(stars);
        ride.markCustomerRatedCaptain();
    }

    public void rateCustomer(Ride ride, int stars) throws InvalidRideStatusException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        if (ride.getStatus() != RideStatus.COMPLETED) {
            throw new InvalidRideStatusException("Only COMPLETED rides can be rated (was " + ride.getStatus() + ")");
        }
        if (ride.isCaptainRatedCustomer()) {
            throw new IllegalStateException("Captain has already rated customer for " + ride.getId());
        }
        ride.getRequest().getCustomer().receiveRating(stars);
        ride.markCaptainRatedCustomer();
    }

    public List<Captain> leaderboard(List<Captain> captains) {
        Objects.requireNonNull(captains, "Captains list cannot be null");
        List<Captain> sorted = new ArrayList<>(captains);
        Comparator<Captain> byRatingDescThenCountDesc = Comparator
                .comparingDouble(Captain::getAverageRating).reversed()
                .thenComparing(Comparator.comparingInt(Captain::getRatingCount).reversed())
                .thenComparing(Captain::getId);
        sorted.sort(byRatingDescThenCountDesc);
        return sorted;
    }

    public List<Captain> flaggedCaptains(List<Captain> captains) {
        Objects.requireNonNull(captains, "Captains list cannot be null");
        List<Captain> flagged = new ArrayList<>();
        for (Captain captain : captains) {
            if (captain.isFlagged()) {
                flagged.add(captain);
            }
        }
        return flagged;
    }
}
