package com.ridehailing.service;

import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.exception.RideHailingException;
import com.ridehailing.model.payment.Payable;
import com.ridehailing.model.payment.PaymentStatus;
import com.ridehailing.model.ride.FareReceipt;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.ride.RideStatus;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Processes payments polymorphically through Payable without ever inspecting concrete types.
 */
public final class PaymentService {

    public PaymentStatus processPayment(Ride ride,
                                        Payable payable,
                                        EarningsService earningsService,
                                        LocalDateTime at) throws RideHailingException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        Objects.requireNonNull(payable, "Payable cannot be null");
        Objects.requireNonNull(earningsService, "EarningsService cannot be null");
        Objects.requireNonNull(at, "Payment time cannot be null");

        if (ride.getStatus() == RideStatus.COMPLETED) {
            throw new InvalidRideStatusException("Completed ride " + ride.getId() + " can never be paid twice");
        }
        if (ride.getStatus() != RideStatus.IN_PROGRESS && ride.getStatus() != RideStatus.PAYMENT_PENDING) {
            throw new InvalidRideStatusException("Ride " + ride.getId() + " is not payable in status " + ride.getStatus());
        }
        FareReceipt receipt = ride.getReceipt();
        if (receipt == null) {
            throw new InvalidRideStatusException("Ride " + ride.getId() + " has no FareReceipt");
        }

        try {
            PaymentStatus result = payable.pay(receipt.getTotal());
            if (result == PaymentStatus.SUCCESS) {
                ride.complete(payable.method(), at);
                earningsService.recordPayment(ride, payable.method(), at);
            } else {
                ride.markPaymentPending(at, payable.resultMessage());
            }
            return result;
        } catch (RideHailingException ex) {
            ride.markPaymentPending(at, ex.getMessage());
            throw ex;
        }
    }
}
