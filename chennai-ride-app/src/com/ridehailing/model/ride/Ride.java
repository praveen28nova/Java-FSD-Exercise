package com.ridehailing.model.ride;

import com.ridehailing.exception.InvalidOtpException;
import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Ride aggregate with encapsulated state machine.
 * Has NO setStatus(); every state transition enforces business invariants and logs timeline entries.
 */
public final class Ride {

    private static final AtomicInteger ID_SEQUENCE = new AtomicInteger(5001);
    private static final int MAX_OTP_ATTEMPTS = 3;
    private static final double ARRIVAL_RADIUS_METERS = 100.0;

    private final String id;
    private final RideRequest request;
    private final String otp;
    private final BigDecimal surgeMultiplier;
    private final FareEstimate fareEstimate;

    private RideStatus status;
    private Captain captain;
    private final Set<String> excludedCaptainIds = new HashSet<>();

    private Location currentOrigin;
    private Location currentDrop;
    private double accumulatedDistanceKm;
    private boolean destinationChanged;
    private boolean endedEarly;
    private boolean reachedDestination;

    private LocalDateTime assignedAt;
    private LocalDateTime estimatedArrivalAt;
    private LocalDateTime arrivedAt;
    private LocalDateTime startedAt;
    private LocalDateTime expectedDropAt;
    private LocalDateTime finishedAt;
    private LocalDateTime completedAt;
    private LocalDateTime cancelledAt;
    private long waitingMinutes;
    private int wrongOtpAttempts;

    private FareReceipt receipt;
    private PaymentMethod paidMethod;
    private CancellationReason cancellationReason;
    private CancellationReason.Party cancelledBy;
    private Money cancellationFee = Money.ZERO;

    private boolean customerRatedCaptain;
    private boolean captainRatedCustomer;

    private final List<TimelineEntry> timeline = new ArrayList<>();

    public Ride(RideRequest request, BigDecimal surgeMultiplier, FareEstimate fareEstimate, Random random) {
        this.id = "RIDE-" + ID_SEQUENCE.getAndIncrement();
        this.request = Objects.requireNonNull(request, "RideRequest cannot be null");
        this.surgeMultiplier = Objects.requireNonNull(surgeMultiplier, "Surge multiplier cannot be null");
        this.fareEstimate = Objects.requireNonNull(fareEstimate, "FareEstimate cannot be null");
        Objects.requireNonNull(random, "Random cannot be null");
        this.otp = String.valueOf(1000 + random.nextInt(9000));
        this.status = RideStatus.REQUESTED;
        this.currentOrigin = request.getPickup();
        this.currentDrop = request.getDrop();
        this.timeline.add(new TimelineEntry(
                request.getRequestedAt(),
                RideStatus.REQUESTED,
                "Ride requested " + request.getPickup().getName() + " -> " + request.getDrop().getName()
                        + " (" + request.getVehicleType().getDisplayName() + ", surge " + surgeMultiplier + "x)"
        ));
    }

    public void assignCaptain(Captain captain, LocalDateTime at, LocalDateTime eta) throws InvalidRideStatusException {
        Objects.requireNonNull(captain, "Captain cannot be null");
        Objects.requireNonNull(at, "Assigned time cannot be null");
        Objects.requireNonNull(eta, "ETA cannot be null");
        if (this.status != RideStatus.REQUESTED) {
            throw new InvalidRideStatusException("Cannot assign captain in status " + status);
        }
        if (captain.getVehicle().getType() != request.getVehicleType()) {
            throw new InvalidRideStatusException("Captain vehicle type " + captain.getVehicle().getType()
                    + " does not match requested " + request.getVehicleType());
        }
        this.captain = captain;
        this.assignedAt = at;
        this.estimatedArrivalAt = eta;
        this.status = RideStatus.CAPTAIN_ASSIGNED;
        this.timeline.add(new TimelineEntry(at, RideStatus.CAPTAIN_ASSIGNED,
                "Assigned " + captain.getName() + " (" + captain.getVehicle().getRegistrationNumber() + "), ETA " + eta.toLocalTime()));
    }

    public void excludeCaptain(Captain captain) {
        if (captain != null) {
            excludedCaptainIds.add(captain.getId());
        }
    }

