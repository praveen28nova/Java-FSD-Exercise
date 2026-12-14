package com.ridehailing.model.ride;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

public final class TimelineEntry {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final LocalDateTime timestamp;
    private final RideStatus status;
    private final String note;

    public TimelineEntry(LocalDateTime timestamp, RideStatus status, String note) {
        this.timestamp = Objects.requireNonNull(timestamp, "Timestamp cannot be null");
        this.status = Objects.requireNonNull(status, "Status cannot be null");
        this.note = note == null ? "" : note.trim();
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public RideStatus getStatus() {
        return status;
    }

    public String getNote() {
        return note;
    }

    @Override
    public String toString() {
        return "[" + timestamp.format(TIME_FMT) + "] " + status.getLabel()
                + (note.isEmpty() ? "" : " - " + note);
    }
}
