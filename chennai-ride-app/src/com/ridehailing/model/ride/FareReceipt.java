package com.ridehailing.model.ride;

import com.ridehailing.model.common.Money;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/**
 * Immutable itemised receipt that calculates tripFare, subtotal, GST, and total from its line items.
 */
public final class FareReceipt {

    public static final int GST_PERCENT = 5;

    private final Money baseFare;
    private final Money distanceFare;
    private final Money timeFare;
    private final Money fareBeforeSurge;
    private final Money waitingCharge;
    private final BigDecimal surgeMultiplier;
    private final Money surgeCharge;
    private final Money nightCharge;
    private final Money tripFare;
    private final String couponCode;
    private final Money couponDiscount;
    private final List<OutstandingFee> previousFees;
    private final Money previousFeesTotal;
    private final Money subtotal;
    private final Money gst;
    private final Money total;

    public FareReceipt(Money baseFare,
                       Money distanceFare,
                       Money timeFare,
                       Money fareBeforeSurge,
                       Money waitingCharge,
                       BigDecimal surgeMultiplier,
                       Money surgeCharge,
                       Money nightCharge,
                       String couponCode,
                       Money couponDiscount,
                       List<OutstandingFee> previousFees) {
        this.baseFare = Objects.requireNonNull(baseFare, "Base fare cannot be null");
        this.distanceFare = Objects.requireNonNull(distanceFare, "Distance fare cannot be null");
        this.timeFare = Objects.requireNonNull(timeFare, "Time fare cannot be null");
        this.fareBeforeSurge = Objects.requireNonNull(fareBeforeSurge, "Fare before surge cannot be null");
        this.waitingCharge = Objects.requireNonNull(waitingCharge, "Waiting charge cannot be null");
        this.surgeMultiplier = Objects.requireNonNull(surgeMultiplier, "Surge multiplier cannot be null");
        this.surgeCharge = Objects.requireNonNull(surgeCharge, "Surge charge cannot be null");
        this.nightCharge = Objects.requireNonNull(nightCharge, "Night charge cannot be null");
        this.couponCode = couponCode;
        this.couponDiscount = Objects.requireNonNull(couponDiscount, "Coupon discount cannot be null");
        this.previousFees = previousFees == null ? List.of() : List.copyOf(previousFees);

        this.tripFare = fareBeforeSurge.plus(waitingCharge).plus(surgeCharge).plus(nightCharge);
        if (this.couponDiscount.isGreaterThan(this.tripFare)) {
            throw new IllegalArgumentException("Coupon discount cannot exceed trip fare");
        }
        Money feeSum = Money.ZERO;
        for (OutstandingFee fee : this.previousFees) {
            feeSum = feeSum.plus(fee.getAmount());
        }
        this.previousFeesTotal = feeSum;
        this.subtotal = this.tripFare.minus(this.couponDiscount).plus(this.previousFeesTotal);
        this.gst = this.subtotal.percent(GST_PERCENT);
        this.total = this.subtotal.plus(this.gst);
    }

    public Money getBaseFare() {
        return baseFare;
    }

    public Money getDistanceFare() {
        return distanceFare;
    }

    public Money getTimeFare() {
        return timeFare;
    }

    public Money getFareBeforeSurge() {
        return fareBeforeSurge;
    }

    public Money getWaitingCharge() {
        return waitingCharge;
    }

    public BigDecimal getSurgeMultiplier() {
        return surgeMultiplier;
    }

    public Money getSurgeCharge() {
        return surgeCharge;
    }

    public Money getNightCharge() {
        return nightCharge;
    }

    public Money getTripFare() {
        return tripFare;
    }

    public String getCouponCode() {
        return couponCode;
    }

    public Money getCouponDiscount() {
        return couponDiscount;
    }

    public List<OutstandingFee> getPreviousFees() {
        return previousFees;
    }

    public Money getPreviousFeesTotal() {
        return previousFeesTotal;
    }

    public Money getSubtotal() {
        return subtotal;
    }

    public Money getGst() {
        return gst;
    }

    public Money getTotal() {
        return total;
    }

    public Money getNetRideAmount() {
        return tripFare.minus(couponDiscount);
    }

    public String formatText() {
        StringBuilder sb = new StringBuilder();
        sb.append("  Base + Distance + Time : ").append(fareBeforeSurge);
        sb.append(" (base ").append(baseFare).append(", dist ").append(distanceFare).append(", time ").append(timeFare).append(")\n");
        if (!waitingCharge.isZero()) {
            sb.append("  Waiting Charge         : ").append(waitingCharge).append("\n");
        }
        if (!surgeCharge.isZero()) {
            sb.append("  Surge (").append(surgeMultiplier).append("x)          : ").append(surgeCharge).append("\n");
        }
        if (!nightCharge.isZero()) {
            sb.append("  Night Charge (20%)     : ").append(nightCharge).append("\n");
        }
        sb.append("  Trip Fare              : ").append(tripFare).append("\n");
        if (!couponDiscount.isZero()) {
            sb.append("  Coupon (").append(couponCode).append(")     : -").append(couponDiscount).append("\n");
        }
        if (!previousFeesTotal.isZero()) {
            sb.append("  Previous Fees          : ").append(previousFeesTotal).append("\n");
        }
        sb.append("  Subtotal               : ").append(subtotal).append("\n");
        sb.append("  GST (5%)               : ").append(gst).append("\n");
        sb.append("  Total                  : ").append(total);
        return sb.toString();
    }
}
