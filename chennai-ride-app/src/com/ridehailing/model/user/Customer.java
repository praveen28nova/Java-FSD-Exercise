package com.ridehailing.model.user;

import com.ridehailing.exception.InsufficientWalletBalanceException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.ride.OutstandingFee;
import com.ridehailing.model.ride.Ride;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Customer user with wallet, ride history, outstanding fees, and used coupon tracking.
 */
public final class Customer extends User {

    private static final AtomicInteger ID_SEQUENCE = new AtomicInteger(1001);
    private static final Money MAX_TOP_UP = Money.of(10_000);

    private final String upiId;
    private Money walletBalance;
    private final List<Ride> rideHistory = new ArrayList<>();
    private final List<OutstandingFee> outstandingFees = new ArrayList<>();
    private final Set<String> usedCoupons = new HashSet<>();

    public Customer(String name, String phone, Location location, String upiId) {
        this(name, phone, location, upiId, Money.ZERO);
    }

    public Customer(String name, String phone, Location location, String upiId, Money initialWalletBalance) {
        super("CUS-" + ID_SEQUENCE.getAndIncrement(), name, phone, location);
        if (upiId == null || !upiId.contains("@")) {
            throw new IllegalArgumentException("UPI ID must contain '@': " + upiId);
        }
        this.upiId = upiId.trim();
        this.walletBalance = Objects.requireNonNull(initialWalletBalance, "Initial wallet balance cannot be null");
    }

    @Override
    public String getRole() {
        return "Customer";
    }

    public void updateLocation(Location newLocation) {
        moveTo(newLocation);
    }

    public String getUpiId() {
        return upiId;
    }

    public Money getWalletBalance() {
        return walletBalance;
    }

    public void topUpWallet(Money amount) {
        Objects.requireNonNull(amount, "Top-up amount cannot be null");
        if (amount.isZero()) {
            throw new IllegalArgumentException("Top-up amount must be positive");
        }
        if (amount.isGreaterThan(MAX_TOP_UP)) {
            throw new IllegalArgumentException("Top-up amount cannot exceed " + MAX_TOP_UP);
        }
        this.walletBalance = this.walletBalance.plus(amount);
    }

    public void debitWallet(Money amount) throws InsufficientWalletBalanceException {
        Objects.requireNonNull(amount, "Debit amount cannot be null");
        if (this.walletBalance.isLessThan(amount)) {
            throw new InsufficientWalletBalanceException(this.walletBalance, amount);
        }
        this.walletBalance = this.walletBalance.minus(amount);
    }

    public void addRideToHistory(Ride ride) {
        Objects.requireNonNull(ride, "Ride cannot be null");
        if (!rideHistory.contains(ride)) {
            rideHistory.add(ride);
        }
    }

    public List<Ride> getRideHistory() {
        return Collections.unmodifiableList(rideHistory);
    }

    public void addOutstandingFee(OutstandingFee fee) {
        Objects.requireNonNull(fee, "Outstanding fee cannot be null");
        outstandingFees.add(fee);
    }

    public List<OutstandingFee> getOutstandingFees() {
        return Collections.unmodifiableList(outstandingFees);
    }

    public Money getTotalOutstandingFees() {
        Money sum = Money.ZERO;
        for (OutstandingFee fee : outstandingFees) {
            sum = sum.plus(fee.getAmount());
        }
        return sum;
    }

    public List<OutstandingFee> clearAndReturnOutstandingFees() {
        List<OutstandingFee> copy = List.copyOf(outstandingFees);
        outstandingFees.clear();
        return copy;
    }

    public boolean hasUsedCoupon(String couponCode) {
        if (couponCode == null) {
            return false;
        }
        return usedCoupons.contains(couponCode.trim().toUpperCase(Locale.ROOT));
    }

    public void markCouponUsed(String couponCode) {
        if (couponCode == null || couponCode.isBlank()) {
            throw new IllegalArgumentException("Coupon code cannot be blank");
        }
        usedCoupons.add(couponCode.trim().toUpperCase(Locale.ROOT));
    }

    public Set<String> getUsedCoupons() {
        return Collections.unmodifiableSet(usedCoupons);
    }
}
