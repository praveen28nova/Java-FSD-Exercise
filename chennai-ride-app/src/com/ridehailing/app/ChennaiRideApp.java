package com.ridehailing.app;

import com.ridehailing.exception.RideHailingException;
import com.ridehailing.model.common.ChennaiPlaces;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.payment.PaymentStatus;
import com.ridehailing.model.ride.FareEstimate;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.ride.RideStatus;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.vehicle.VehicleType;
import com.ridehailing.notification.NotificationLog;
import com.ridehailing.notification.Notifier;
import com.ridehailing.notification.PushNotifier;
import com.ridehailing.notification.SmsNotifier;
import com.ridehailing.notification.WhatsAppNotifier;
import com.ridehailing.service.CaptainService;
import com.ridehailing.service.CustomerService;
import com.ridehailing.service.EarningsService;
import com.ridehailing.service.FareService;
import com.ridehailing.service.MatchingService;
import com.ridehailing.service.PaymentService;
import com.ridehailing.service.RatingService;
import com.ridehailing.service.RideService;
import com.ridehailing.time.SimulatedClock;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Random;

/**
 * Simulates one full working day in Chennai across all 12 scenarios.
 */
public final class ChennaiRideApp {

    public static void main(String[] args) {
        SimulatedClock clock = new SimulatedClock(LocalDateTime.of(2026, 12, 14, 8, 30));
        Random random = new Random(42L);

        CustomerService customerService = new CustomerService();
        CaptainService captainService = new CaptainService();
        FareService fareService = new FareService();
        MatchingService matchingService = new MatchingService();
        PaymentService paymentService = new PaymentService();
        EarningsService earningsService = new EarningsService();
        RatingService ratingService = new RatingService();
        NotificationLog notificationLog = new NotificationLog();

        List<Notifier> notifiers = List.of(
                new PushNotifier(notificationLog, clock),
                new SmsNotifier(notificationLog, clock),
                new WhatsAppNotifier(notificationLog, clock)
        );

        RideService rideService = new RideService(
                customerService, captainService, fareService, matchingService,
                paymentService, earningsService, notifiers, clock, random);

        try {
            ChennaiWorld world = ChennaiWorld.seed(customerService, captainService, clock);
            System.out.println("============================================================");
            System.out.println("       CHENNAI RIDE APP - SIMULATED DAY (2026-12-14)");
            System.out.println("============================================================");
            System.out.println("Seeded " + customerService.getAllCustomers().size() + " customers and "
                    + captainService.getAllCaptains().size() + " captains at " + clock.now().toLocalTime());

            runScenario1FareEstimates(rideService, clock);
            runScenario2HappyPath(rideService, world, clock);
            runScenario3Rejections(rideService, world, clock);
            runScenario4LateCancellation(rideService, world, clock);
            runScenario5NoShow(rideService, world, clock);
            runScenario6OtpFlows(rideService, world, clock);
            runScenario7ChangeDestAndEndEarly(rideService, world, clock);
            runScenario8UpiOutageAndRetry(rideService, world, clock);
            runScenario9CashDuesBlocked(rideService, world, clock);
            runScenario10NightRideCoupon(rideService, world, clock);
            runScenario11Ratings(rideService, captainService, ratingService);
            runScenario12EndOfDayReport(earningsService, captainService, notificationLog, world);
        } catch (RideHailingException | RuntimeException ex) {
            System.out.println("Handled error during simulation: " + ex.getMessage());
        }
    }

    private static void runScenario1FareEstimates(RideService rideService, SimulatedClock clock)
            throws RideHailingException {
        clock.advanceTo(LocalDateTime.of(2026, 12, 14, 9, 10));
        System.out.println("\n--- 1. Fare Estimates: Egmore -> Tambaram at 09:10 ---");
        List<FareEstimate> estimates = rideService.estimateAllVehicles(ChennaiPlaces.EGMORE, ChennaiPlaces.TAMBARAM);
        for (FareEstimate est : estimates) {
            System.out.println("  " + est);
        }
    }

