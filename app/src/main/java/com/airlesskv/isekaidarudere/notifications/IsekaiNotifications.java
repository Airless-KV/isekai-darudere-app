package com.airlesskv.isekaidarudere.notifications;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.airlesskv.isekaidarudere.MainActivity;
import com.airlesskv.isekaidarudere.R;
import com.airlesskv.isekaidarudere.data.local.AnimeEntity;

import java.util.Collections;
import java.util.List;

/**
 * Phone notifications for newly published seasonal isekai entries.
 */
public final class IsekaiNotifications {

    public static final String CHANNEL_RELEASES = "isekai_releases";
    private static final int ID_SUMMARY = 1000;

    private static final String PREFS = "isekai_prefs";
    public static final String KEY_RELEASES_ENABLED = "notify_releases";

    private IsekaiNotifications() {}

    public static void createChannels(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm == null) return;

        NotificationChannel releases = new NotificationChannel(
                CHANNEL_RELEASES, "Seasonal releases", NotificationManager.IMPORTANCE_DEFAULT);
        releases.setDescription("Alerts when a new seasonal isekai release or unseen entry lands");

        NotificationChannel reminders = new NotificationChannel(
                PremiereReminders.CHANNEL_REMINDERS, "Premiere & airing reminders",
                NotificationManager.IMPORTANCE_DEFAULT);
        reminders.setDescription("Day-before and same-day alerts for premieres and next episodes");

        nm.createNotificationChannel(releases);
        nm.createNotificationChannel(reminders);
    }

    public static boolean hasPermission(Context context) {
        if (Build.VERSION.SDK_INT < 33) return true;
        return context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean releasesEnabled(Context c) {
        return prefs(c).getBoolean(KEY_RELEASES_ENABLED, true);
    }

    public static void notifyNewEntries(Context context, List<AnimeEntity> entries, String seasonTitle) {
        if (entries == null || entries.isEmpty() || !hasPermission(context) || !releasesEnabled(context)) {
            return;
        }
        createChannels(context);

        if (entries.size() == 1) {
            AnimeEntity a = entries.get(0);
            String title = "New " + (seasonTitle != null && !seasonTitle.isEmpty() ? seasonTitle + " " : "")
                    + "isekai: " + a.displayTitle();
            String body = a.isekaiTypeLabel()
                    + (a.format != null && !a.format.isEmpty() ? " • " + a.format : "")
                    + (a.studio != null && !a.studio.isEmpty() ? " • " + a.studio : "");
            NotificationCompat.Builder b = new NotificationCompat.Builder(context, CHANNEL_RELEASES)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setColor(context.getColor(R.color.brand_primary))
                    .setContentTitle(title)
                    .setContentText(body)
                    .setAutoCancel(true)
                    .setContentIntent(openAppIntent(context, ID_SUMMARY));
            String url = a.primaryUrl();
            if (!url.isEmpty()) {
                PendingIntent malIntent = PendingIntent.getActivity(
                        context, ("mal-" + a.id).hashCode(),
                        new Intent(Intent.ACTION_VIEW, Uri.parse(url)),
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                b.addAction(0, "Open on MAL", malIntent);
            }
            post(context, ID_SUMMARY, b);
            return;
        }

        NotificationCompat.InboxStyle inbox = new NotificationCompat.InboxStyle();
        int shown = 0;
        for (AnimeEntity a : entries) {
            if (shown++ == 5) break;
            inbox.addLine(a.displayTitle() + " (" + a.isekaiTypeLabel() + ")");
        }
        if (entries.size() > 5) {
            inbox.setSummaryText("+" + (entries.size() - 5) + " more in Isekai Darudere");
        }

        String label = (seasonTitle != null && !seasonTitle.isEmpty() ? seasonTitle + ": " : "")
                + entries.size() + " new isekai entries";
        NotificationCompat.Builder b = new NotificationCompat.Builder(context, CHANNEL_RELEASES)
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(context.getColor(R.color.brand_primary))
                .setContentTitle(label)
                .setContentText(entries.get(0).displayTitle() + " and more")
                .setStyle(inbox.setBigContentTitle(label))
                .setNumber(entries.size())
                .setAutoCancel(true)
                .setContentIntent(openAppIntent(context, ID_SUMMARY));
        post(context, ID_SUMMARY, b);
    }

    public static void sendTest(Context context) {
        AnimeEntity sample = new AnimeEntity("test-isekai-1", "test-isekai-1", "test");
        sample.titleEnglish = "Re:Zero kara Hajimeru Isekai Seikatsu (Sample)";
        sample.format = "TV";
        sample.studio = "White Fox";
        sample.isekaiType = "standard";
        sample.malUrl = "https://myanimelist.net";
        notifyNewEntries(context, Collections.singletonList(sample), "Seasonal Drop");
    }

    private static PendingIntent openAppIntent(Context context, int requestCode) {
        Intent i = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(context, requestCode, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    @SuppressWarnings("MissingPermission")
    private static void post(Context context, int id, NotificationCompat.Builder b) {
        if (!hasPermission(context)) return;
        try {
            NotificationManagerCompat.from(context).notify(id, b.build());
        } catch (SecurityException ignored) {
        }
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
