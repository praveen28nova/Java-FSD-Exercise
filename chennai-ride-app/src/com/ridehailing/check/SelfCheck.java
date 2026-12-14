package com.ridehailing.check;

import com.ridehailing.exception.ActiveRideExistsException;
import com.ridehailing.exception.CaptainBusyException;
import com.ridehailing.exception.InsufficientWalletBalanceException;
import com.ridehailing.exception.InvalidBookingException;
import com.ridehailing.exception.InvalidOtpException;
import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.exception.OutOfServiceAreaException;
import com.ridehailing.exception.RideHailingException;
import com.ridehailing.model.common.ChennaiPlaces;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.payment.CashPayment;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.payment.PaymentStatus;
import com.ridehailing.model.payment.WalletPayment;
import com.ridehailing.model.ride.CancellationReason;
import com.ridehailing.model.ride.FareReceipt;
import com.ridehailing.model.ride.OutstandingFee;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.ride.RideRequest;
import com.ridehailing.model.ride.RideStatus;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;
import com.ridehailing.model.vehicle.Auto;
import com.ridehailing.model.vehicle.Bike;
import com.ridehailing.model.vehicle.CabEconomy;
import com.ridehailing.model.vehicle.VehicleType;
import com.ridehailing.notification.NotificationLog;
import com.ridehailing.notification.PushNotifier;
import com.ridehailing.notification.RideEvent;
import com.ridehailing.notification.SmsNotifier;
import com.ridehailing.service.CaptainService;
import com.ridehailing.service.CustomerService;
import com.ridehailing.service.EarningsService;
import com.ridehailing.service.FareService;
import com.ridehailing.service.MatchingService;
import com.ridehailing.service.PaymentService;
import com.ridehailing.service.RatingService;
import com.ridehailing.service.RideService;
import com.ridehailing.time.SimulatedClock;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Random;

/**
 * Automated verification runner covering all 25+ required checks and Worked Examples 1, 2, and 3.
 */
public final class SelfCheck {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        System.out.println("=== CHENNAI RIDE APP SELF-CHECK ===");

        // 1. Money rounding
        check("1. Money.of(\"10.005\") -> ₹10.01",
                Money.of("10.005").equals(Money.of("10.01")));

        // 2. Negative money throws IllegalArgumentException
        check("2. Money.of(10).minus(Money.of(20)) throws IllegalArgumentException",
                throwsType(IllegalArgumentException.class, () -> Money.of(10).minus(Money.of(20))));

        // 3. Non-TN plate throws IllegalArgumentException
        check("3. new Bike(\"KA-01-AB-1234\", \"Splendor\") throws IllegalArgumentException",
                throwsType(IllegalArgumentException.class, () -> new Bike("KA-01-AB-1234", "Splendor")));

        // 4. Bike minimum fare
        Bike bike = new Bike("TN-09-AB-1234", "Splendor");
        check("4. Bike 1 km, 3 min -> minimum fare ₹25.00",
                bike.calculateBaseFare(1.0, 3).equals(Money.of(25)));

        // 5. Worked Example 1
        FareService fareService = new FareService();
        FareReceipt ex1 = fareService.buildReceipt(
                new CabEconomy("TN-09-CE-1001", "Dzire"),
                10.0, 25L, 0L, new BigDecimal("1.0"), false, null, List.of());
        check("5. Worked Example 1 -> Total ₹238.88",
                ex1.getTotal().equals(Money.of("238.88")) && ex1.getGst().equals(Money.of("11.38")));

        // 6. Worked Example 2
        Customer dummyCust = new Customer("Test", "+91 98401 00001", ChennaiPlaces.EGMORE, "t@ok");
        Captain noShowCap = new Captain("OldCap", "+91 98401 00002", ChennaiPlaces.EGMORE,
                new Auto("TN-09-AU-1001", "RE"));
        OutstandingFee prevFee = new OutstandingFee(
                "RIDE-0001", noShowCap, Money.of(25), CancellationReason.CUSTOMER_NO_SHOW,
                LocalDateTime.of(2026, 12, 14, 10, 0));
        FareReceipt ex2 = fareService.buildReceipt(
                new Auto("TN-09-AU-1002", "RE"),
                8.0, 20L, 6L, new BigDecimal("1.2"), true, "FIRSTRIDE", List.of(prevFee));
        check("6. Worked Example 2 -> Total ₹178.00",
                ex2.getTripFare().equals(Money.of("194.52"))
                        && ex2.getSubtotal().equals(Money.of("169.52"))
                        && ex2.getGst().equals(Money.of("8.48"))
                        && ex2.getTotal().equals(Money.of("178.00")));

