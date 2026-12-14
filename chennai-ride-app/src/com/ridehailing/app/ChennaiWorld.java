package com.ridehailing.app;

import com.ridehailing.exception.CaptainNotEligibleException;
import com.ridehailing.model.common.ChennaiPlaces;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;
import com.ridehailing.model.vehicle.Auto;
import com.ridehailing.model.vehicle.Bike;
import com.ridehailing.model.vehicle.CabEconomy;
import com.ridehailing.model.vehicle.CabPremium;
import com.ridehailing.service.CaptainService;
import com.ridehailing.service.CustomerService;
import com.ridehailing.time.SimulatedClock;

/**
 * Seeds deterministic Chennai customers and captains for the simulated day.
 */
public final class ChennaiWorld {

    public final Customer arun;
    public final Customer divya;
    public final Customer karthik;
    public final Customer meera;
    public final Customer vikram;

    public final Captain suryaBike;
    public final Captain muraliBikeKycPending;
    public final Captain balaBike;
    public final Captain rajaAutoShortTrip;
    public final Captain selvamAuto;
    public final Captain kumarAuto;
    public final Captain ganeshCabEco;
    public final Captain prakashCabEco;
    public final Captain harishCabPremHighDues;
    public final Captain vigneshCabPrem;

    private ChennaiWorld(Customer arun,
                         Customer divya,
                         Customer karthik,
                         Customer meera,
                         Customer vikram,
                         Captain suryaBike,
                         Captain muraliBikeKycPending,
                         Captain balaBike,
                         Captain rajaAutoShortTrip,
                         Captain selvamAuto,
                         Captain kumarAuto,
                         Captain ganeshCabEco,
                         Captain prakashCabEco,
                         Captain harishCabPremHighDues,
                         Captain vigneshCabPrem) {
        this.arun = arun;
        this.divya = divya;
        this.karthik = karthik;
        this.meera = meera;
        this.vikram = vikram;
        this.suryaBike = suryaBike;
        this.muraliBikeKycPending = muraliBikeKycPending;
        this.balaBike = balaBike;
        this.rajaAutoShortTrip = rajaAutoShortTrip;
        this.selvamAuto = selvamAuto;
        this.kumarAuto = kumarAuto;
        this.ganeshCabEco = ganeshCabEco;
        this.prakashCabEco = prakashCabEco;
        this.harishCabPremHighDues = harishCabPremHighDues;
        this.vigneshCabPrem = vigneshCabPrem;
    }

    public static ChennaiWorld seed(CustomerService customerService,
                                    CaptainService captainService,
                                    SimulatedClock clock) throws CaptainNotEligibleException {
        Customer arun = customerService.registerCustomer(
                "Arun Kumar", "+91 98401 11111", ChennaiPlaces.EGMORE, "arun@okhdfcbank", Money.of(2000));
        Customer divya = customerService.registerCustomer(
                "Divya Priya", "+91 98401 22222", ChennaiPlaces.T_NAGAR, "divya@okicici", Money.of(1500));
        Customer karthik = customerService.registerCustomer(
                "Karthik Subramanian", "+91 98401 33333", ChennaiPlaces.ANNA_NAGAR, "karthik@oksbi", Money.of(1200));
        Customer meera = customerService.registerCustomer(
                "Meera Krishnan", "+91 98401 44444", ChennaiPlaces.CHENNAI_CENTRAL, "meera@okaxis", Money.of(1200));
        Customer vikram = customerService.registerCustomer(
                "Vikram Raj", "+91 98401 55555", ChennaiPlaces.GUINDY, "vikram@ybl", Money.of(800));

        // Bikes
        Captain surya = captainService.registerCaptain(
                "Surya", "+91 99401 10001", ChennaiPlaces.EGMORE,
                new Bike("TN-09-AB-1234", "Hero Splendor", "Black"));
        Captain murali = captainService.registerCaptain(
                "Murali", "+91 99401 10002", ChennaiPlaces.CHENNAI_CENTRAL,
                new Bike("TN-02-CD-2345", "TVS Apache", "Red"));
        Captain bala = captainService.registerCaptain(
                "Bala", "+91 99401 10003", ChennaiPlaces.T_NAGAR,
                new Bike("TN-05-EF-3456", "Honda Activa", "Blue"));

        // Autos (Raja only accepts trips <= 5.0 km)
        Captain raja = captainService.registerCaptain(
                "Raja", "+91 99401 20001", ChennaiPlaces.T_NAGAR,
                new Auto("TN-01-AA-4567", "Bajaj RE", "Yellow"), 5.0);
        Captain selvam = captainService.registerCaptain(
                "Selvam", "+91 99401 20002", ChennaiPlaces.CHENNAI_CENTRAL,
                new Auto("TN-07-BB-5678", "Piaggio Ape", "Yellow"));
        Captain kumar = captainService.registerCaptain(
                "Kumar", "+91 99401 20003", ChennaiPlaces.EGMORE,
                new Auto("TN-10-CC-6789", "TVS King", "Yellow"));

        // Cab Economy (Prakash brings 5 past ratings avg 3.60 -> flagged, and ₹460 opening dues)
        Captain ganesh = captainService.registerCaptain(
                "Ganesh", "+91 99401 30001", ChennaiPlaces.EGMORE,
                new CabEconomy("TN-11-MN-8901", "Hyundai Xcent"));
        Captain prakash = captainService.registerExistingCaptain(
                "Prakash", "+91 99401 30002", ChennaiPlaces.CHENNAI_CENTRAL,
                new CabEconomy("TN-09-XY-7890", "Maruti Dzire", "Silver"),
                60.0, 5, 18, Money.of(480));

        // Cab Premium (Harish brings ₹540 opening dues -> blocked for cash)
        Captain harish = captainService.registerExistingCaptain(
                "Harish", "+91 99401 40001", ChennaiPlaces.GUINDY,
                new CabPremium("TN-09-PQ-9012", "Toyota Innova", "White"),
                60.0, 4, 19, Money.of(540));
        Captain vignesh = captainService.registerCaptain(
                "Vignesh", "+91 99401 40002", ChennaiPlaces.VELACHERY,
                new CabPremium("TN-04-RS-1122", "Kia Carens", "Grey"));

        // Verify KYC & bring online (leave Murali in KYC_PENDING)
        Captain[] toActivate = {surya, bala, raja, selvam, kumar, ganesh, prakash, harish, vignesh};
        for (Captain captain : toActivate) {
            captainService.verifyKyc(captain);
            captainService.goOnline(captain, captain.getLocation(), clock.now());
        }

        return new ChennaiWorld(
                arun, divya, karthik, meera, vikram,
                surya, murali, bala, raja, selvam, kumar, ganesh, prakash, harish, vignesh
        );
    }
}
