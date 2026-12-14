package com.ridehailing.model.user;

import com.ridehailing.exception.CaptainBusyException;
import com.ridehailing.exception.CaptainNotEligibleException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.vehicle.Vehicle;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Captain (driver) entity demonstrating composition (final Vehicle) and overloaded constructors with this(...).
 */
public final class Captain extends User {

    private static final AtomicInteger ID_SEQUENCE = new AtomicInteger(2001);
    private static final double DEFAULT_MAX_TRIP_KM = 60.0;
    private static final Money CASH_DUES_LIMIT = Money.of(500);

    private final Vehicle vehicle;
    private CaptainStatus status;
    private final double maxPreferredTripKm;
    private Money duesOwed;
    private int offersReceived;
    private int offersAccepted;
    private LocalDateTime freeSince;
    private String activeRideId;

    public Captain(String name, String phone, Location location, Vehicle vehicle) {
        this(name, phone, location, vehicle, DEFAULT_MAX_TRIP_KM);
    }

    public Captain(String name, String phone, Location location, Vehicle vehicle, double maxPreferredTripKm) {
        this(name, phone, location, vehicle, maxPreferredTripKm, 0, 0, Money.ZERO);
    }

    public Captain(String name,
                   String phone,
                   Location location,
                   Vehicle vehicle,
                   double maxPreferredTripKm,
                   int pastRatingCount,
                   int pastRatingTotal,
                   Money openingDues) {
        super("CAP-" + ID_SEQUENCE.getAndIncrement(), name, phone, location, pastRatingCount, pastRatingTotal);
        if (maxPreferredTripKm <= 0.0) {
            throw new IllegalArgumentException("Max preferred trip km must be positive: " + maxPreferredTripKm);
        }
        this.vehicle = Objects.requireNonNull(vehicle, "Captain must have a vehicle");
        this.maxPreferredTripKm = maxPreferredTripKm;
        this.duesOwed = Objects.requireNonNull(openingDues, "Opening dues cannot be null");
        this.status = CaptainStatus.KYC_PENDING;
    }

    @Override
    public String getRole() {
        return "Captain";
    }

    public void verifyKyc() {
        if (status != CaptainStatus.KYC_PENDING) {
            throw new IllegalStateException("KYC can only be verified when status is KYC_PENDING (was " + status + ")");
        }
        this.status = CaptainStatus.OFFLINE;
    }

    public void goOnline(Location location, LocalDateTime time) throws CaptainNotEligibleException {
        Objects.requireNonNull(location, "Location cannot be null");
        Objects.requireNonNull(time, "Time cannot be null");
        if (status != CaptainStatus.OFFLINE) {
            throw new CaptainNotEligibleException(
                    getName() + " cannot go online from status " + status + " (KYC must be verified and captain offline)");
        }
        moveTo(location);
        if (this.freeSince == null || time.isAfter(this.freeSince)) {
            this.freeSince = time;
        }
        this.status = CaptainStatus.AVAILABLE;
    }

    public void goOffline() throws CaptainBusyException {
        if (status == CaptainStatus.ON_RIDE) {
            throw new CaptainBusyException(getName() + " is currently on a ride and cannot go offline");
        }
        if (status == CaptainStatus.KYC_PENDING) {
            throw new IllegalStateException("Captain has not completed KYC yet");
        }
        this.status = CaptainStatus.OFFLINE;
    }

    public void recordOfferReceived() {
        this.offersReceived++;
    }

    public void acceptRide(String rideId, LocalDateTime time) throws CaptainBusyException {
        Objects.requireNonNull(rideId, "Ride id cannot be null");
        Objects.requireNonNull(time, "Time cannot be null");
        if (status != CaptainStatus.AVAILABLE) {
            throw new CaptainBusyException(getName() + " is not available to accept ride " + rideId + " (status: " + status + ")");
        }
        this.offersAccepted++;
        this.activeRideId = rideId;
        this.status = CaptainStatus.ON_RIDE;
    }

    public void reachPickup(Location pickup) {
        if (status != CaptainStatus.ON_RIDE) {
            throw new IllegalStateException("Captain can only reach pickup when ON_RIDE (was " + status + ")");
        }
        moveTo(pickup);
    }

    public void finishRide(Location drop, LocalDateTime time) {
        Objects.requireNonNull(drop, "Drop location cannot be null");
        Objects.requireNonNull(time, "Time cannot be null");
        if (status != CaptainStatus.ON_RIDE) {
            throw new IllegalStateException("Captain can only finish ride when ON_RIDE (was " + status + ")");
        }
        moveTo(drop);
        this.freeSince = time;
        this.activeRideId = null;
        this.status = CaptainStatus.AVAILABLE;
    }

    public void releaseFromCancelledRide(Location currentLocation, LocalDateTime time) {
        Objects.requireNonNull(currentLocation, "Location cannot be null");
        Objects.requireNonNull(time, "Time cannot be null");
        if (status != CaptainStatus.ON_RIDE) {
            throw new IllegalStateException("Captain is not ON_RIDE");
        }
        moveTo(currentLocation);
        this.freeSince = time;
        this.activeRideId = null;
        this.status = CaptainStatus.AVAILABLE;
    }

    public void addDues(Money amount) {
        Objects.requireNonNull(amount, "Dues amount cannot be null");
        this.duesOwed = this.duesOwed.plus(amount);
    }

    public Money settleDues() {
        Money settled = this.duesOwed;
        this.duesOwed = Money.ZERO;
        return settled;
    }

    public boolean isBlockedForCash() {
        return duesOwed.isGreaterThan(CASH_DUES_LIMIT);
    }

    public boolean isFlagged() {
        return getRatingCount() >= 5 && getAverageRating() < 4.0;
    }

    public double getAcceptanceRate() {
        return offersReceived == 0 ? 0.0 : (offersAccepted * 100.0) / offersReceived;
    }

    public boolean isFreeAt(LocalDateTime time) {
        Objects.requireNonNull(time, "Time cannot be null");
        return freeSince == null || !time.isBefore(freeSince);
    }

    public Vehicle getVehicle() {
        return vehicle;
    }

    public CaptainStatus getStatus() {
        return status;
    }

    public double getMaxPreferredTripKm() {
        return maxPreferredTripKm;
    }

    public Money getDuesOwed() {
        return duesOwed;
    }

    public int getOffersReceived() {
        return offersReceived;
    }

    public int getOffersAccepted() {
        return offersAccepted;
    }

    public LocalDateTime getFreeSince() {
        return freeSince;
    }

    public String getActiveRideId() {
        return activeRideId;
    }
}
