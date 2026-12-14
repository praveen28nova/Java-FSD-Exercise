package com.ridehailing.time;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Deterministic simulated clock so every run produces identical timestamps and output.
 */
public final class SimulatedClock {
    private LocalDateTime currentTime;

    public SimulatedClock(LocalDateTime initialTime) {
        this.currentTime = Objects.requireNonNull(initialTime, "Initial time cannot be null");
    }

    public LocalDateTime now() {
        return currentTime;
    }

    public LocalDateTime advanceMinutes(long minutes) {
        if (minutes < 0) {
            throw new IllegalArgumentException("Minutes to advance cannot be negative: " + minutes);
        }
        currentTime = currentTime.plusMinutes(minutes);
        return currentTime;
    }

    public LocalDateTime advanceTo(LocalDateTime target) {
        Objects.requireNonNull(target, "Target time cannot be null");
        if (target.isBefore(currentTime)) {
            throw new IllegalArgumentException(
                    "Simulated clock cannot move backwards from " + currentTime + " to " + target);
        }
        currentTime = target;
        return currentTime;
    }
}
