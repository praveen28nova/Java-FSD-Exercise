package com.ridehailing.notification;

import com.ridehailing.model.user.User;
import com.ridehailing.time.SimulatedClock;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * Bonus notifier demonstrating Open/Closed Principle: plugged into RideService without changing a line of it.
 */
public final class WhatsAppNotifier implements Notifier {

    private static final Set<RideEvent> WHATSAPP_EVENTS = EnumSet.of(
            RideEvent.CAPTAIN_ASSIGNED,
            RideEvent.RIDE_COMPLETED,
            RideEvent.PAYMENT_SUCCESS,
            RideEvent.RIDE_CANCELLED
    );

    private final NotificationLog log;
    private final SimulatedClock clock;

    public WhatsAppNotifier(NotificationLog log, SimulatedClock clock) {
        this.log = Objects.requireNonNull(log, "NotificationLog cannot be null");
        this.clock = Objects.requireNonNull(clock, "Clock cannot be null");
    }

    @Override
    public boolean handles(RideEvent event) {
        return WHATSAPP_EVENTS.contains(event);
    }

    @Override
    public void notify(User recipient, RideEvent event, String message) {
        log.record(clock.now(), "WHATSAPP", recipient, event, message);
    }
}
