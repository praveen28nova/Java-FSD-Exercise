package com.ridehailing.service;

import com.ridehailing.exception.CaptainBusyException;
import com.ridehailing.exception.CaptainNotEligibleException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.vehicle.Vehicle;
import com.ridehailing.model.vehicle.VehicleType;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class CaptainService {

    private final Map<String, Captain> captains = new LinkedHashMap<>();

    public Captain registerCaptain(String name, String phone, Location location, Vehicle vehicle) {
        Captain captain = new Captain(name, phone, location, vehicle);
        captains.put(captain.getId(), captain);
        return captain;
    }

    public Captain registerCaptain(String name,
                                   String phone,
                                   Location location,
                                   Vehicle vehicle,
                                   double maxPreferredTripKm) {
        Captain captain = new Captain(name, phone, location, vehicle, maxPreferredTripKm);
        captains.put(captain.getId(), captain);
        return captain;
    }

    public Captain registerExistingCaptain(String name,
                                           String phone,
                                           Location location,
                                           Vehicle vehicle,
                                           double maxPreferredTripKm,
                                           int pastRatingCount,
                                           int pastRatingTotal,
                                           Money openingDues) {
        Captain captain = new Captain(
                name, phone, location, vehicle, maxPreferredTripKm, pastRatingCount, pastRatingTotal, openingDues);
        captains.put(captain.getId(), captain);
        return captain;
    }

    public void verifyKyc(Captain captain) {
        captain.verifyKyc();
    }

    public void goOnline(Captain captain, Location location, LocalDateTime at) throws CaptainNotEligibleException {
        captain.goOnline(location, at);
    }

    public void goOffline(Captain captain) throws CaptainBusyException {
        captain.goOffline();
    }

    public Captain findById(String id) {
        Captain captain = captains.get(id);
        if (captain == null) {
            throw new IllegalArgumentException("Unknown captain id: " + id);
        }
        return captain;
    }

    public List<Captain> getAllCaptains() {
        return Collections.unmodifiableList(new ArrayList<>(captains.values()));
    }

    public List<Captain> findFreeCaptainsNear(VehicleType type, Location pickup, double radiusKm, LocalDateTime now) {
        List<Captain> result = new ArrayList<>();
        for (Captain captain : captains.values()) {
            if (captain.getStatus().canReceiveOffers()
                    && captain.isFreeAt(now)
                    && captain.getVehicle().getType() == type
                    && captain.getLocation().isWithinKm(pickup, radiusKm)) {
                result.add(captain);
            }
        }
        return result;
    }
}
