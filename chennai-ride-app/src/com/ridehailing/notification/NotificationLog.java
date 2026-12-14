package com.ridehailing.notification;

import com.ridehailing.model.user.User;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Stores every notification delivered during the day so it can be queried or printed per user.
 */
public final class NotificationLog {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    public static final class Entry {
        private final LocalDateTime timestamp;
        private final String channel;
        private final String userId;
        private final String userName;
        private final RideEvent event;
        private final String message;

        public Entry(LocalDateTime timestamp, String channel, User recipient, RideEvent event, String message) {
            this.timestamp = timestamp;
            this.channel = channel;
            this.userId = recipient.getId();
            this.userName = recipient.getName();
            this.event = event;
            this.message = message;
        }

        public String getChannel() {
            return channel;
        }

        public String getUserId() {
            return userId;
        }

        public RideEvent getEvent() {
            return event;
        }

        public String getMessage() {
            return message;
        }

        @Override
        public String toString() {
            return String.format("[%s] %-8s -> %s (%s) [%s]: %s",
                    timestamp.format(TIME_FMT), channel, userName, userId, event, message);
        }
    }

    private final List<Entry> allEntries = new ArrayList<>();
    private final Map<String, List<Entry>> byUser = new LinkedHashMap<>();

    public void record(LocalDateTime timestamp, String channel, User recipient, RideEvent event, String message) {
        Entry entry = new Entry(timestamp, channel, recipient, event, message);
        allEntries.add(entry);
        byUser.computeIfAbsent(recipient.getId(), k -> new ArrayList<>()).add(entry);
    }

    public List<Entry> getAllEntries() {
        return Collections.unmodifiableList(allEntries);
    }

    public List<Entry> getEntriesForUser(String userId) {
        return Collections.unmodifiableList(byUser.getOrDefault(userId, List.of()));
    }
}
