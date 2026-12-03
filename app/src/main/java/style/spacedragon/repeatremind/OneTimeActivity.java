package style.spacedragon.repeatremind;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.media.RingtoneManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Adds, edits or renews a one-time reminder: title, text, date and time, and an optional alarm sound. Renewing an
 * old one suggests the same time on the next day it is still ahead.
 */
public final class OneTimeActivity extends BaseActivity {
    private static final int PICK_SOUND = 1;
    private OneTime reminder;
    private boolean existing;
    private EditText title, text;
    private Button date, time, soundButton;
    private Switch audibleSwitch;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        try {
            int id = getIntent().getIntExtra("once_id", 0);
            OneTime saved = id == 0 ? null : new TaskStore(this).oneTimes().stream()
                    .filter(r -> r.id == id).findFirst().orElse(null);
            if (id != 0 && saved == null) { finish(); return; }
            existing = saved != null;
            reminder = saved == null ? new OneTime() : saved.copy();
            if (state != null) {
                reminder.title = state.getString("title", reminder.title);
                reminder.text = state.getString("text", reminder.text);
                reminder.at = state.getLong("at", reminder.at);
                reminder.audible = state.getBoolean("audible", reminder.audible);
                reminder.sound = state.getString("sound", reminder.sound);
            } else if (reminder.old || reminder.at == 0) {
                long now = System.currentTimeMillis();
                // New: an hour from now on the hour. Old: the same time on the next day it is ahead.
                reminder.at = reminder.at == 0
                        ? ZonedDateTime.now().plusHours(1).withMinute(0).withSecond(0).withNano(0).toInstant().toEpochMilli()
                        : OneTime.renewalTime(reminder.at, now, zone());
            }
            render();
        } catch (RuntimeException e) {
            failOpen("This reminder could not be opened.");
        }
    }

    private boolean renewing() { return existing && reminder.old; }

    private void render() {
        LinearLayout root = column();
        root.addView(header(renewing() ? "Renew reminder" : existing ? "Edit reminder" : "One-time reminder",
                button("Cancel", this::finish)));
        ScrollView scroll = new ScrollView(this);
        LinearLayout form = column();
        form.setPadding(dp(24), 0, dp(24), dp(24));
        scroll.addView(form);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        form.addView(label("Title"));
        title = input("e.g. Call the dentist", reminder.title, OneTime.MAX_TITLE, false);
        form.addView(title);
        form.addView(label("Notification text"));
        text = input("Defaults to the title", reminder.text, OneTime.MAX_TEXT, true);
        form.addView(text);
        form.addView(label("When"));
        date = button("", this::pickDate);
        form.addView(date);
        time = button("", this::pickTime);
        LinearLayout.LayoutParams spaced = new LinearLayout.LayoutParams(-1, -2);
        spaced.topMargin = dp(8);
        form.addView(time, spaced);
        showWhen();

        audibleSwitch = new Switch(this);
        audibleSwitch.setText(R.string.audible_alarm); audibleSwitch.setTextColor(palette.text);
        audibleSwitch.setMinHeight(dp(72)); audibleSwitch.setChecked(reminder.audible);
        form.addView(audibleSwitch);
        soundButton = button(soundLabel(), this::pickSound);
        soundButton.setVisibility(reminder.audible ? View.VISIBLE : View.GONE);
        form.addView(soundButton);
        audibleSwitch.setOnCheckedChangeListener((button, checked) -> {
            reminder.audible = checked;
            soundButton.setVisibility(checked ? View.VISIBLE : View.GONE);
        });

        root.addView(actions(existing ? "Delete" : null, this::confirmDelete,
                renewing() ? "Renew" : "Save reminder", this::save));
        install(root);
    }

    private ZonedDateTime when() { return Instant.ofEpochMilli(reminder.at).atZone(zone()); }

    private void showWhen() {
        date.setText(when().format(DateTimeFormatter.ofPattern("EEEE, MMMM d, uuuu")));
        time.setText(when().format(timeFormat()));
    }

    private void pickDate() {
        ZonedDateTime current = when();
        DatePickerDialog dialog = new DatePickerDialog(this, (picker, year, month, day) -> {
            reminder.at = LocalDate.of(year, month + 1, day).atTime(current.toLocalTime()).atZone(zone())
                    .toInstant().toEpochMilli();
            showWhen();
        }, current.getYear(), current.getMonthValue() - 1, current.getDayOfMonth());
        dialog.getDatePicker().setMinDate(LocalDate.now(zone()).atStartOfDay(zone()).toInstant().toEpochMilli());
        dialog.show();
    }

    private void pickTime() {
        ZonedDateTime current = when();
        new TimePickerDialog(this, (picker, hour, minute) -> {
            reminder.at = current.toLocalDate().atTime(LocalTime.of(hour, minute)).atZone(zone()).toInstant().toEpochMilli();
            showWhen();
        }, current.getHour(), current.getMinute(), android.text.format.DateFormat.is24HourFormat(this)).show();
    }

    /** Android's own sound picker, listing alarm and notification sounds; the default is the alarm sound. */
    private void pickSound() {
        Intent pick = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM | RingtoneManager.TYPE_NOTIFICATION)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Reminder sound")
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Settings.System.DEFAULT_ALARM_ALERT_URI)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, TaskSounds.uri(reminder.sound));
        try { startActivityForResult(pick, PICK_SOUND); }
        catch (android.content.ActivityNotFoundException e) { message("This device has no sound picker"); }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_SOUND || result != RESULT_OK || data == null) return;
        android.net.Uri picked = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
        reminder.sound = picked == null || picked.equals(Settings.System.DEFAULT_ALARM_ALERT_URI) ? "" : picked.toString();
        if (soundButton != null) soundButton.setText(soundLabel());
    }

    private String soundLabel() { return "Sound: " + TaskSounds.title(this, TaskSounds.uri(reminder.sound)); }

    private void capture() {
        reminder.title = title.getText().toString().trim();
        reminder.text = text.getText().toString().trim();
        reminder.audible = audibleSwitch.isChecked();
    }

    private void save() {
        if (isFinishing()) return; // A second queued tap.
        capture();
        if (reminder.title.isEmpty()) { title.setError("Enter a title"); title.requestFocus(); return; }
        if (reminder.at <= System.currentTimeMillis()) { message("Choose a time that has not passed yet"); return; }
        try {
            reminder.validate();
            Reminders.update(this, false, (data, now) -> {
                OneTime current;
                if (!existing) {
                    current = new OneTime(); current.id = new TaskStore(this).nextOnceId(data.once); data.once.add(current);
                } else {
                    current = data.oneTime(reminder.id);
                    if (current == null) throw new IllegalStateException("This reminder was deleted while it was being edited");
                }
                current.title = reminder.title; current.text = reminder.text;
                current.audible = reminder.audible; current.sound = reminder.sound;
                current.renew(reminder.at, now.toEpochMilli()); // Sets the time, and moves an old one back.
                data.onceChanged = true;
                Reminders.clear(this, Reminders.onceNotification(current.id));
            });
            finish();
        } catch (IllegalArgumentException e) {
            message(e.getMessage());
        } catch (RuntimeException e) { error(e); }
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this).setTitle("Delete this reminder?").setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (dialog, which) -> {
                    try {
                        Reminders.update(this, false, (data, now) -> {
                            data.once.removeIf(r -> r.id == reminder.id);
                            data.onceChanged = true;
                            Reminders.clear(this, Reminders.onceNotification(reminder.id));
                        });
                        finish();
                    } catch (RuntimeException e) { error(e); }
                }).show();
    }

    private static ZoneId zone() { return ZoneId.systemDefault(); }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (title == null) return;
        capture();
        state.putString("title", reminder.title); state.putString("text", reminder.text);
        state.putLong("at", reminder.at); state.putBoolean("audible", reminder.audible);
        state.putString("sound", reminder.sound);
    }
}
