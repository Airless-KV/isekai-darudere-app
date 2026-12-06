package com.airlesskv.isekaidarudere.calendar;

import android.text.format.DateUtils;

import com.airlesskv.isekaidarudere.data.local.AnimeEntity;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Extracts upcoming premiere dates and next airing episode timestamps from
 * cached seasonal anime entries. Shared by the Schedule tab and PremiereReminders.
 */
public final class AnimeSchedule {

    private AnimeSchedule() {}

    public static class ScheduledAnime {
        public String id;
        public String title;
        public String studio;
        public String format;
        public String isekaiType;
        public String url;
        public String synopsis;
        public String broadcastDay;
        public Integer nextEpisode;
        public boolean isNextEpisode;
        public long eventMillis;
        public int y, m, d; // local date (0-based month)

        public long startDayMillis() {
            return localMillis(y, m, d);
        }

        public long endDayMillisExclusive() {
            return startDayMillis() + DateUtils.DAY_IN_MILLIS;
        }
    }

    public static long localMillis(int y, int m, int d) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, m, d, 0, 0, 0);
        return c.getTimeInMillis();
    }

    public static long utcMillis(int y, int m, int d) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        c.clear();
        c.set(y, m, d, 0, 0, 0);
        return c.getTimeInMillis();
    }

    public static long todayMillis() {
        Calendar c = Calendar.getInstance();
        return localMillis(c.get(Calendar.YEAR), c.get(Calendar.MONTH),
                c.get(Calendar.DAY_OF_MONTH));
    }

    /** Parses an ISO-8601 UTC timestamp like "2026-10-04T15:30:00Z". Returns -1 if invalid. */
    public static long parseIsoUtcMillis(String iso) {
        if (iso == null || iso.trim().isEmpty()) return -1L;
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
        try {
            Date parsed = fmt.parse(iso.trim());
            return parsed != null ? parsed.getTime() : -1L;
        } catch (ParseException e) {
            return -1L;
        }
    }

    /** Parses "YYYY-MM-DD" into [year, 0-based month, day], or null if incomplete/invalid. */
    public static int[] parseYmd(String ymd) {
        if (ymd == null) return null;
        String clean = ymd.trim();
        String[] parts = clean.split("-");
        if (parts.length != 3) return null;
        try {
            int y = Integer.parseInt(parts[0]);
            int m = Integer.parseInt(parts[1]) - 1;
            int d = Integer.parseInt(parts[2]);
            if (y < 1970 || m < 0 || m > 11 || d < 1 || d > 31) return null;
            return new int[]{y, m, d};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Builds a scheduled item for an anime if it has an upcoming next episode or
     * a premiere date on/after today.
     */
    public static ScheduledAnime extractUpcoming(AnimeEntity a, long nowMillis) {
        if (a == null) return null;
        long today = todayMillis();

        long nextAirMs = parseIsoUtcMillis(a.nextAiringAt);
        if (nextAirMs > nowMillis) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(nextAirMs);
            return buildItem(a,
                    c.get(Calendar.YEAR),
                    c.get(Calendar.MONTH),
                    c.get(Calendar.DAY_OF_MONTH),
                    nextAirMs,
                    true);
        }

        int[] ymd = parseYmd(a.premieredOn);
        if (ymd != null) {
            long start = localMillis(ymd[0], ymd[1], ymd[2]);
            if (start + DateUtils.DAY_IN_MILLIS > today) {
                return buildItem(a, ymd[0], ymd[1], ymd[2], start, false);
            }
        }
        return null;
    }

    /** Extracts premiere date regardless of whether it is in the past or future (for reminders/detail). */
    public static ScheduledAnime extractAnyPremiereOrAiring(AnimeEntity a, long nowMillis) {
        if (a == null) return null;
        long nextAirMs = parseIsoUtcMillis(a.nextAiringAt);
        if (nextAirMs > nowMillis) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(nextAirMs);
            return buildItem(a,
                    c.get(Calendar.YEAR),
                    c.get(Calendar.MONTH),
                    c.get(Calendar.DAY_OF_MONTH),
                    nextAirMs,
                    true);
        }
        int[] ymd = parseYmd(a.premieredOn);
        if (ymd != null) {
            return buildItem(a, ymd[0], ymd[1], ymd[2],
                    localMillis(ymd[0], ymd[1], ymd[2]), false);
        }
        return null;
    }

    private static ScheduledAnime buildItem(AnimeEntity a, int y, int m, int d,
                                            long eventMillis, boolean isNextEpisode) {
        ScheduledAnime item = new ScheduledAnime();
        item.id = a.id;
        item.title = a.displayTitle();
        item.studio = a.studio != null ? a.studio : "";
        item.format = a.format != null ? a.format : "TV";
        item.isekaiType = a.isekaiTypeLabel();
        item.url = a.primaryUrl();
        item.synopsis = a.synopsis != null ? a.synopsis : "";
        item.broadcastDay = a.broadcastDay != null ? a.broadcastDay : "";
        item.nextEpisode = a.nextEpisode;
        item.isNextEpisode = isNextEpisode;
        item.eventMillis = eventMillis;
        item.y = y;
        item.m = m;
        item.d = d;
        return item;
    }
}