        // 7. Surge peak + hotspot + 4 open requests + 2 free captains -> 1.8
        BigDecimal surgePeakHotspot = fareService.calculateSurge(
                ChennaiPlaces.CHENNAI_CENTRAL, LocalDateTime.of(2026, 12, 14, 9, 0), 4, 2);
        check("7. Surge peak, hotspot, 4 open requests, 2 free captains -> 1.8",
                surgePeakHotspot.compareTo(new BigDecimal("1.8")) == 0);

        // 8. Surge with 0 free captains at 3 PM -> 1.5
        BigDecimal surgeZeroSupply = fareService.calculateSurge(
                ChennaiPlaces.EGMORE, LocalDateTime.of(2026, 12, 14, 15, 0), 0, 0);
        check("8. Surge with 0 free captains at 3 PM -> 1.5",
                surgeZeroSupply.compareTo(new BigDecimal("1.5")) == 0);

        // Setup services for lifecycle checks
        SimulatedClock clock = new SimulatedClock(LocalDateTime.of(2026, 12, 14, 9, 0));
        Random random = new Random(123L);
        CustomerService custSvc = new CustomerService();
        CaptainService capSvc = new CaptainService();
        MatchingService matchSvc = new MatchingService();
        PaymentService paySvc = new PaymentService();
        EarningsService earnSvc = new EarningsService();
        NotificationLog log = new NotificationLog();
        SmsNotifier sms = new SmsNotifier(log, clock);
        RideService rideSvc = new RideService(
                custSvc, capSvc, fareService, matchSvc, paySvc, earnSvc,
                List.of(new PushNotifier(log, clock), sms), clock, random);

        Customer c1 = custSvc.registerCustomer("Ravi", "+91 98401 12345", ChennaiPlaces.EGMORE, "ravi@upi", Money.of(50));
        Customer c2 = custSvc.registerCustomer("Anu", "+91 98401 12346", ChennaiPlaces.EGMORE, "anu@upi", Money.of(500));
        Captain capCab = capSvc.registerCaptain("Mani", "+91 98401 22345", ChennaiPlaces.EGMORE,
                new CabEconomy("TN-09-ZZ-1111", "Dzire"));
        Captain capBike = capSvc.registerCaptain("Velu", "+91 98401 22346", ChennaiPlaces.EGMORE,
                new Bike("TN-09-ZZ-2222", "Pulsar"));
        try {
            capSvc.verifyKyc(capCab);
            capSvc.goOnline(capCab, ChennaiPlaces.EGMORE, clock.now());
            capSvc.verifyKyc(capBike);
            capSvc.goOnline(capBike, ChennaiPlaces.EGMORE, clock.now());
        } catch (RideHailingException e) {
            throw new RuntimeException(e);
        }

        // 9. Booking with active ride throws ActiveRideExistsException
        Ride activeRide = null;
        try {
            activeRide = rideSvc.bookRide(c1, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR,
                    VehicleType.CAB_ECONOMY, 1, PaymentMethod.WALLET).getRide();
        } catch (RideHailingException e) {
            throw new RuntimeException(e);
        }
        check("9. Booking with an active ride throws ActiveRideExistsException",
                throwsType(ActiveRideExistsException.class, () ->
                        rideSvc.bookRide(c1, ChennaiPlaces.EGMORE, ChennaiPlaces.ADYAR, VehicleType.BIKE, 1)));

        // 10. 4 passengers on Auto throws InvalidBookingException
        check("10. 4 passengers on an Auto throws InvalidBookingException",
                throwsType(InvalidBookingException.class, () ->
                        rideSvc.bookRide(c2, ChennaiPlaces.EGMORE, ChennaiPlaces.ADYAR, VehicleType.AUTO, 4)));

        // 11. Calling start() while CAPTAIN_ASSIGNED throws InvalidRideStatusException
        final Ride rAssigned = activeRide;
        check("11. Calling start() while CAPTAIN_ASSIGNED throws InvalidRideStatusException",
                throwsType(InvalidRideStatusException.class, () ->
                        rAssigned.start("1234", clock.now(), 10)));

        // 12. Cancelling IN_PROGRESS ride throws InvalidRideStatusException
        try {
            clock.advanceTo(rAssigned.getEstimatedArrivalAt());
            rideSvc.captainArrives(rAssigned);
            clock.advanceMinutes(1);
            rideSvc.startRide(rAssigned, rAssigned.revealOtpTo(c1));
        } catch (RideHailingException e) {
            throw new RuntimeException(e);
        }
        check("12. Cancelling an IN_PROGRESS ride throws InvalidRideStatusException",
                throwsType(InvalidRideStatusException.class, () -> rideSvc.cancelByCustomer(rAssigned)));