    public boolean isCaptainExcluded(Captain captain) {
        return captain != null && excludedCaptainIds.contains(captain.getId());
    }

    public void releaseCaptainToMatching(LocalDateTime at, String reasonNote) throws InvalidRideStatusException {
        Objects.requireNonNull(at, "Time cannot be null");
        if (this.status != RideStatus.CAPTAIN_ASSIGNED && this.status != RideStatus.CAPTAIN_ARRIVED) {
            throw new InvalidRideStatusException("Cannot unassign captain in status " + status);
        }
        if (this.captain != null) {
            excludeCaptain(this.captain);
            this.captain = null;
        }
        this.assignedAt = null;
        this.estimatedArrivalAt = null;
        this.arrivedAt = null;
        this.status = RideStatus.REQUESTED;
        this.timeline.add(new TimelineEntry(at, RideStatus.REQUESTED, reasonNote));
    }

    public void markArrived(LocalDateTime at) throws InvalidRideStatusException {
        Objects.requireNonNull(at, "Arrival time cannot be null");
        if (this.status != RideStatus.CAPTAIN_ASSIGNED) {
            throw new InvalidRideStatusException("Cannot mark arrived from status " + status);
        }
        if (at.isBefore(this.estimatedArrivalAt)) {
            throw new InvalidRideStatusException("Captain cannot arrive before ETA " + estimatedArrivalAt);
        }
        if (!captain.getLocation().isWithinMeters(request.getPickup(), ARRIVAL_RADIUS_METERS)) {
            throw new InvalidRideStatusException("Captain is not within 100 m of pickup location");
        }
        this.arrivedAt = at;
        this.status = RideStatus.CAPTAIN_ARRIVED;
        this.timeline.add(new TimelineEntry(at, RideStatus.CAPTAIN_ARRIVED,
                "Captain arrived at " + request.getPickup().getName()));
    }

    public String revealOtpTo(Customer caller) {
        if (!request.getCustomer().equals(caller)) {
            throw new IllegalArgumentException("Only the ride's own customer may view the OTP");
        }
        return otp;
    }

    public void start(String enteredOtp, LocalDateTime at, long estimatedRideMinutes)
            throws InvalidRideStatusException, InvalidOtpException {
        Objects.requireNonNull(at, "Start time cannot be null");
        if (this.status != RideStatus.CAPTAIN_ARRIVED) {
            throw new InvalidRideStatusException("Cannot start ride from status " + status);
        }
        if (!this.otp.equals(enteredOtp)) {
            this.wrongOtpAttempts++;
            int attemptsLeft = MAX_OTP_ATTEMPTS - this.wrongOtpAttempts;
            if (attemptsLeft <= 0) {
                cancelInternal(CancellationReason.OTP_FAILED, CancellationReason.Party.SYSTEM, Money.ZERO, at);
                throw new InvalidOtpException("Wrong OTP entered 3 times; ride auto-cancelled with no fee", 0);
            }
            this.timeline.add(new TimelineEntry(at, this.status,
                    "Wrong OTP entered (attempts left: " + attemptsLeft + ")"));
            throw new InvalidOtpException("Invalid OTP. Attempts left: " + attemptsLeft, attemptsLeft);
        }
        this.startedAt = at;
        this.waitingMinutes = Math.max(0L, Duration.between(this.arrivedAt, at).toMinutes());
        this.expectedDropAt = at.plusMinutes(Math.max(1L, estimatedRideMinutes));
        this.status = RideStatus.IN_PROGRESS;
        this.timeline.add(new TimelineEntry(at, RideStatus.IN_PROGRESS,
                "OTP verified; trip started (waiting " + waitingMinutes + " min)"));
    }

    public void changeDestination(Location newDrop, Location currentPosition, LocalDateTime at, long remainingMinutes)
            throws InvalidRideStatusException {
        Objects.requireNonNull(newDrop, "New drop cannot be null");
        Objects.requireNonNull(currentPosition, "Current position cannot be null");
        Objects.requireNonNull(at, "Time cannot be null");
        if (this.status != RideStatus.IN_PROGRESS) {
            throw new InvalidRideStatusException("Can only change destination while IN_PROGRESS (was " + status + ")");
        }
        if (this.destinationChanged) {
            throw new InvalidRideStatusException("Destination can only be changed once per ride");
        }
        this.accumulatedDistanceKm += this.currentOrigin.distanceTo(currentPosition);
        this.currentOrigin = currentPosition;
        this.currentDrop = newDrop;
        this.destinationChanged = true;
        this.expectedDropAt = at.plusMinutes(Math.max(1L, remainingMinutes));
        this.timeline.add(new TimelineEntry(at, RideStatus.IN_PROGRESS,
                "Destination changed at " + currentPosition.getName() + " -> " + newDrop.getName()));
    }

