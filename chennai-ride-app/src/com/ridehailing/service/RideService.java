package com.ridehailing.service;

import com.ridehailing.exception.ActiveRideExistsException;
import com.ridehailing.exception.InvalidBookingException;
import com.ridehailing.exception.InvalidOtpException;
import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.exception.NoCaptainAvailableException;
import com.ridehailing.exception.PaymentPendingException;
import com.ridehailing.exception.RideHailingException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.common.ServiceArea;
import com.ridehailing.model.payment.CashPayment;
import com.ridehailing.model.payment.Payable;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.payment.PaymentStatus;
import com.ridehailing.model.payment.UpiPayment;
import com.ridehailing.model.payment.WalletPayment;
import com.ridehailing.model.ride.CancellationReason;
import com.ridehailing.model.ride.FareEstimate;
import com.ridehailing.model.ride.FareReceipt;
import com.ridehailing.model.ride.OutstandingFee;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.ride.RideRequest;
import com.ridehailing.model.ride.RideStatus;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;
import com.ridehailing.model.user.User;
import com.ridehailing.model.vehicle.VehicleType;
import com.ridehailing.notification.Notifier;
import com.ridehailing.notification.RideEvent;
import com.ridehailing.time.SimulatedClock;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Random;

/**
 * Facade orchestrating booking, matching, trip lifecycle, cancellations, payments, and notifications.
 */
public final class RideService {

    private static final double MIN_TRIP_KM = 0.5;
    private static final double MAX_TRIP_KM = 60.0;
    private static final double MAX_PICKUP_FROM_CUSTOMER_KM = 1.0;
    private static final long FREE_CANCEL_MINUTES = 2L;
    private static final long NO_SHOW_WAIT_MINUTES = 5L;

    private final CustomerService customerService;
    private final CaptainService captainService;
    private final FareService fareService;
    private final MatchingService matchingService;
    private final PaymentService paymentService;
    private final EarningsService earningsService;
    private final List<Notifier> notifiers;
    private final SimulatedClock clock;
    private final Random random;

    private final List<Ride> rides = new ArrayList<>();
    private boolean upiOutageWindow;

    public RideService(CustomerService customerService,
                       CaptainService captainService,
                       FareService fareService,
                       MatchingService matchingService,
                       PaymentService paymentService,
                       EarningsService earningsService,
                       List<Notifier> notifiers,
                       SimulatedClock clock,
                       Random random) {
        this.customerService = Objects.requireNonNull(customerService);
        this.captainService = Objects.requireNonNull(captainService);
        this.fareService = Objects.requireNonNull(fareService);
        this.matchingService = Objects.requireNonNull(matchingService);
        this.paymentService = Objects.requireNonNull(paymentService);
        this.earningsService = Objects.requireNonNull(earningsService);
        this.notifiers = List.copyOf(Objects.requireNonNull(notifiers));
        this.clock = Objects.requireNonNull(clock);
        this.random = Objects.requireNonNull(random);
    }

    public void setUpiOutageWindow(boolean upiOutageWindow) {
        this.upiOutageWindow = upiOutageWindow;
    }

    public boolean isUpiOutageWindow() {
        return upiOutageWindow;
    }

    public List<FareEstimate> estimateAllVehicles(Location pickup, Location drop) throws RideHailingException {
        ServiceArea.validateInside(pickup, "Pickup");
        ServiceArea.validateInside(drop, "Drop");
        LocalDateTime now = clock.now();
        int openReqs = countOpenRequestsNear(pickup);
        List<FareEstimate> estimates = new ArrayList<>();
        for (VehicleType type : VehicleType.values()) {
            int supply = captainService.findFreeCaptainsNear(type, pickup, MatchingService.MATCH_RADIUS_KM, now).size();
            estimates.add(fareService.estimateFare(type, pickup, drop, now, openReqs, supply));
        }
        return estimates;
    }