    private static void runScenario2HappyPath(RideService rideService, ChennaiWorld world, SimulatedClock clock) {
        System.out.println("\n--- 2. Happy Path: Cab Economy Egmore -> Tambaram (Wallet) ---");
        try {
            clock.advanceMinutes(5);
            RideService.BookingOutcome booking = rideService.bookRide(
                    world.arun, ChennaiPlaces.EGMORE, ChennaiPlaces.TAMBARAM,
                    VehicleType.CAB_ECONOMY, 2, PaymentMethod.WALLET);
            Ride ride = booking.getRide();
            printOfferLog(booking.getOfferLog());

            clock.advanceTo(ride.getEstimatedArrivalAt());
            rideService.captainArrives(ride);
            clock.advanceMinutes(1);
            rideService.startRide(ride, ride.revealOtpTo(world.arun));
            clock.advanceTo(ride.getExpectedDropAt());
            rideService.completeTripAndPay(ride);

            System.out.println("Timeline:\n" + ride.timelineAsText());
            System.out.println("Receipt:\n" + ride.getReceipt().formatText());
        } catch (RideHailingException ex) {
            System.out.println("  [Business error] " + ex.getMessage());
        }
    }

    private static void runScenario3Rejections(RideService rideService, ChennaiWorld world, SimulatedClock clock) {
        System.out.println("\n--- 3. Rejections: Nearest Captain Rejects Long Trip, Next Accepts ---");
        try {
                clock.advanceMinutes(10);
            RideService.BookingOutcome booking = rideService.bookRide(
                    world.divya, ChennaiPlaces.T_NAGAR, ChennaiPlaces.CHROMEPET,
                    VehicleType.AUTO, 1, PaymentMethod.WALLET);
            Ride ride = booking.getRide();
            printOfferLog(booking.getOfferLog());

            clock.advanceTo(ride.getEstimatedArrivalAt());
            rideService.captainArrives(ride);
            clock.advanceMinutes(2);
            rideService.startRide(ride, ride.revealOtpTo(world.divya));
            clock.advanceTo(ride.getExpectedDropAt());
            rideService.completeTripAndPay(ride);
            System.out.println("  Completed " + ride.getId() + " with " + ride.getCaptain().getName()
                    + " | Total: " + ride.getReceipt().getTotal());
        } catch (RideHailingException ex) {
            System.out.println("  [Business error] " + ex.getMessage());
        }
    }

    private static void runScenario4LateCancellation(RideService rideService, ChennaiWorld world, SimulatedClock clock) {
        System.out.println("\n--- 4. Late Cancellation (4 min after assign) & Fee Carried Forward ---");
        try {
                clock.advanceMinutes(10);
            RideService.BookingOutcome cancelledBooking = rideService.bookRide(
                    world.karthik, ChennaiPlaces.ANNA_NAGAR, ChennaiPlaces.KOYAMBEDU,
                    VehicleType.BIKE, 1, PaymentMethod.WALLET);
            Ride cancelledRide = cancelledBooking.getRide();
            clock.advanceMinutes(4);
            Money fee = rideService.cancelByCustomer(cancelledRide);
            System.out.println("  Cancelled " + cancelledRide.getId() + " after 4 min; fee stored: " + fee);

            clock.advanceMinutes(6);
            RideService.BookingOutcome nextBooking = rideService.bookRide(
                    world.karthik, ChennaiPlaces.ANNA_NAGAR, ChennaiPlaces.CHENNAI_CENTRAL,
                    VehicleType.BIKE, 1, PaymentMethod.WALLET);
            Ride nextRide = nextBooking.getRide();
            clock.advanceTo(nextRide.getEstimatedArrivalAt());
            rideService.captainArrives(nextRide);
            clock.advanceMinutes(1);
            rideService.startRide(nextRide, nextRide.revealOtpTo(world.karthik));
            clock.advanceTo(nextRide.getExpectedDropAt());
            rideService.completeTripAndPay(nextRide);
            System.out.println("  Next ride " + nextRide.getId() + " receipt:\n" + nextRide.getReceipt().formatText());
        } catch (RideHailingException ex) {
            System.out.println("  [Business error] " + ex.getMessage());
        }
    }

