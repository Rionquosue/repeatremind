package style.spacedragon.repeatremind;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A reminder that plays once at a set time, then moves to Old, where Renew sets it for a new time.
 * Independent of Android for deterministic tests.
 */
final class OneTime {
    static final int MAX_TITLE = 200, MAX_TEXT = 1000;

    int id;
    String title = "";
    /** The notification text; the title is used when empty. */
    String text = "";
    /** When it plays, in epoch milliseconds. */
    long at;
    /** Played, so it waits under Old until renewed. */
    boolean old;
    /** Plays the chosen sound at alarm volume, as task reminders do. */
    boolean audible;
    String sound = "";

    OneTime copy() {
        OneTime copy = new OneTime();
        copy.id = id; copy.title = title; copy.text = text; copy.at = at; copy.old = old;
        copy.audible = audible; copy.sound = sound;
        return copy;
    }

    void validate() {
        if (title == null || title.trim().isEmpty()) throw new IllegalArgumentException("Enter a title");
        if (title.length() > MAX_TITLE) throw new IllegalArgumentException("Use " + MAX_TITLE + " characters or fewer for the title");
        if (text != null && text.length() > MAX_TEXT) throw new IllegalArgumentException("Use " + MAX_TEXT + " characters or fewer for the text");
        if (at <= 0) throw new IllegalArgumentException("Choose a date and time");
    }

    /** Sets it for a new time, which must still be ahead, and moves it out of Old. */
    void renew(long newAt, long now) {
        if (newAt <= now) throw new IllegalArgumentException("Choose a time that has not passed yet");
        at = newAt;
        old = false;
    }

    /** The same clock time on the first day it is still ahead: the suggested time for a renewal. */
    static long renewalTime(long previous, long now, ZoneId zone) {
        ZonedDateTime last = Instant.ofEpochMilli(previous).atZone(zone);
        ZonedDateTime next = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
                .atTime(last.toLocalTime()).atZone(zone);
        if (!next.toInstant().isAfter(Instant.ofEpochMilli(now))) next = next.plusDays(1);
        return next.toInstant().toEpochMilli();
    }

    /** Moves every reminder that is due, even long overdue, to Old and returns them, so each plays once. */
    static List<OneTime> due(List<OneTime> all, long now) {
        List<OneTime> due = new ArrayList<>();
        for (OneTime reminder : all) {
            if (!reminder.old && reminder.at <= now) {
                reminder.old = true;
                due.add(reminder);
            }
        }
        return due;
    }

    /** The earliest reminder still to play, or Long.MAX_VALUE when none is waiting. */
    static long nextAlarm(List<OneTime> all) {
        long next = Long.MAX_VALUE;
        for (OneTime reminder : all) if (!reminder.old) next = Math.min(next, reminder.at);
        return next;
    }
}
