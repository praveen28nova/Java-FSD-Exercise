package com.ridehailing.model.ride;

import com.ridehailing.model.common.Money;
import com.ridehailing.model.user.Captain;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Unpaid cancellation or no-show fee carried forward to the customer's next paid ride.
 */
public final class OutstandingFee {

    private final String rideId;
    private final Captain affectedCaptain;
    private final Money amount;
    private final CancellationReason reason;
    private final LocalDateTime incurredAt;

    public OutstandingFee(String rideId,
                          Captain affectedCaptain,
                          Money amount,
                          CancellationReason reason,
                          LocalDateTime incurredAt) {
        this.rideId = Objects.requireNonNull(rideId, "Ride id cannot be null");
        this.affectedCaptain = affectedCaptain;
        this.amount = Objects.requireNonNull(amount, "Fee amount cannot be null");
        this.reason = Objects.requireNonNull(reason, "Reason cannot be null");
        this.incurredAt = Objects.requireNonNull(incurredAt, "Incurred time cannot be null");
    }

    public String getRideId() {
        return rideId;
    }

    public Captain getAffectedCaptain() {
        return affectedCaptain;
    }

    public Money getAmount() {
        return amount;
    }

    public CancellationReason getReason() {
        return reason;
    }

    public LocalDateTime getIncurredAt() {
        return incurredAt;
    }

    @Override
    public String toString() {
        return reason.name() + " from " + rideId + " (" + amount + ")";
    }
}
