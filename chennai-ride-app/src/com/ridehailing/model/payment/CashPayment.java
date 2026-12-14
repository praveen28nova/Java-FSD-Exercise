package com.ridehailing.model.payment;

import com.ridehailing.model.common.Money;

import java.util.Objects;

/**
 * Cash payment collected directly by the captain. Narrows throws clause to no checked exceptions.
 */
public final class CashPayment implements Payable {

    private PaymentStatus status = PaymentStatus.NOT_ATTEMPTED;
    private String resultMessage = "Not attempted";

    @Override
    public PaymentStatus pay(Money amount) {
        Objects.requireNonNull(amount, "Payment amount cannot be null");
        if (status != PaymentStatus.NOT_ATTEMPTED) {
            throw new IllegalStateException("Payment object has already been used");
        }
        this.status = PaymentStatus.SUCCESS;
        this.resultMessage = "Collected " + amount + " in cash by captain";
        return this.status;
    }

    @Override
    public PaymentMethod method() {
        return PaymentMethod.CASH;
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