    private static void runScenario5NoShow(RideService rideService, ChennaiWorld world, SimulatedClock clock) {
        System.out.println("\n--- 5. No-Show After 5-Min Wait & Fee Carried Forward ---");
        try {
                clock.advanceMinutes(10);
            RideService.BookingOutcome booking = rideService.bookRide(
                    world.meera, ChennaiPlaces.CHENNAI_CENTRAL, ChennaiPlaces.PERUNGUDI,
                    VehicleType.AUTO, 2, PaymentMethod.WALLET);
            Ride ride = booking.getRide();
            clock.advanceTo(ride.getEstimatedArrivalAt());
            rideService.captainArrives(ride);
            clock.advanceMinutes(5);
            Money fee = rideService.cancelForNoShow(ride);
            System.out.println("  " + ride.getId() + " marked NO_SHOW; fee " + fee + " carried on "
                    + world.meera.getName() + " (outstanding: " + world.meera.getTotalOutstandingFees() + ")");
        } catch (RideHailingException ex) {
            System.out.println("  [Business error] " + ex.getMessage());
        }
    }

    private static void runScenario6OtpFlows(RideService rideService, ChennaiWorld world, SimulatedClock clock) {
        System.out.println("\n--- 6. Wrong OTP x2 Then Right; Separate Ride 3 Wrong OTPs Auto-Cancel ---");
        try {
                clock.advanceMinutes(10);
            RideService.BookingOutcome first = rideService.bookRide(
                    world.vikram, ChennaiPlaces.GUINDY, ChennaiPlaces.CHENNAI_AIRPORT,
                    VehicleType.CAB_PREMIUM, 3, PaymentMethod.CASH);
            Ride ride1 = first.getRide();
            printOfferLog(first.getOfferLog());

            clock.advanceTo(ride1.getEstimatedArrivalAt());
            rideService.captainArrives(ride1);
            clock.advanceMinutes(1);
            for (String badOtp : List.of("0000", "1111")) {
                try {
                    rideService.startRide(ride1, badOtp);
                } catch (RideHailingException ex) {
                    System.out.println("  Attempt rejected: " + ex.getMessage());
                }
            }
            rideService.startRide(ride1, ride1.revealOtpTo(world.vikram));
            clock.advanceTo(ride1.getExpectedDropAt());
            rideService.completeTripAndPay(ride1);
            System.out.println("  " + ride1.getId() + " completed after 2 wrong OTPs; total: "
                    + ride1.getReceipt().getTotal());

            clock.advanceMinutes(10);
            RideService.BookingOutcome second = rideService.bookRide(
                    world.vikram, ChennaiPlaces.CHENNAI_AIRPORT, ChennaiPlaces.CHROMEPET,
                    VehicleType.CAB_PREMIUM, 2, PaymentMethod.WALLET);
            Ride ride2 = second.getRide();
            clock.advanceTo(ride2.getEstimatedArrivalAt());
            rideService.captainArrives(ride2);
            clock.advanceMinutes(1);
            for (String badOtp : List.of("9999", "8888", "7777")) {
                try {
                    rideService.startRide(ride2, badOtp);
                } catch (RideHailingException ex) {
                    System.out.println("  OTP failure on " + ride2.getId() + ": " + ex.getMessage());
                }
            }
            System.out.println("  " + ride2.getId() + " final status: " + ride2.getStatus()
                    + " (" + ride2.getCancellationReason() + ", fee " + ride2.getCancellationFee() + ")");
        } catch (RideHailingException ex) {
            System.out.println("  [Business error] " + ex.getMessage());
        }
    }

