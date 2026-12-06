package com.airlesskv.isekaidarudere;

import com.airlesskv.isekaidarudere.data.local.AnimeEntity;
import com.airlesskv.isekaidarudere.data.repository.SeasonalDatasetParser;

import org.junit.Test;

import static org.junit.Assert.*;

public class SeasonalDatasetParserTest {

    @Test
    public void parsesSeasonalDatasetAndHandlesNullableFields() throws Exception {
        String json = "{\n" +
                "  \"tag\": \"Isekai\",\n" +
                "  \"tag_slug\": \"isekai\",\n" +
                "  \"season\": \"FALL\",\n" +
                "  \"year\": 2026,\n" +
                "  \"slug\": \"fall-2026\",\n" +
                "  \"generated_at\": \"2026-10-01T00:00:00Z\",\n" +
                "  \"count\": 2,\n" +
                "  \"entries\": [\n" +
                "    {\n" +
                "      \"id\": \"mal-101\",\n" +
                "      \"mal_id\": 101,\n" +
                "      \"anilist_id\": 202,\n" +
                "      \"title\": \"Isekai Tensei\",\n" +
                "      \"title_english\": \"Reborn in Another World\",\n" +
                "      \"title_native\": \"異世界転生\",\n" +
                "      \"format\": \"TV\",\n" +
                "      \"status\": \"RELEASING\",\n" +
                "      \"episodes\": 12,\n" +
                "      \"score\": 7.85,\n" +
                "      \"studio\": \"White Fox\",\n" +
                "      \"source\": \"Light Novel\",\n" +
                "      \"genres\": \"Action, Fantasy\",\n" +
                "      \"origin\": \"JP\",\n" +
                "      \"premiered_on\": \"2026-10-04\",\n" +
                "      \"broadcast_day\": \"Sundays\",\n" +
                "      \"next_airing_at\": \"2026-10-11T14:00:00Z\",\n" +
                "      \"next_episode\": 2,\n" +
                "      \"synopsis\": \"Transported to a fantasy world.\",\n" +
                "      \"cover_url\": \"https://example.com/101.jpg\",\n" +
                "      \"mal_url\": \"https://myanimelist.net/anime/101\",\n" +
                "      \"anilist_url\": \"https://anilist.co/anime/202\",\n" +
                "      \"isekai_type\": \"standard\",\n" +
                "      \"is_sequel\": true,\n" +
                "      \"relations\": [{\"relation_type\": \"PREQUEL\", \"title\": \"Season 1\"}],\n" +
                "      \"discovered_via\": [\"jikan\", \"anilist\"]\n" +
                "    },\n" +
                "    {\n" +
                "      \"mal_id\": null,\n" +
                "      \"anilist_id\": 999,\n" +
                "      \"title\": \"Reverse Hero\",\n" +
                "      \"title_english\": null,\n" +
                "      \"format\": \"ONA\",\n" +
                "      \"episodes\": null,\n" +
                "      \"score\": null,\n" +
                "      \"isekai_type\": \"reverse\",\n" +
                "      \"is_sequel\": false,\n" +
                "      \"relations\": []\n" +
                "    }\n" +
                "  ]\n" +
                "}";

        SeasonalDatasetParser.ParsedDataset ds =
                SeasonalDatasetParser.parse(json, "fall-2026-start", 123456L);

        assertEquals("fall-2026", ds.slug);
        assertEquals("Fall 2026", ds.displayTitle());
        assertEquals(2, ds.entries.size());

        AnimeEntity first = ds.entries.get(0);
        assertEquals("fall-2026::mal-101", first.recordKey);
        assertEquals("mal-101", first.id);
        assertEquals(Integer.valueOf(101), first.malId);
        assertEquals("Reborn in Another World", first.displayTitle());
        assertEquals("Isekai Tensei", first.secondaryTitle());
        assertEquals(Double.valueOf(7.85), first.score);
        assertTrue(first.isSequel);
        assertEquals("jikan, anilist", first.discoveredVia);

        AnimeEntity second = ds.entries.get(1);
        assertEquals("al-999", second.id);
        assertNull(second.malId);
        assertNull(second.episodes);
        assertNull(second.score);
        assertEquals("Reverse Hero", second.displayTitle());
        assertEquals("Reverse Isekai", second.isekaiTypeLabel());
    }

    @Test
    public void yearlyCompilationUsesYearAsDisplayTitle() throws Exception {
        String json = "{\"season\":\"ALL\",\"year\":2025,\"slug\":\"2025\",\"entries\":[]}";
        SeasonalDatasetParser.ParsedDataset ds = SeasonalDatasetParser.parse(json, "2025", 1L);
        assertEquals("2025", ds.displayTitle());
    }
}
