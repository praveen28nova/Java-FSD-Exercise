package com.ridehailing.model.payment;

import com.ridehailing.exception.InsufficientWalletBalanceException;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.user.Customer;

import java.util.Objects;

/**
 * Wallet payment that narrows Payable.pay() checked exception to InsufficientWalletBalanceException.
 */
public final class WalletPayment implements Payable {

    private final Customer customer;
    private PaymentStatus status = PaymentStatus.NOT_ATTEMPTED;
    private String resultMessage = "Not attempted";

    public WalletPayment(Customer customer) {
        this.customer = Objects.requireNonNull(customer, "Customer cannot be null");
    }

    @Override
    public PaymentStatus pay(Money amount) throws InsufficientWalletBalanceException {
        Objects.requireNonNull(amount, "Payment amount cannot be null");
        if (status != PaymentStatus.NOT_ATTEMPTED) {
            throw new IllegalStateException("Payment object has already been used");
        }
        try {
            customer.debitWallet(amount);
            this.status = PaymentStatus.SUCCESS;
            this.resultMessage = "Debited " + amount + " from wallet (remaining balance: "
                    + customer.getWalletBalance() + ")";
            return this.status;
        } catch (InsufficientWalletBalanceException ex) {
            this.status = PaymentStatus.FAILED;
            this.resultMessage = ex.getMessage();
            throw ex;
        }
    }

    @Override
    public PaymentMethod method() {
        return PaymentMethod.WALLET;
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