    public BookingOutcome bookRide(Customer customer,
                                   Location pickup,
                                   Location drop,
                                   VehicleType vehicleType,
                                   int passengers) throws RideHailingException {
        return bookRide(customer, pickup, drop, vehicleType, passengers, PaymentMethod.CASH, null);
    }

    public BookingOutcome bookRide(Customer customer,
                                   Location pickup,
                                   Location drop,
                                   VehicleType vehicleType,
                                   int passengers,
                                   PaymentMethod paymentMethod) throws RideHailingException {
        return bookRide(customer, pickup, drop, vehicleType, passengers, paymentMethod, null);
    }

    public BookingOutcome bookRide(Customer customer,
                                   Location pickup,
                                   Location drop,
                                   VehicleType vehicleType,
                                   int passengers,
                                   PaymentMethod paymentMethod,
                                   String couponCode) throws RideHailingException {
        Objects.requireNonNull(customer, "Customer cannot be null");
        Objects.requireNonNull(pickup, "Pickup cannot be null");
        Objects.requireNonNull(drop, "Drop cannot be null");
        Objects.requireNonNull(vehicleType, "Vehicle type cannot be null");
        Objects.requireNonNull(paymentMethod, "Payment method cannot be null");

        ServiceArea.validateInside(pickup, "Pickup");
        ServiceArea.validateInside(drop, "Drop");

        double distanceKm = pickup.distanceTo(drop);
        if (distanceKm < MIN_TRIP_KM || distanceKm > MAX_TRIP_KM) {
            throw new InvalidBookingException(String.format(
                    "Trip distance %.2f km is outside allowed range (%.1f - %.1f km)",
                    distanceKm, MIN_TRIP_KM, MAX_TRIP_KM));
        }
        if (customerService.hasActiveRide(customer)) {
            throw new ActiveRideExistsException(customer.getName() + " already has an active ride");
        }
        if (customerService.hasPaymentPendingRide(customer)) {
            throw new PaymentPendingException(customer.getName() + " has a ride in PAYMENT_PENDING status");
        }
        if (!vehicleType.canCarry(passengers)) {
            throw new InvalidBookingException(vehicleType.getDisplayName()
                    + " cannot carry " + passengers + " passengers (max " + vehicleType.getSeats() + ")");
        }
        if (!customer.getLocation().isWithinKm(pickup, MAX_PICKUP_FROM_CUSTOMER_KM)) {
            throw new InvalidBookingException(String.format(
                    "Pickup %s is %.2f km from customer's location %s (max 1.0 km)",
                    pickup.getName(), customer.getLocation().distanceTo(pickup), customer.getLocation().getName()));
        }
        if (couponCode != null && !couponCode.isBlank()) {
            if (!FareService.isKnownCoupon(couponCode)) {
                throw new InvalidBookingException("Unknown coupon code: " + couponCode);
            }
            if (customer.hasUsedCoupon(couponCode)) {
                throw new InvalidBookingException("Coupon " + couponCode.trim().toUpperCase()
                        + " has already been used by " + customer.getName());
            }
        }

        LocalDateTime now = clock.now();
        int openReqs = countOpenRequestsNear(pickup);
        int supply = captainService.findFreeCaptainsNear(vehicleType, pickup, MatchingService.MATCH_RADIUS_KM, now).size();
        FareEstimate estimate = fareService.estimateFare(vehicleType, pickup, drop, now, openReqs, supply);

        RideRequest request = new RideRequest(customer, pickup, drop, vehicleType, passengers, paymentMethod, couponCode, now);
        Ride ride = new Ride(request, estimate.getSurgeMultiplier(), estimate, random);
        rides.add(ride);
        customer.addRideToHistory(ride);

        notifyUser(customer, RideEvent.RIDE_REQUESTED,
                "Ride " + ride.getId() + " requested from " + pickup.getName() + " to " + drop.getName());

        try {
            List<String> offerLog = matchingService.dispatch(ride, captainService.getAllCaptains(), now);
            Captain captain = ride.getCaptain();
            notifyUser(customer, RideEvent.CAPTAIN_ASSIGNED,
                    "Captain " + captain.getName() + " assigned (" + captain.getVehicle().getRegistrationNumber() + ")");
            notifyUser(captain, RideEvent.CAPTAIN_ASSIGNED,
                    "New ride " + ride.getId() + " assigned: pickup at " + pickup.getName());
            return new BookingOutcome(ride, offerLog);
        } catch (NoCaptainAvailableException ex) {
            notifyUser(customer, RideEvent.RIDE_CANCELLED, ex.getMessage());
            throw ex;
        }
    }