    private static void runScenario7ChangeDestAndEndEarly(RideService rideService,
                                                          ChennaiWorld world,
                                                          SimulatedClock clock) {
        System.out.println("\n--- 7. Change Destination Mid-Trip & End Early on Another Ride ---");
        try {
                clock.advanceMinutes(10);
            RideService.BookingOutcome outcomeA = rideService.bookRide(
                    world.divya, ChennaiPlaces.CHROMEPET, ChennaiPlaces.GUINDY,
                    VehicleType.CAB_ECONOMY, 1, PaymentMethod.WALLET);
            Ride rideA = outcomeA.getRide();
            clock.advanceTo(rideA.getEstimatedArrivalAt());
            rideService.captainArrives(rideA);
            clock.advanceMinutes(1);
            rideService.startRide(rideA, rideA.revealOtpTo(world.divya));

            clock.advanceMinutes(6);
            Location pallavaram = ChennaiPlaces.CHROMEPET.pointTowards(ChennaiPlaces.GUINDY, 0.5, "Pallavaram");
            rideService.changeDestination(rideA, ChennaiPlaces.VELACHERY, pallavaram);
            System.out.println("  Changed destination for " + rideA.getId() + " at Pallavaram -> Velachery");
            try {
                rideService.changeDestination(rideA, ChennaiPlaces.ADYAR, pallavaram);
            } catch (RideHailingException ex) {
                System.out.println("  Second destination change rejected: " + ex.getMessage());
            }
            clock.advanceTo(rideA.getExpectedDropAt());
            rideService.completeTripAndPay(rideA);
            System.out.println("  " + rideA.getId() + " completed at Velachery | Total: "
                    + rideA.getReceipt().getTotal());

            clock.advanceMinutes(10);
            RideService.BookingOutcome outcomeB = rideService.bookRide(
                    world.meera, ChennaiPlaces.CHENNAI_CENTRAL, ChennaiPlaces.ADYAR,
                    VehicleType.CAB_ECONOMY, 1, PaymentMethod.WALLET);
            Ride rideB = outcomeB.getRide();
            clock.advanceTo(rideB.getEstimatedArrivalAt());
            rideService.captainArrives(rideB);
            clock.advanceMinutes(1);
            rideService.startRide(rideB, rideB.revealOtpTo(world.meera));
            clock.advanceMinutes(8);
            Location mylapore = ChennaiPlaces.CHENNAI_CENTRAL.pointTowards(ChennaiPlaces.ADYAR, 0.5, "Mylapore");
            rideService.endEarlyAndPay(rideB, mylapore);
            System.out.println("  " + rideB.getId() + " ended early at Mylapore (includes Meera's ₹30 no-show fee):");
            System.out.println(rideB.getReceipt().formatText());
        } catch (RideHailingException ex) {
            System.out.println("  [Business error] " + ex.getMessage());
        }
    }

    private static void runScenario8UpiOutageAndRetry(RideService rideService,
                                                       ChennaiWorld world,
                                                       SimulatedClock clock) {
        System.out.println("\n--- 8. UPI Outage -> PAYMENT_PENDING -> Booking Refused -> Retry Cash ---");
        try {
                clock.advanceMinutes(10);
            Location mylapore = world.meera.getLocation();
            RideService.BookingOutcome booking = rideService.bookRide(
                    world.meera, mylapore, ChennaiPlaces.T_NAGAR,
                    VehicleType.CAB_ECONOMY, 1, PaymentMethod.UPI);
            Ride ride = booking.getRide();
            clock.advanceTo(ride.getEstimatedArrivalAt());
            rideService.captainArrives(ride);
            clock.advanceMinutes(1);
            rideService.startRide(ride, ride.revealOtpTo(world.meera));
            clock.advanceTo(ride.getExpectedDropAt());

            rideService.setUpiOutageWindow(true);
            PaymentStatus status = rideService.completeTripAndPay(ride);
            System.out.println("  UPI payment attempt status: " + status + " | Ride status: " + ride.getStatus());

            try {
                rideService.bookRide(world.meera, ChennaiPlaces.T_NAGAR, ChennaiPlaces.EGMORE,
                        VehicleType.BIKE, 1, PaymentMethod.CASH);
            } catch (RideHailingException ex) {
                System.out.println("  New booking blocked while pending: " + ex.getMessage());
            }

            rideService.setUpiOutageWindow(false);
            clock.advanceMinutes(2);
            PaymentStatus retryStatus = rideService.retryPayment(ride, PaymentMethod.CASH);
            System.out.println("  Retry with Cash status: " + retryStatus + " | Ride status: " + ride.getStatus()
                    + " | Prakash dues now: " + world.prakashCabEco.getDuesOwed());
        } catch (RideHailingException ex) {
            System.out.println("  [Business error] " + ex.getMessage());
        }
    }

