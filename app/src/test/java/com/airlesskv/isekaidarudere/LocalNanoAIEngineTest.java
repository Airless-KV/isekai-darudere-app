package com.airlesskv.isekaidarudere;

import com.airlesskv.isekaidarudere.ai.LocalNanoAIEngine;
import com.airlesskv.isekaidarudere.data.local.AnimeEntity;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class LocalNanoAIEngineTest {

    private List<AnimeEntity> sampleEntries() {
        AnimeEntity a = new AnimeEntity("fall-2026::mal-1", "mal-1", "fall-2026");
        a.titleEnglish = "Slime Reincarnation S4";
        a.format = "TV";
        a.score = 8.40;
        a.studio = "8bit";
        a.broadcastDay = "Fridays";
        a.isekaiType = "standard";
        a.isSequel = true;
        a.genres = "Action, Fantasy";
        a.synopsis = "Rimuru builds Tempest.";

        AnimeEntity b = new AnimeEntity("fall-2026::mal-2", "mal-2", "fall-2026");
        b.titleEnglish = "Devil Works Retail";
        b.format = "TV";
        b.score = 7.20;
        b.studio = "White Fox";
        b.broadcastDay = "Sundays";
        b.isekaiType = "reverse";
        b.isSequel = false;
        b.genres = "Comedy";
        b.synopsis = "Demon lord gets transported to Tokyo.";

        AnimeEntity c = new AnimeEntity("fall-2026::al-3", "al-3", "fall-2026");
        c.titleEnglish = "Log Out Impossible";
        c.format = "MOVIE";
        c.score = 7.90;
        c.isekaiType = "vrmmo_trapped";
        c.isSequel = false;
        c.synopsis = "Players are trapped inside a death game.";

        return Arrays.asList(a, b, c);
    }

    @Test
    public void detectsAndAnswersOfflineIntents() {
        LocalNanoAIEngine engine = new LocalNanoAIEngine();
        List<AnimeEntity> entries = sampleEntries();

        LocalNanoAIEngine.NanoAIResult rev = engine.processLocalQuery("Any reverse isekai?", entries);
        assertEquals(LocalNanoAIEngine.Intent.REVERSE_ISEKAI, rev.detectedIntent);
        assertTrue(rev.answer.contains("Devil Works Retail"));
        assertEquals(1, rev.sources.size());

        LocalNanoAIEngine.NanoAIResult fri = engine.processLocalQuery("What airs on Fridays?", entries);
        assertEquals(LocalNanoAIEngine.Intent.AIRING_SCHEDULE, fri.detectedIntent);
        assertTrue(fri.answer.contains("Slime Reincarnation S4"));

        LocalNanoAIEngine.NanoAIResult seq = engine.processLocalQuery("Which shows are sequels?", entries);
        assertEquals(LocalNanoAIEngine.Intent.SEQUELS, seq.detectedIntent);
        assertEquals(1, seq.sources.size());

        LocalNanoAIEngine.NanoAIResult vrmmo = engine.processLocalQuery("Any VRMMO trapped shows?", entries);
        assertEquals(LocalNanoAIEngine.Intent.VRMMO, vrmmo.detectedIntent);
        assertTrue(vrmmo.answer.contains("Log Out Impossible"));

        LocalNanoAIEngine.NanoAIResult top = engine.processLocalQuery("Top rated", entries);
        assertEquals(LocalNanoAIEngine.Intent.TOP_RATED, top.detectedIntent);
        assertEquals("Slime Reincarnation S4", top.sources.get(0).displayTitle());

        LocalNanoAIEngine.NanoAIResult search = engine.processLocalQuery("White Fox", entries);
        assertEquals(LocalNanoAIEngine.Intent.SEARCH, search.detectedIntent);
        assertTrue(search.answer.contains("Devil Works Retail"));
    }

    @Test
    public void hybridFallsBackWhenCloudReturnsNull() {
        LocalNanoAIEngine engine = new LocalNanoAIEngine();
        LocalNanoAIEngine.NanoAIResult res = engine.processHybridQuery(
                "Any reverse isekai?",
                sampleEntries(),
                (q, e, h) -> null,
                Collections.emptyList()
        );
        assertTrue(res.isOfflineAnswer);
        assertTrue(res.answer.contains("Devil Works Retail"));
    }
}