    public void endEarly(Location currentPosition, LocalDateTime at) throws InvalidRideStatusException {
        Objects.requireNonNull(currentPosition, "Current position cannot be null");
        Objects.requireNonNull(at, "Time cannot be null");
        if (this.status != RideStatus.IN_PROGRESS) {
            throw new InvalidRideStatusException("Can only end trip early while IN_PROGRESS (was " + status + ")");
        }
        if (this.reachedDestination) {
            throw new InvalidRideStatusException("Trip has already reached destination");
        }
        this.accumulatedDistanceKm += this.currentOrigin.distanceTo(currentPosition);
        this.currentOrigin = currentPosition;
        this.currentDrop = currentPosition;
        this.endedEarly = true;
        this.reachedDestination = true;
        this.finishedAt = at;
        this.expectedDropAt = at;
        this.timeline.add(new TimelineEntry(at, RideStatus.IN_PROGRESS,
                "Trip ended early at " + currentPosition.getName()));
    }

    public void reachDestination(LocalDateTime at) throws InvalidRideStatusException {
        Objects.requireNonNull(at, "Drop time cannot be null");
        if (this.status != RideStatus.IN_PROGRESS) {
            throw new InvalidRideStatusException("Can only reach destination while IN_PROGRESS (was " + status + ")");
        }
        if (this.reachedDestination) {
            throw new InvalidRideStatusException("Trip already reached destination");
        }
        if (at.isBefore(this.expectedDropAt)) {
            throw new InvalidRideStatusException("Cannot reach destination before expected drop time " + expectedDropAt);
        }
        this.accumulatedDistanceKm += this.currentOrigin.distanceTo(this.currentDrop);
        this.currentOrigin = this.currentDrop;
        this.reachedDestination = true;
        this.finishedAt = at;
        this.timeline.add(new TimelineEntry(at, RideStatus.IN_PROGRESS,
                "Reached destination " + this.currentDrop.getName()));
    }

    public void attachReceipt(FareReceipt receipt) throws InvalidRideStatusException {
        Objects.requireNonNull(receipt, "Receipt cannot be null");
        if (this.status != RideStatus.IN_PROGRESS && this.status != RideStatus.PAYMENT_PENDING) {
            throw new InvalidRideStatusException("Cannot attach receipt in status " + status);
        }
        this.receipt = receipt;
    }

    public void markPaymentPending(LocalDateTime at, String reason) throws InvalidRideStatusException {
        Objects.requireNonNull(at, "Time cannot be null");
        if (this.status != RideStatus.IN_PROGRESS && this.status != RideStatus.PAYMENT_PENDING) {
            throw new InvalidRideStatusException("Cannot mark payment pending from status " + status);
        }
        this.status = RideStatus.PAYMENT_PENDING;
        this.timeline.add(new TimelineEntry(at, RideStatus.PAYMENT_PENDING, reason));
    }

    public void complete(PaymentMethod method, LocalDateTime at) throws InvalidRideStatusException {
        Objects.requireNonNull(method, "Payment method cannot be null");
        Objects.requireNonNull(at, "Completion time cannot be null");
        if (this.status == RideStatus.COMPLETED) {
            throw new InvalidRideStatusException("Completed ride can never be paid twice");
        }
        if (this.status != RideStatus.IN_PROGRESS && this.status != RideStatus.PAYMENT_PENDING) {
            throw new InvalidRideStatusException("Cannot complete ride from status " + status);
        }
        if (this.receipt == null) {
            throw new InvalidRideStatusException("Cannot complete ride without a FareReceipt");
        }
        this.paidMethod = method;
        this.completedAt = at;
        this.status = RideStatus.COMPLETED;
        this.timeline.add(new TimelineEntry(at, RideStatus.COMPLETED,
                "Paid " + receipt.getTotal() + " via " + method));
    }

