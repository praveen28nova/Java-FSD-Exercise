package com.ridehailing.notification;

import com.ridehailing.model.user.User;
import com.ridehailing.time.SimulatedClock;

import java.util.Objects;

public final class PushNotifier implements Notifier {

    private final NotificationLog log;
    private final SimulatedClock clock;

    public PushNotifier(NotificationLog log, SimulatedClock clock) {
        this.log = Objects.requireNonNull(log, "NotificationLog cannot be null");
        this.clock = Objects.requireNonNull(clock, "Clock cannot be null");
    }

    @Override
    public void notify(User recipient, RideEvent event, String message) {
        log.record(clock.now(), "PUSH", recipient, event, message);
    }
}