    private static void runScenario9CashDuesBlocked(RideService rideService,
                                                      ChennaiWorld world,
                                                      SimulatedClock clock) {
        System.out.println("\n--- 9. Cash Dues > ₹500: Captain Skipped for Next Cash Ride ---");
        try {
                clock.advanceMinutes(10);
            world.divya.updateLocation(ChennaiPlaces.T_NAGAR);
            RideService.BookingOutcome booking = rideService.bookRide(
                    world.divya, ChennaiPlaces.T_NAGAR, ChennaiPlaces.EGMORE,
                    VehicleType.CAB_ECONOMY, 1, PaymentMethod.CASH);
            Ride ride = booking.getRide();
            printOfferLog(booking.getOfferLog());

            clock.advanceTo(ride.getEstimatedArrivalAt());
            rideService.captainArrives(ride);
            clock.advanceMinutes(1);
            rideService.startRide(ride, ride.revealOtpTo(world.divya));
            clock.advanceTo(ride.getExpectedDropAt());
            rideService.completeTripAndPay(ride);
            System.out.println("  Cash ride completed by " + ride.getCaptain().getName()
                    + " | Total: " + ride.getReceipt().getTotal());
        } catch (RideHailingException ex) {
            System.out.println("  [Business error] " + ex.getMessage());
        }
    }

    private static void runScenario10NightRideCoupon(RideService rideService,
                                                       ChennaiWorld world,
                                                       SimulatedClock clock) {
        System.out.println("\n--- 10. Night Ride (23:30) with FIRSTRIDE Coupon ---");
        try {
            clock.advanceTo(LocalDateTime.of(2026, 12, 14, 23, 30));
            RideService.BookingOutcome booking = rideService.bookRide(
                    world.karthik, ChennaiPlaces.CHENNAI_CENTRAL, ChennaiPlaces.ADYAR,
                    VehicleType.AUTO, 2, PaymentMethod.WALLET, "FIRSTRIDE");
            Ride ride = booking.getRide();
            printOfferLog(booking.getOfferLog());

            clock.advanceTo(ride.getEstimatedArrivalAt());
            rideService.captainArrives(ride);
            clock.advanceMinutes(4);
            rideService.startRide(ride, ride.revealOtpTo(world.karthik));
            clock.advanceTo(ride.getExpectedDropAt());
            rideService.completeTripAndPay(ride);
            System.out.println("  Night ride receipt:\n" + ride.getReceipt().formatText());
        } catch (RideHailingException ex) {
            System.out.println("  [Business error] " + ex.getMessage());
        }
    }

    private static void runScenario11Ratings(RideService rideService,
                                             CaptainService captainService,
                                             RatingService ratingService) throws RideHailingException {
        System.out.println("\n--- 11. Ratings, Leaderboard, and Flagged Captains ---");
        for (Ride ride : rideService.getAllRides()) {
            if (ride.getStatus() == RideStatus.COMPLETED) {
                int capStars = ride.getCaptain().getName().equals("Prakash") ? 3 : 5;
                ratingService.rateCaptain(ride, capStars);
                ratingService.rateCustomer(ride, 5);
            }
        }
        System.out.println("  Captain Leaderboard:");
        for (Captain c : ratingService.leaderboard(captainService.getAllCaptains())) {
            System.out.printf("    %-10s (%s) | Avg: %.2f (%d ratings) | Acceptance: %.0f%%%n",
                    c.getName(), c.getId(), c.getAverageRating(), c.getRatingCount(), c.getAcceptanceRate());
        }
        System.out.println("  Flagged Captains (< 4.0 after >= 5 ratings):");
        List<Captain> flagged = ratingService.flaggedCaptains(captainService.getAllCaptains());
        if (flagged.isEmpty()) {
            System.out.println("    None");
        } else {
            for (Captain c : flagged) {
                System.out.printf("    %s (%s) - Avg %.2f over %d ratings%n",
                        c.getName(), c.getId(), c.getAverageRating(), c.getRatingCount());
            }
        }
    }

    private static void runScenario12EndOfDayReport(EarningsService earningsService,
                                                    CaptainService captainService,
                                                    NotificationLog notificationLog,
                                                    ChennaiWorld world) {
        System.out.println("\n--- 12. End-of-Day Earnings Report ---");
        System.out.println(earningsService.generateReport(captainService.getAllCaptains()));
        System.out.println("\nSample Notification Log for " + world.meera.getName() + " (" + world.meera.getId() + "):");
        for (NotificationLog.Entry entry : notificationLog.getEntriesForUser(world.meera.getId())) {
            System.out.println("  " + entry);
        }
    }

    private static void printOfferLog(List<String> offerLog) {
        System.out.println("  Offer log:");
        for (String line : offerLog) {
            System.out.println("    " + line);
        }
    }
}