    public void cancel(CancellationReason reason, CancellationReason.Party party, Money fee, LocalDateTime at)
            throws InvalidRideStatusException {
        Objects.requireNonNull(reason, "Reason cannot be null");
        Objects.requireNonNull(party, "Party cannot be null");
        Objects.requireNonNull(fee, "Fee cannot be null");
        Objects.requireNonNull(at, "Cancel time cannot be null");
        if (!this.status.canBeCancelled()) {
            throw new InvalidRideStatusException("Cannot cancel ride in status " + status);
        }
        if (!reason.isAllowedFor(party)) {
            throw new IllegalArgumentException("Reason " + reason + " cannot be used by " + party);
        }
        cancelInternal(reason, party, fee, at);
    }

    private void cancelInternal(CancellationReason reason, CancellationReason.Party party, Money fee, LocalDateTime at) {
        this.status = RideStatus.CANCELLED;
        this.cancellationReason = reason;
        this.cancelledBy = party;
        this.cancellationFee = fee;
        this.cancelledAt = at;
        this.timeline.add(new TimelineEntry(at, RideStatus.CANCELLED,
                "Cancelled by " + party + " (" + reason.getDescription() + ", fee " + fee + ")"));
    }

    public void markCustomerRatedCaptain() {
        this.customerRatedCaptain = true;
    }

    public void markCaptainRatedCustomer() {
        this.captainRatedCustomer = true;
    }

    public double actualDistanceKm() {
        if (reachedDestination) {
            return accumulatedDistanceKm;
        }
        return accumulatedDistanceKm + currentOrigin.distanceTo(currentDrop);
    }

    public long actualMinutes() {
        if (startedAt == null || finishedAt == null) {
            return 0L;
        }
        return Math.max(1L, Duration.between(startedAt, finishedAt).toMinutes());
    }

    public String timelineAsText() {
        StringBuilder sb = new StringBuilder();
        for (TimelineEntry entry : timeline) {
            sb.append("  ").append(entry).append("\n");
        }
        return sb.toString().stripTrailing();
    }

    public String getId() {
        return id;
    }

    public RideRequest getRequest() {
        return request;
    }

    public BigDecimal getSurgeMultiplier() {
        return surgeMultiplier;
    }

    public FareEstimate getFareEstimate() {
        return fareEstimate;
    }

    public RideStatus getStatus() {
        return status;
    }

    public Captain getCaptain() {
        return captain;
    }

    public Location getCurrentDrop() {
        return currentDrop;
    }

    public boolean isDestinationChanged() {
        return destinationChanged;
    }

    public boolean isEndedEarly() {
        return endedEarly;
    }

    public boolean isReachedDestination() {
        return reachedDestination;
    }

    public LocalDateTime getAssignedAt() {
        return assignedAt;
    }

    public LocalDateTime getEstimatedArrivalAt() {
        return estimatedArrivalAt;
    }

    public LocalDateTime getArrivedAt() {
        return arrivedAt;
    }

    public LocalDateTime getStartedAt() {
        return startedAt;
    }

    public LocalDateTime getExpectedDropAt() {
        return expectedDropAt;
    }

    public LocalDateTime getFinishedAt() {
        return finishedAt;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public LocalDateTime getCancelledAt() {
        return cancelledAt;
    }

    public long getWaitingMinutes() {
        return waitingMinutes;
    }

    public int getWrongOtpAttempts() {
        return wrongOtpAttempts;
    }

    public FareReceipt getReceipt() {
        return receipt;
    }

    public PaymentMethod getPaidMethod() {
        return paidMethod;
    }

    public CancellationReason getCancellationReason() {
        return cancellationReason;
    }

    public CancellationReason.Party getCancelledBy() {
        return cancelledBy;
    }

    public Money getCancellationFee() {
        return cancellationFee;
    }

    public boolean isCustomerRatedCaptain() {
        return customerRatedCaptain;
    }

    public boolean isCaptainRatedCustomer() {
        return captainRatedCustomer;
    }

    public List<TimelineEntry> getTimeline() {
        return Collections.unmodifiableList(timeline);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Ride other)) return false;
        return id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return id + " [" + status.getLabel() + "] " + request.getPickup().getName() + " -> " + currentDrop.getName();
    }
}
