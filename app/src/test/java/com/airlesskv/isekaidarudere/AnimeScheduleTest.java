package com.airlesskv.isekaidarudere;

import com.airlesskv.isekaidarudere.calendar.AnimeSchedule;
import com.airlesskv.isekaidarudere.data.local.AnimeEntity;

import org.junit.Test;

import static org.junit.Assert.*;

public class AnimeScheduleTest {

    @Test
    public void parsesValidAndRejectsInvalidDates() {
        int[] ymd = AnimeSchedule.parseYmd("2026-10-04");
        assertNotNull(ymd);
        assertEquals(2026, ymd[0]);
        assertEquals(9, ymd[1]); // 0-based October
        assertEquals(4, ymd[2]);

        assertNull(AnimeSchedule.parseYmd("2026-10"));
        assertNull(AnimeSchedule.parseYmd(""));
        assertNull(AnimeSchedule.parseYmd(null));

        assertTrue(AnimeSchedule.parseIsoUtcMillis("2026-10-04T15:30:00Z") > 0);
        assertEquals(-1L, AnimeSchedule.parseIsoUtcMillis("bad-date"));
    }

    @Test
    public void prefersFutureNextEpisodeOverPremiereDate() {
        AnimeEntity entity = new AnimeEntity("fall-2026::mal-1", "mal-1", "fall-2026");
        entity.titleEnglish = "Future Isekai";
        entity.format = "TV";
        entity.premieredOn = "2020-01-01";
        entity.nextAiringAt = "2099-12-31T12:00:00Z";
        entity.nextEpisode = 7;

        AnimeSchedule.ScheduledAnime item = AnimeSchedule.extractUpcoming(entity, 1_000_000L);
        assertNotNull(item);
        assertTrue(item.isNextEpisode);
        assertEquals(Integer.valueOf(7), item.nextEpisode);
    }
}
