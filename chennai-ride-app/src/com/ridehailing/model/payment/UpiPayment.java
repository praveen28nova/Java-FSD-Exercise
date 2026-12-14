package com.ridehailing.model.payment;

import com.ridehailing.model.common.Money;

import java.util.Objects;
import java.util.Random;

/**
 * UPI payment using a seeded Random for 12-digit transaction references.
 * Fails cleanly during a bank outage window; narrows throws clause to no checked exceptions.
 */
public final class UpiPayment implements Payable {

    private final String upiId;
    private final Random random;
    private final boolean bankOutage;
    private PaymentStatus status = PaymentStatus.NOT_ATTEMPTED;
    private String resultMessage = "Not attempted";
    private String referenceId;

    public UpiPayment(String upiId, Random random, boolean bankOutage) {
        if (upiId == null || !upiId.contains("@")) {
            throw new IllegalArgumentException("Invalid UPI ID: " + upiId);
        }
        this.upiId = upiId.trim();
        this.random = Objects.requireNonNull(random, "Random cannot be null");
        this.bankOutage = bankOutage;
    }

    @Override
    public PaymentStatus pay(Money amount) {
        Objects.requireNonNull(amount, "Payment amount cannot be null");
        if (status != PaymentStatus.NOT_ATTEMPTED) {
            throw new IllegalStateException("Payment object has already been used");
        }
        if (bankOutage) {
            this.status = PaymentStatus.FAILED;
            this.resultMessage = "UPI payment of " + amount + " failed: bank server in outage window for " + upiId;
            return this.status;
        }
        long twelveDigits = 100_000_000_000L + (Math.abs(random.nextLong()) % 900_000_000_000L);
        this.referenceId = String.valueOf(twelveDigits);
        this.status = PaymentStatus.SUCCESS;
        this.resultMessage = "UPI payment of " + amount + " succeeded (UPI Ref: " + referenceId + ")";
        return this.status;
    }

    public String getReferenceId() {
        return referenceId;
    }

    @Override
    public PaymentMethod method() {
        return PaymentMethod.UPI;
    }

    @Override
    public PaymentStatus status() {
        return status;
    }

    @Override
    public String resultMessage() {
        return resultMessage;
    }
}