        // 13. Third wrong OTP auto-cancels ride with OTP_FAILED and ₹0 fee
        Ride otpRide = null;
        try {
            otpRide = rideSvc.bookRide(c2, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR,
                    VehicleType.BIKE, 1, PaymentMethod.CASH).getRide();
            clock.advanceTo(otpRide.getEstimatedArrivalAt());
            rideSvc.captainArrives(otpRide);
            clock.advanceMinutes(1);
            for (int i = 0; i < 3; i++) {
                try {
                    rideSvc.startRide(otpRide, "0000");
                } catch (InvalidOtpException ignored) {
                }
            }
        } catch (RideHailingException e) {
            throw new RuntimeException(e);
        }
        check("13. Third wrong OTP cancels with OTP_FAILED and fee ₹0",
                otpRide.getStatus() == RideStatus.CANCELLED
                        && otpRide.getCancellationReason() == CancellationReason.OTP_FAILED
                        && otpRide.getCancellationFee().equals(Money.ZERO));

        // 14. Changing destination twice throws
        Location mid = ChennaiPlaces.EGMORE.pointTowards(ChennaiPlaces.T_NAGAR, 0.5, "Nungambakkam");
        try {
            rideSvc.changeDestination(rAssigned, ChennaiPlaces.CHENNAI_CENTRAL, mid);
        } catch (RideHailingException e) {
            throw new RuntimeException(e);
        }
        check("14. Changing destination twice throws on second call",
                throwsType(InvalidRideStatusException.class, () ->
                        rideSvc.changeDestination(rAssigned, ChennaiPlaces.ADYAR, mid)));

        // 15. Customer cancels within 2 min -> fee ₹0
        Customer c3 = custSvc.registerCustomer("Sita", "+91 98401 12347", ChennaiPlaces.EGMORE, "sita@upi", Money.of(300));
        Ride freeCancelRide = null;
        Money freeFee = null;
        try {
            freeCancelRide = rideSvc.bookRide(c3, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR,
                    VehicleType.BIKE, 1, PaymentMethod.WALLET).getRide();
            clock.advanceMinutes(2);
            freeFee = rideSvc.cancelByCustomer(freeCancelRide);
        } catch (RideHailingException e) {
            throw new RuntimeException(e);
        }
        check("15. Customer cancels within 2 min -> fee ₹0",
                freeFee.equals(Money.ZERO) && freeCancelRide.getStatus() == RideStatus.CANCELLED);

        // 16. Wallet ₹50, fare ₹238.88 -> InsufficientWalletBalanceException, balance still ₹50
        WalletPayment wp = new WalletPayment(c1);
        check("16. Wallet ₹50 vs ₹238.88 throws InsufficientWalletBalanceException, balance stays ₹50",
                throwsType(InsufficientWalletBalanceException.class, () -> wp.pay(Money.of("238.88")))
                        && c1.getWalletBalance().equals(Money.of(50)));

        // 17. Paying COMPLETED ride again throws InvalidRideStatusException
        try {
            clock.advanceTo(rAssigned.getExpectedDropAt());
            rideSvc.completeTripAndPay(rAssigned); // fails on wallet (₹50), goes PAYMENT_PENDING
        } catch (InsufficientWalletBalanceException ignored) {
        } catch (RideHailingException e) {
            throw new RuntimeException(e);
        }
        try {
            rideSvc.retryPayment(rAssigned, PaymentMethod.CASH);
        } catch (RideHailingException e) {
            throw new RuntimeException(e);
        }
        check("17. Paying a COMPLETED ride again throws InvalidRideStatusException",
                throwsType(InvalidRideStatusException.class, () ->
                        paySvc.processPayment(rAssigned, new CashPayment(), earnSvc, clock.now())));

        // 18. Captain with ₹540 dues on cash ride -> not eligible
        Captain highDuesCap = capSvc.registerExistingCaptain(
                "HighDues", "+91 98401 99999", ChennaiPlaces.EGMORE,
                new Bike("TN-09-HD-5555", "Activa"), 60.0, 0, 0, Money.of(540));
        try {
            capSvc.verifyKyc(highDuesCap);
            capSvc.goOnline(highDuesCap, ChennaiPlaces.EGMORE, clock.now());
        } catch (RideHailingException e) {
            throw new RuntimeException(e);
        }
        RideRequest cashReq = new RideRequest(
                c2, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR,
                VehicleType.BIKE, 1, PaymentMethod.CASH, null, clock.now());
        check("18. Captain with ₹540 dues is not eligible for cash ride",
                matchSvc.ineligibilityReason(highDuesCap, cashReq, clock.now()) != null);

        // 19. Captain on a ride calls goOffline() -> CaptainBusyException
        Ride busyRide = null;
        try {
            busyRide = rideSvc.bookRide(c2, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR,
                    VehicleType.BIKE, 1, PaymentMethod.WALLET).getRide();
        } catch (RideHailingException e) {
            throw new RuntimeException(e);
        }
        final Captain busyCaptain = busyRide.getCaptain();
        check("19. Captain on a ride calls goOffline() throws CaptainBusyException",
                throwsType(CaptainBusyException.class, busyCaptain::goOffline));