    public void captainArrives(Ride ride) throws RideHailingException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        Captain captain = ride.getCaptain();
        if (captain == null) {
            throw new InvalidRideStatusException("No captain assigned to " + ride.getId());
        }
        captain.reachPickup(ride.getRequest().getPickup());
        ride.markArrived(clock.now());
        notifyUser(ride.getRequest().getCustomer(), RideEvent.CAPTAIN_ARRIVED,
                "Captain " + captain.getName() + " arrived at " + ride.getRequest().getPickup().getName());
    }

    public void startRide(Ride ride, String enteredOtp) throws RideHailingException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        LocalDateTime now = clock.now();
        Captain captain = ride.getCaptain();
        double remainingKm = ride.actualDistanceKm();
        boolean peak = ServiceArea.isPeakHour(now);
        boolean congested = ServiceArea.isCongestedZone(ride.getRequest().getPickup())
                || ServiceArea.isCongestedZone(ride.getCurrentDrop());
        long estimatedMinutes = captain.getVehicle().travelMinutes(remainingKm, peak, congested);

        try {
            ride.start(enteredOtp, now, estimatedMinutes);
            notifyUser(ride.getRequest().getCustomer(), RideEvent.RIDE_STARTED,
                    "Trip started for " + ride.getId());
            notifyUser(captain, RideEvent.RIDE_STARTED,
                    "Trip started for " + ride.getId());
        } catch (InvalidOtpException ex) {
            if (ride.getStatus() == RideStatus.CANCELLED) {
                captain.releaseFromCancelledRide(ride.getRequest().getPickup(), now);
                notifyUser(ride.getRequest().getCustomer(), RideEvent.RIDE_CANCELLED, ex.getMessage());
                notifyUser(captain, RideEvent.RIDE_CANCELLED, ex.getMessage());
            }
            throw ex;
        }
    }

    public void changeDestination(Ride ride, Location newDrop, Location currentPosition) throws RideHailingException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        ServiceArea.validateInside(newDrop, "New drop");
        ServiceArea.validateInside(currentPosition, "Current position");
        LocalDateTime now = clock.now();
        double remainingKm = currentPosition.distanceTo(newDrop);
        boolean peak = ServiceArea.isPeakHour(now);
        boolean congested = ServiceArea.isCongestedZone(currentPosition) || ServiceArea.isCongestedZone(newDrop);
        long remainingMinutes = ride.getCaptain().getVehicle().travelMinutes(remainingKm, peak, congested);

        ride.changeDestination(newDrop, currentPosition, now, remainingMinutes);
        notifyUser(ride.getRequest().getCustomer(), RideEvent.DESTINATION_CHANGED,
                "Destination updated to " + newDrop.getName());
        notifyUser(ride.getCaptain(), RideEvent.DESTINATION_CHANGED,
                "Destination updated to " + newDrop.getName());
    }

    public PaymentStatus endEarlyAndPay(Ride ride, Location currentPosition) throws RideHailingException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        ServiceArea.validateInside(currentPosition, "Current position");
        ride.endEarly(currentPosition, clock.now());
        return finalizeAndPay(ride, ride.getRequest().getPaymentMethod());
    }

    public PaymentStatus completeTripAndPay(Ride ride) throws RideHailingException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        ride.reachDestination(clock.now());
        return finalizeAndPay(ride, ride.getRequest().getPaymentMethod());
    }

    public PaymentStatus retryPayment(Ride ride, PaymentMethod method) throws RideHailingException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        Objects.requireNonNull(method, "Payment method cannot be null");
        if (ride.getStatus() != RideStatus.PAYMENT_PENDING) {
            throw new InvalidRideStatusException("Can only retry payment when status is PAYMENT_PENDING (was "
                    + ride.getStatus() + ")");
        }
        return collectPayment(ride, method);
    }

    private PaymentStatus finalizeAndPay(Ride ride, PaymentMethod method) throws RideHailingException {
        LocalDateTime now = clock.now();
        Customer customer = ride.getRequest().getCustomer();
        Captain captain = ride.getCaptain();
        Location dropPoint = ride.getCurrentDrop();

        captain.finishRide(dropPoint, now);
        customer.updateLocation(dropPoint);

        boolean nightStart = ServiceArea.isNightHour(ride.getStartedAt());
        List<OutstandingFee> fees = customer.clearAndReturnOutstandingFees();
        FareReceipt receipt = fareService.buildReceipt(
                captain.getVehicle(),
                ride.actualDistanceKm(),
                ride.actualMinutes(),
                ride.getWaitingMinutes(),
                ride.getSurgeMultiplier(),
                nightStart,
                ride.getRequest().getCouponCode(),
                fees
        );
        if (receipt.getCouponCode() != null && !receipt.getCouponDiscount().isZero()) {
            customer.markCouponUsed(receipt.getCouponCode());
        }
        ride.attachReceipt(receipt);
        return collectPayment(ride, method);
    }

    private PaymentStatus collectPayment(Ride ride, PaymentMethod method) throws RideHailingException {
        LocalDateTime now = clock.now();
        Customer customer = ride.getRequest().getCustomer();
        Captain captain = ride.getCaptain();
        Payable payable = createPayable(customer, method);

        try {
            PaymentStatus status = paymentService.processPayment(ride, payable, earningsService, now);
            if (status == PaymentStatus.SUCCESS) {
                notifyUser(customer, RideEvent.PAYMENT_SUCCESS, payable.resultMessage());
                notifyUser(customer, RideEvent.RIDE_COMPLETED,
                        "Ride " + ride.getId() + " completed. Total paid: " + ride.getReceipt().getTotal());
                notifyUser(captain, RideEvent.RIDE_COMPLETED,
                        "Ride " + ride.getId() + " completed via " + method);
            } else {
                notifyUser(customer, RideEvent.PAYMENT_FAILED, payable.resultMessage());
            }
            return status;
        } catch (RideHailingException ex) {
            notifyUser(customer, RideEvent.PAYMENT_FAILED, ex.getMessage());
            throw ex;
        }
    }

    private Payable createPayable(Customer customer, PaymentMethod method) {
        return switch (method) {
            case CASH -> new CashPayment();
            case UPI -> new UpiPayment(customer.getUpiId(), random, upiOutageWindow);
            case WALLET -> new WalletPayment(customer);
        };
    }

    public Money cancelByCustomer(Ride ride) throws RideHailingException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        LocalDateTime now = clock.now();
        if (!ride.getStatus().canBeCancelled()) {
            throw new InvalidRideStatusException("Cannot cancel ride in status " + ride.getStatus());
        }

        Money fee = Money.ZERO;
        Captain assignedCaptain = ride.getCaptain();
        if (ride.getStatus() == RideStatus.CAPTAIN_ARRIVED) {
            fee = ride.getRequest().getVehicleType().getLateCancelFee();
        } else if (ride.getStatus() == RideStatus.CAPTAIN_ASSIGNED) {
            long minsSinceAssigned = Duration.between(ride.getAssignedAt(), now).toMinutes();
            if (minsSinceAssigned > FREE_CANCEL_MINUTES) {
                fee = ride.getRequest().getVehicleType().getLateCancelFee();
            }
        }

        ride.cancel(CancellationReason.CUSTOMER_CHANGED_PLANS, CancellationReason.Party.CUSTOMER, fee, now);
        if (assignedCaptain != null) {
            assignedCaptain.releaseFromCancelledRide(assignedCaptain.getLocation(), now);
            notifyUser(assignedCaptain, RideEvent.RIDE_CANCELLED,
                    "Customer cancelled " + ride.getId() + " (fee: " + fee + ")");
        }
        if (!fee.isZero()) {
            ride.getRequest().getCustomer().addOutstandingFee(new OutstandingFee(
                    ride.getId(), assignedCaptain, fee, CancellationReason.CUSTOMER_CHANGED_PLANS, now));
        }
        notifyUser(ride.getRequest().getCustomer(), RideEvent.RIDE_CANCELLED,
                "Ride " + ride.getId() + " cancelled (fee: " + fee + ")");
        return fee;
    }

    public Money cancelForNoShow(Ride ride) throws RideHailingException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        LocalDateTime now = clock.now();
        if (ride.getStatus() != RideStatus.CAPTAIN_ARRIVED) {
            throw new InvalidRideStatusException("No-show requires status CAPTAIN_ARRIVED (was " + ride.getStatus() + ")");
        }
        long waited = Duration.between(ride.getArrivedAt(), now).toMinutes();
        if (waited < NO_SHOW_WAIT_MINUTES) {
            throw new InvalidRideStatusException("Captain must wait at least 5 minutes before marking no-show (waited "
                    + waited + " min)");
        }

        Captain captain = ride.getCaptain();
        Money fee = ride.getRequest().getVehicleType().getNoShowFee();
        ride.cancel(CancellationReason.CUSTOMER_NO_SHOW, CancellationReason.Party.CAPTAIN, fee, now);
        captain.releaseFromCancelledRide(captain.getLocation(), now);

        ride.getRequest().getCustomer().addOutstandingFee(new OutstandingFee(
                ride.getId(), captain, fee, CancellationReason.CUSTOMER_NO_SHOW, now));

        notifyUser(ride.getRequest().getCustomer(), RideEvent.RIDE_CANCELLED,
                "Ride " + ride.getId() + " cancelled due to customer no-show (fee: " + fee + ")");
        notifyUser(captain, RideEvent.RIDE_CANCELLED,
                "Customer no-show confirmed for " + ride.getId() + " (fee credited on next ride: " + fee + ")");
        return fee;
    }

    public List<String> cancelByCaptainAndRematch(Ride ride) throws RideHailingException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        LocalDateTime now = clock.now();
        Captain captain = ride.getCaptain();
        if (captain == null) {
            throw new InvalidRideStatusException("No captain assigned to " + ride.getId());
        }
        captain.releaseFromCancelledRide(captain.getLocation(), now);
        ride.releaseCaptainToMatching(now, "Captain " + captain.getName() + " cancelled; returning to matching");
        return matchingService.dispatch(ride, captainService.getAllCaptains(), now);
    }

    private int countOpenRequestsNear(Location pickup) {
        int count = 0;
        for (Ride ride : rides) {
            if (ride.getStatus() == RideStatus.REQUESTED
                    && ride.getRequest().getPickup().isWithinKm(pickup, MatchingService.MATCH_RADIUS_KM)) {
                count++;
            }
        }
        return count;
    }

    private void notifyUser(User recipient, RideEvent event, String message) {
        for (Notifier notifier : notifiers) {
            if (notifier.handles(event)) {
                notifier.notify(recipient, event, message);
            }
        }
    }

    public List<Ride> getAllRides() {
        return Collections.unmodifiableList(rides);
    }

    public static final class BookingOutcome {
        private final Ride ride;
        private final List<String> offerLog;

        public BookingOutcome(Ride ride, List<String> offerLog) {
            this.ride = ride;
            this.offerLog = List.copyOf(offerLog);
        }

        public Ride getRide() {
            return ride;
        }

        public List<String> getOfferLog() {
            return offerLog;
        }
    }
}
