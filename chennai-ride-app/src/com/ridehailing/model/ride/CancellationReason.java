package com.ridehailing.model.ride;

import java.util.Objects;

public enum CancellationReason {
    CUSTOMER_CHANGED_PLANS("Customer changed plans", Party.CUSTOMER),
    CUSTOMER_NO_SHOW("Customer did not show up at pickup", Party.CAPTAIN),
    OTP_FAILED("Three incorrect OTP attempts", Party.SYSTEM),
    NO_CAPTAIN_AVAILABLE("No eligible captain available", Party.SYSTEM);

    public enum Party {
        CUSTOMER,
        CAPTAIN,
        SYSTEM
    }

    private final String description;
    private final Party allowedParty;

    CancellationReason(String description, Party allowedParty) {
        this.description = description;
        this.allowedParty = allowedParty;
    }

    public String getDescription() {
        return description;
    }

    public Party getAllowedParty() {
        return allowedParty;
    }

    public boolean isAllowedFor(Party party) {
        Objects.requireNonNull(party, "Party cannot be null");
        return this.allowedParty == party;
    }
}
