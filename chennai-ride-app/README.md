# Chennai Ride App — Core Java 17 OOPs Engine

An in-memory, deterministic ride-hailing business engine for **Chennai** built in pure Java 17 (no external libraries, no Spring, no database).

## Compile & Run

### Windows (`build.bat`)
```bat
build.bat
```

### Linux / macOS (`build.sh`)
```bash
chmod +x build.sh
./build.sh
```

### Manual `javac --release 17` commands
```bash
mkdir -p out
find src -name "*.java" > sources.txt
javac --release 17 -encoding UTF-8 -d out @sources.txt
java -cp out com.ridehailing.check.SelfCheck
java -cp out com.ridehailing.app.ChennaiRideApp
```

## OOPs Concepts Map

| OOPs Concept | Where Used |
|---|---|
| **Encapsulation** | Private fields across all domain classes; `Ride` exposes **no `setStatus()`** — state changes only via `assignCaptain()`, `markArrived()`, `start()`, `changeDestination()`, `endEarly()`, `reachDestination()`, `markPaymentPending()`, `complete()`, and `cancel()`. |
| **Abstraction (abstract class)** | `User`, `Vehicle`, and `Cab` are `abstract`. |
| **Abstraction (interface)** | `Payable` (`model/payment/Payable.java`) and `Notifier` (`notification/Notifier.java`). |
| **Hierarchical inheritance** | `User` -> `Customer`, `Captain`; `Vehicle` -> `Bike`, `Auto`, `Cab`. |
| **Multilevel inheritance** | `Vehicle` -> `Cab` -> `CabEconomy`, `CabPremium`. |
| **Runtime polymorphism** | `Vehicle.calculateBaseFare(double, long)` is `final` and calls overridden `baseFare()`, `perKmRate()`, `perMinuteRate()`, and `minimumFare()` on each concrete vehicle. |
| **Dynamic dispatch** | `PaymentService.processPayment(...)` invokes `payable.pay(...)` without `instanceof`; `RideService.notifyUser(...)` loops over `List<Notifier>` using `notifier.handles(event)` and `notifier.notify(...)` (including bonus `WhatsAppNotifier` without modifying `RideService`). |
| **Method overloading** | Three overloaded `Captain` constructors chained with `this(...)`; two `Vehicle` constructors chained with `this(...)`; three overloaded `RideService.bookRide(...)` methods; overloaded `Money.of(...)` factories. |
| **Composition** | `Captain` holds a `private final Vehicle` required at construction. |
| **Aggregation** | `Ride` references a `Customer` and a `Captain` via `RideRequest` and `Ride.captain`. |
| **Immutability / Value Objects** | `Money`, `Location`, `FareEstimate`, `FareReceipt`, `RideRequest`, `OutstandingFee`, and `TimelineEntry` are `final` immutable types; `FareReceipt` computes its own totals from line items. |
| **Enums with fields & methods** | `VehicleType`, `RideStatus`, `CaptainStatus`, `PaymentMethod`, `CancellationReason` (with nested `Party` enum). |
| **Static members** | `ID_SEQUENCE` counters in `Customer`, `Captain`, `Ride`; constants `Money.ZERO`, `FareReceipt.GST_PERCENT`, `EarningsService.COMMISSION_PERCENT`, `ChennaiPlaces.*`. |
| **`final` keyword** | `final` classes (`Money`, `Bike`, `Auto`, `CabEconomy`, `CabPremium`, `Ride`, etc.), `final` methods (`Vehicle.calculateBaseFare()`, `User.equals()`, `User.hashCode()`, `User.moveTo()`), `final` fields. |
| **`equals()` / `hashCode()` / `toString()`** | Entity identity by `id` in `User` and `Ride`, registration number in `Vehicle`; value equality in `Money` and coordinates-only equality in `Location`. |
| **Static nested class** | `EarningsService.DayEarnings` and `NotificationLog.Entry`. |
| **Custom checked exceptions** | `RideHailingException` hierarchy in `com.ridehailing.exception`. |

## Checked vs Unchecked Exceptions

- **Checked (`RideHailingException` subclasses):** Used for recoverable business outcomes that callers must anticipate and present cleanly (`OutOfServiceAreaException`, `InvalidBookingException`, `ActiveRideExistsException`, `PaymentPendingException`, `NoCaptainAvailableException`, `CaptainNotEligibleException`, `CaptainBusyException`, `InvalidRideStatusException`, `InvalidOtpException`, `InsufficientWalletBalanceException`).
- **Unchecked (`IllegalArgumentException` / `IllegalStateException`):** Used for programming bugs or contract violations (negative `Money`, null `Location`, invalid Tamil Nadu number plate, reusing a single-use `Payable`, calling `verifyKyc()` outside `KYC_PENDING`, or another customer requesting a ride's OTP).

## Architecture Class Diagram

```mermaid
classDiagram
    class User {
        <<abstract>>
        -String id
        -String name
        -String phone
        -Location location
        +getRole()* String
        #moveTo(Location)
        +equals(Object) boolean
    }
    class Customer {
        -Money walletBalance
        -List~Ride~ rideHistory
        -List~OutstandingFee~ outstandingFees
        -Set~String~ usedCoupons
        +topUpWallet(Money)
        +debitWallet(Money)
    }
    class Captain {
        -Vehicle vehicle
        -CaptainStatus status
        -Money duesOwed
        +verifyKyc()
        +goOnline(Location, LocalDateTime)
        +acceptRide(String, LocalDateTime)
    }
    User <|-- Customer
    User <|-- Captain

    class Vehicle {
        <<abstract>>
        -String registrationNumber
        +calculateBaseFare(double, long) Money
        +travelMinutes(double, boolean, boolean) long
    }
    class Bike
    class Auto
    class Cab {
        <<abstract>>
        +hasAirConditioning() boolean
        +luggageCapacity()* int
    }
    class CabEconomy
    class CabPremium
    Vehicle <|-- Bike
    Vehicle <|-- Auto
    Vehicle <|-- Cab
    Cab <|-- CabEconomy
    Cab <|-- CabPremium
    Captain *-- Vehicle : composition

    class Payable {
        <<interface>>
        +pay(Money) PaymentStatus
    }
    Payable <|.. CashPayment
    Payable <|.. UpiPayment
    Payable <|.. WalletPayment

    class Notifier {
        <<interface>>
        +notify(User, RideEvent, String)
        +handles(RideEvent) boolean
    }
    Notifier <|.. PushNotifier
    Notifier <|.. SmsNotifier
    Notifier <|.. WhatsAppNotifier

    class Ride {
        -RideStatus status
        +assignCaptain(Captain, LocalDateTime, LocalDateTime)
        +markArrived(LocalDateTime)
        +start(String, LocalDateTime, long)
        +complete(PaymentMethod, LocalDateTime)
        +cancel(CancellationReason, Party, Money, LocalDateTime)
    }
    Ride o-- Customer : aggregation
    Ride o-- Captain : aggregation
```
