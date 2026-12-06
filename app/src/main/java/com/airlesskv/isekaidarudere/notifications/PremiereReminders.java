package com.airlesskv.isekaidarudere.notifications;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.text.format.DateUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.airlesskv.isekaidarudere.MainActivity;
import com.airlesskv.isekaidarudere.R;
import com.airlesskv.isekaidarudere.calendar.AnimeSchedule;
import com.airlesskv.isekaidarudere.data.local.AnimeDatabase;
import com.airlesskv.isekaidarudere.data.local.AnimeEntity;

import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Day-before and same-day reminders for anime premieres and next airing episodes.
 * Runs offline every 12 hours against cached Room entries.
 */
public final class PremiereReminders {

    public static final String CHANNEL_REMINDERS = "isekai_reminders";
    public static final String KEY_ENABLED = "notify_reminders";

    private static final String WORK_NAME = "isekai_premiere_reminders";
    private static final String PREFS = "isekai_prefs";
    private static final String KEY_SENT = "premiere_reminders_sent";
    private static final String TAG = "PremiereReminders";

    private static final int EARLIEST_HOUR = 6;
    private static final int LATEST_HOUR = 22;

    private PremiereReminders() {}

    public static void schedule(Context context) {
        PeriodicWorkRequest req = new PeriodicWorkRequest.Builder(
                ReminderWorker.class, 12, TimeUnit.HOURS).build();
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, req);
    }

    public static class ReminderWorker extends Worker {
        public ReminderWorker(@NonNull Context context, @NonNull WorkerParameters params) {
            super(context, params);
        }

        @NonNull
        @Override
        public Result doWork() {
            check(getApplicationContext());
            return Result.success();
        }
    }

    public static void check(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(KEY_ENABLED, true)) return;
        if (!IsekaiNotifications.hasPermission(context)) return;

        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (hour < EARLIEST_HOUR || hour >= LATEST_HOUR) return;

        IsekaiNotifications.createChannels(context);

        List<AnimeEntity> entries;
        try {
            entries = AnimeDatabase.getInstance(context).animeDao().getWithSchedule();
        } catch (Exception e) {
            Log.w(TAG, "Couldn't read anime entries for reminders", e);
            return;
        }

        Set<String> sent = new HashSet<>(prefs.getStringSet(KEY_SENT, new HashSet<>()));
        long today = AnimeSchedule.todayMillis();
        long tomorrow = today + DateUtils.DAY_IN_MILLIS;
        long now = System.currentTimeMillis();

        String todayTag = dateTag(today);
        String tomorrowTag = dateTag(tomorrow);
        boolean changed = sent.removeIf(k -> !k.contains("|" + todayTag + "|")
                && !k.contains("|" + tomorrowTag + "|"));

        for (AnimeEntity a : entries) {
            AnimeSchedule.ScheduledAnime item = AnimeSchedule.extractUpcoming(a, now);
            if (item == null) continue;

            long dayStart = item.startDayMillis();
            String when;
            if (dayStart == tomorrow) when = "Tomorrow";
            else if (dayStart == today) when = "Today";
            else continue;

            String key = item.id + "|" + dateTag(dayStart) + "|" + when;
            if (sent.contains(key)) continue;

            show(context, item, when, key.hashCode());
            sent.add(key);
            changed = true;
        }

        if (changed) prefs.edit().putStringSet(KEY_SENT, sent).apply();
    }

    private static String dateTag(long localMidnight) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(localMidnight);
        return c.get(Calendar.YEAR) + "-" + (c.get(Calendar.MONTH) + 1) + "-" + c.get(Calendar.DAY_OF_MONTH);
    }

    @SuppressWarnings("MissingPermission")
    private static void show(Context context, AnimeSchedule.ScheduledAnime item, String when, int id) {
        String prefix = item.isNextEpisode && item.nextEpisode != null
                ? when + " (Ep " + item.nextEpisode + "): "
                : when + " premiere: ";
        String title = prefix + item.title;
        String text = item.isekaiType + " • " + item.format
                + (!item.studio.isEmpty() ? " • " + item.studio : "");

        Intent open = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openApp = PendingIntent.getActivity(context, id, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder b = new NotificationCompat.Builder(context, CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(context.getColor(R.color.brand_primary))
                .setContentTitle("📅 " + title)
                .setContentText(text)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(openApp);

        if (item.url != null && !item.url.isEmpty()) {
            PendingIntent mal = PendingIntent.getActivity(context, id + 1,
                    new Intent(Intent.ACTION_VIEW, Uri.parse(item.url)),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            b.addAction(0, "Open on MAL", mal);
        }

        try {
            NotificationManagerCompat.from(context).notify(id, b.build());
        } catch (SecurityException ignored) {
        }
    }
}
