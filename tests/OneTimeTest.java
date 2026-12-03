package style.spacedragon.repeatremind;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** One-time reminders: playing once, Old, renewal times and validation; plain JDK, no Android. */
public final class OneTimeTest {
    private static final ZoneId UTC = ZoneId.of("UTC"), NEW_YORK = ZoneId.of("America/New_York");
    private static int assertions;

    public static void main(String[] args) {
        playsOnce();
        renewal();
        validation();
        System.out.println("PASS: " + assertions + " one-time reminder assertions");
    }

    private static void playsOnce() {
        List<OneTime> all = new ArrayList<>();
        OneTime early = reminder(1, "2026-12-03T09:00:00Z"), late = reminder(2, "2026-12-04T09:00:00Z");
        all.add(late); all.add(early);
        check(OneTime.nextAlarm(all) == at("2026-12-03T09:00:00Z"), "The earliest waiting reminder sets the alarm");
        check(OneTime.due(all, at("2026-12-03T08:59:59Z")).isEmpty(), "Nothing plays early");
        List<OneTime> due = OneTime.due(all, at("2026-12-03T09:00:00Z"));
        check(due.size() == 1 && due.get(0) == early && early.old && !late.old, "A due reminder plays and moves to Old");
        check(OneTime.due(all, at("2026-12-03T10:00:00Z")).isEmpty(), "It plays only once");
        check(OneTime.nextAlarm(all) == at("2026-12-04T09:00:00Z"), "Old reminders need no alarm");
        List<OneTime> overdue = OneTime.due(all, at("2026-12-10T00:00:00Z"));
        check(overdue.size() == 1 && late.old, "A long-overdue reminder still plays once, late");
        check(OneTime.nextAlarm(all) == Long.MAX_VALUE, "No alarm once all are old");
    }

    private static void renewal() {
        check(OneTime.renewalTime(at("2026-12-01T09:00:00Z"), at("2026-12-03T08:00:00Z"), UTC) == at("2026-12-03T09:00:00Z"),
                "Renewal suggests today at the same time while it is still ahead");
        check(OneTime.renewalTime(at("2026-12-01T09:00:00Z"), at("2026-12-03T09:00:00Z"), UTC) == at("2026-12-04T09:00:00Z"),
                "or tomorrow once it has passed");
        // 9:00 in New York keeps its clock time across the DST change (EDT on Oct 31, EST from Nov 1).
        check(OneTime.renewalTime(at("2026-10-31T13:00:00Z"), at("2026-11-03T12:00:00Z"), NEW_YORK) == at("2026-11-03T14:00:00Z"),
                "Renewal keeps the clock time across daylight saving");
        OneTime old = reminder(3, "2026-12-01T09:00:00Z"); old.old = true;
        old.renew(at("2026-12-05T09:00:00Z"), at("2026-12-03T00:00:00Z"));
        check(!old.old && old.at == at("2026-12-05T09:00:00Z"), "Renew sets the new time and leaves Old");
        try { old.renew(at("2026-12-02T09:00:00Z"), at("2026-12-03T00:00:00Z")); throw new AssertionError("Renewed into the past"); }
        catch (IllegalArgumentException expected) { assertions++; }
        OneTime copy = old.copy();
        copy.title = "Changed";
        check(!old.title.equals("Changed") && copy.at == old.at && copy.id == old.id, "Copies are independent");
    }

    private static void validation() {
        OneTime ok = reminder(4, "2026-12-05T09:00:00Z");
        ok.validate(); assertions++;
        invalid(reminder(5, "2026-12-05T09:00:00Z"), r -> r.title = " ", "Blank title");
        invalid(reminder(6, "2026-12-05T09:00:00Z"), r -> r.title = "x".repeat(OneTime.MAX_TITLE + 1), "Long title");
        invalid(reminder(7, "2026-12-05T09:00:00Z"), r -> r.text = "x".repeat(OneTime.MAX_TEXT + 1), "Long text");
        invalid(reminder(8, "2026-12-05T09:00:00Z"), r -> r.at = 0, "No time");
    }

    private static void invalid(OneTime reminder, java.util.function.Consumer<OneTime> change, String message) {
        change.accept(reminder);
        try { reminder.validate(); throw new AssertionError(message + " accepted"); }
        catch (IllegalArgumentException expected) { assertions++; }
    }

    private static OneTime reminder(int id, String when) {
        OneTime reminder = new OneTime();
        reminder.id = id; reminder.title = "Reminder " + id; reminder.at = at(when);
        return reminder;
    }

    private static long at(String value) { return Instant.parse(value).toEpochMilli(); }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
}
