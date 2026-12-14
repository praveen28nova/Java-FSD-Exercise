package com.ridehailing.service;

import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.ride.RideStatus;
import com.ridehailing.model.user.Customer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class CustomerService {

    private final Map<String, Customer> customers = new LinkedHashMap<>();

    public Customer registerCustomer(String name, String phone, Location location, String upiId) {
        return registerCustomer(name, phone, location, upiId, Money.ZERO);
    }

    public Customer registerCustomer(String name,
                                     String phone,
                                     Location location,
                                     String upiId,
                                     Money initialWalletBalance) {
        Customer customer = new Customer(name, phone, location, upiId, initialWalletBalance);
        customers.put(customer.getId(), customer);
        return customer;
    }

    public Customer findById(String id) {
        Customer customer = customers.get(id);
        if (customer == null) {
            throw new IllegalArgumentException("Unknown customer id: " + id);
        }
        return customer;
    }

    public List<Customer> getAllCustomers() {
        return Collections.unmodifiableList(new ArrayList<>(customers.values()));
    }

    public boolean hasActiveRide(Customer customer) {
        Objects.requireNonNull(customer, "Customer cannot be null");
        for (Ride ride : customer.getRideHistory()) {
            if (ride.getStatus().isActive()) {
                return true;
            }
        }
        return false;
    }

    public boolean hasPaymentPendingRide(Customer customer) {
        Objects.requireNonNull(customer, "Customer cannot be null");
        for (Ride ride : customer.getRideHistory()) {
            if (ride.getStatus() == RideStatus.PAYMENT_PENDING) {
                return true;
            }
        }
        return false;
    }
}