        // 20. Rating a cancelled ride throws InvalidRideStatusException
        RatingService ratingSvc = new RatingService();
        final Ride cancelledRef = freeCancelRide;
        check("20. Rating a cancelled ride throws InvalidRideStatusException",
                throwsType(InvalidRideStatusException.class, () -> ratingSvc.rateCaptain(cancelledRef, 5)));

        // 21. SmsNotifier.handles(RIDE_STARTED) is false
        check("21. SmsNotifier.handles(RIDE_STARTED) is false",
                !sms.handles(RideEvent.RIDE_STARTED));

        // 22. Another customer asks for OTP -> IllegalArgumentException
        final Ride busyRef = busyRide;
        check("22. Another customer asking for OTP throws IllegalArgumentException",
                throwsType(IllegalArgumentException.class, () -> busyRef.revealOtpTo(c3)));

        // 23. getRideHistory().add(...) throws UnsupportedOperationException
        check("23. getRideHistory().add(...) throws UnsupportedOperationException",
                throwsType(UnsupportedOperationException.class, () -> c1.getRideHistory().add(busyRef)));

        // 24. Two Money.of(20) objects -> equals is true
        check("24. Two Money.of(20) objects are equal",
                Money.of(20).equals(Money.of("20.00")));

        // 25 & 26. Worked Example 3 cash split & EarningsService.isBalanced()
        EarningsService ex3Earnings = new EarningsService();
        Captain rideCap = new Captain("RideCap", "+91 98401 77777", ChennaiPlaces.EGMORE,
                new Auto("TN-09-EX-0003", "RE"));
        Ride ex3Ride = new Ride(
                new RideRequest(dummyCust, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR,
                        VehicleType.AUTO, 1, PaymentMethod.CASH, "FIRSTRIDE", clock.now()),
                new BigDecimal("1.2"),
                fareService.estimateFare(VehicleType.AUTO, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR, clock.now(), 0, 1),
                random);
        try {
            rideCap.verifyKyc();
            rideCap.goOnline(ChennaiPlaces.EGMORE, clock.now());
            rideCap.acceptRide(ex3Ride.getId(), clock.now());
            ex3Ride.assignCaptain(rideCap, clock.now(), clock.now().plusMinutes(1));
            rideCap.reachPickup(ChennaiPlaces.EGMORE);
            clock.advanceMinutes(1);
            ex3Ride.markArrived(clock.now());
            clock.advanceMinutes(1);
            ex3Ride.start(ex3Ride.revealOtpTo(dummyCust), clock.now(), 20);
            clock.advanceMinutes(20);
            ex3Ride.reachDestination(clock.now());
            ex3Ride.attachReceipt(ex2);
            paySvc.processPayment(ex3Ride, new CashPayment(), ex3Earnings, clock.now());
        } catch (RideHailingException e) {
            throw new RuntimeException(e);
        }
        check("25. Worked Example 3 cash dues = ₹62.38 and EarningsService.isBalanced() is true",
                rideCap.getDuesOwed().equals(Money.of("62.38"))
                        && ex3Earnings.isBalanced()
                        && earnSvc.isBalanced());

        // 26. Out of service area check
        check("26. Booking outside Chennai Metro throws OutOfServiceAreaException",
                throwsType(OutOfServiceAreaException.class, () ->
                        rideSvc.bookRide(c3, ChennaiPlaces.EGMORE, ChennaiPlaces.KANCHIPURAM, VehicleType.CAB_ECONOMY, 1)));

        // 27. Location coordinate equality ignores label
        Location p1 = new Location("Point A", 13.0732, 80.2609);
        Location p2 = new Location("Egmore Station", 13.0732, 80.2609);
        check("27. Location equals() compares coordinates regardless of label",
                p1.equals(p2) && p1.hashCode() == p2.hashCode());

        System.out.println("\nSelfCheck summary: " + passed + " passed, " + failed + " failed (total " + (passed + failed) + ")");
        if (failed > 0) {
            System.exit(1);
        }
    }

    @FunctionalInterface
    private interface ThrowingAction {
        void run() throws Exception;
    }

    private static boolean throwsType(Class<? extends Throwable> expected, ThrowingAction action) {
        try {
            action.run();
            return false;
        } catch (Throwable t) {
            return expected.isInstance(t);
        }
    }

    private static void check(String name, boolean condition) {
        if (condition) {
            passed++;
            System.out.println("PASS: " + name);
        } else {
            failed++;
            System.out.println("FAIL: " + name);
        }
    }
}
