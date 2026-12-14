package com.ridehailing.service;

import com.ridehailing.model.common.Money;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.ride.FareReceipt;
import com.ridehailing.model.ride.OutstandingFee;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.user.Captain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Tracks per-captain per-day earnings and platform-wide double-entry balance checks.
 */
public final class EarningsService {

    public static final int COMMISSION_PERCENT = 20;

    public static final class DayEarnings {
        private final String captainId;
        private final String captainName;
        private final LocalDate date;
        private int ridesCompleted;
        private Money captainEarnings = Money.ZERO;
        private Money platformCommission = Money.ZERO;
        private Money cashCollected = Money.ZERO;
        private Money digitalCollected = Money.ZERO;

        public DayEarnings(String captainId, String captainName, LocalDate date) {
            this.captainId = captainId;
            this.captainName = captainName;
            this.date = date;
        }

        void addRideShare(Money captainShare, Money commission, Money totalCollected, PaymentMethod method) {
            this.ridesCompleted++;
            this.captainEarnings = this.captainEarnings.plus(captainShare);
            this.platformCommission = this.platformCommission.plus(commission);
            if (method == PaymentMethod.CASH) {
                this.cashCollected = this.cashCollected.plus(totalCollected);
            } else {
                this.digitalCollected = this.digitalCollected.plus(totalCollected);
            }
        }

        void addFeeShare(Money captainShare, Money commission) {
            this.captainEarnings = this.captainEarnings.plus(captainShare);
            this.platformCommission = this.platformCommission.plus(commission);
        }

        public String getCaptainId() {
            return captainId;
        }

        public String getCaptainName() {
            return captainName;
        }

        public LocalDate getDate() {
            return date;
        }

        public int getRidesCompleted() {
            return ridesCompleted;
        }

        public Money getCaptainEarnings() {
            return captainEarnings;
        }

        public Money getPlatformCommission() {
            return platformCommission;
        }

        public Money getCashCollected() {
            return cashCollected;
        }

        public Money getDigitalCollected() {
            return digitalCollected;
        }
    }

    private final Map<String, DayEarnings> perCaptainDay = new LinkedHashMap<>();
    private Money totalPaidByCustomers = Money.ZERO;
    private Money totalCaptainEarnings = Money.ZERO;
    private Money totalPlatformCommission = Money.ZERO;
    private Money totalGstCollected = Money.ZERO;
    private Money totalCashCollected = Money.ZERO;
    private Money totalDigitalCollected = Money.ZERO;

    public void recordPayment(Ride ride, PaymentMethod method, LocalDateTime paidAt) {
        Objects.requireNonNull(ride, "Ride cannot be null");
        Objects.requireNonNull(method, "Payment method cannot be null");
        Objects.requireNonNull(paidAt, "Payment time cannot be null");

        FareReceipt receipt = Objects.requireNonNull(ride.getReceipt(), "Ride must have a FareReceipt");
        Captain rideCaptain = Objects.requireNonNull(ride.getCaptain(), "Ride must have an assigned captain");
        LocalDate date = paidAt.toLocalDate();

        Money netRide = receipt.getNetRideAmount();
        Money rideCommission = netRide.percent(COMMISSION_PERCENT);
        Money rideCaptainShare = netRide.minus(rideCommission);

        DayEarnings rideCaptainRecord = getOrCreate(rideCaptain, date);
        rideCaptainRecord.addRideShare(rideCaptainShare, rideCommission, receipt.getTotal(), method);

        totalCaptainEarnings = totalCaptainEarnings.plus(rideCaptainShare);
        totalPlatformCommission = totalPlatformCommission.plus(rideCommission);

        for (OutstandingFee fee : receipt.getPreviousFees()) {
            Money feeCommission = fee.getAmount().percent(COMMISSION_PERCENT);
            Money feeCaptainShare = fee.getAmount().minus(feeCommission);
            Captain affected = fee.getAffectedCaptain() != null ? fee.getAffectedCaptain() : rideCaptain;
            getOrCreate(affected, date).addFeeShare(feeCaptainShare, feeCommission);
            totalCaptainEarnings = totalCaptainEarnings.plus(feeCaptainShare);
            totalPlatformCommission = totalPlatformCommission.plus(feeCommission);
        }

        totalGstCollected = totalGstCollected.plus(receipt.getGst());
        totalPaidByCustomers = totalPaidByCustomers.plus(receipt.getTotal());

        if (method == PaymentMethod.CASH) {
            totalCashCollected = totalCashCollected.plus(receipt.getTotal());
            Money duesAdded = receipt.getTotal().minus(rideCaptainShare);
            rideCaptain.addDues(duesAdded);
        } else {
            totalDigitalCollected = totalDigitalCollected.plus(receipt.getTotal());
        }
    }

    private DayEarnings getOrCreate(Captain captain, LocalDate date) {
        String key = captain.getId() + "|" + date;
        return perCaptainDay.computeIfAbsent(key, k -> new DayEarnings(captain.getId(), captain.getName(), date));
    }

    public boolean isBalanced() {
        Money splitSum = totalCaptainEarnings.plus(totalPlatformCommission).plus(totalGstCollected);
        Money collectionSum = totalCashCollected.plus(totalDigitalCollected);
        return totalPaidByCustomers.equals(splitSum) && totalPaidByCustomers.equals(collectionSum);
    }

    public List<DayEarnings> getAllDayEarnings() {
        return Collections.unmodifiableList(new ArrayList<>(perCaptainDay.values()));
    }

    public Money getTotalPaidByCustomers() {
        return totalPaidByCustomers;
    }

    public Money getTotalCaptainEarnings() {
        return totalCaptainEarnings;
    }

    public Money getTotalPlatformCommission() {
        return totalPlatformCommission;
    }

    public Money getTotalGstCollected() {
        return totalGstCollected;
    }

    public Money getTotalCashCollected() {
        return totalCashCollected;
    }

    public Money getTotalDigitalCollected() {
        return totalDigitalCollected;
    }

    public String generateReport(List<Captain> captains) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== END-OF-DAY EARNINGS REPORT ===\n");
        for (DayEarnings entry : perCaptainDay.values()) {
            sb.append(String.format("  %-16s (%s) | Rides: %d | Captain Share: %-10s | Platform Comm: %-9s | Cash: %-10s | Digital: %s\n",
                    entry.getCaptainName(), entry.getCaptainId(), entry.getRidesCompleted(),
                    entry.getCaptainEarnings(), entry.getPlatformCommission(),
                    entry.getCashCollected(), entry.getDigitalCollected()));
        }
        sb.append("\n  Captain Dues Status:\n");
        for (Captain captain : captains) {
            if (!captain.getDuesOwed().isZero()) {
                sb.append(String.format("    %s (%s): owes %s%s\n",
                        captain.getName(), captain.getId(), captain.getDuesOwed(),
                        captain.isBlockedForCash() ? " [BLOCKED FOR CASH]" : ""));
            }
        }
        sb.append("\n  Platform Totals:\n");
        sb.append("    Paid by customers   : ").append(totalPaidByCustomers).append("\n");
        sb.append("    Captain earnings    : ").append(totalCaptainEarnings).append("\n");
        sb.append("    Platform commission : ").append(totalPlatformCommission).append("\n");
        sb.append("    GST collected (5%)  : ").append(totalGstCollected).append("\n");
        sb.append("    Cash collected      : ").append(totalCashCollected).append("\n");
        sb.append("    Digital collected   : ").append(totalDigitalCollected).append("\n");
        sb.append("    Books balanced      : ").append(isBalanced() ? "YES" : "NO");
        return sb.toString();
    }
}
