package com.airlesskv.isekaidarudere;

import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class SeasonalReleaseClientTest {

    @Test
    public void parsesReleaseFiltersSupportedExtensionsAndPicksBestJson() throws Exception {
        String payload = "{\n" +
                "  \"tag_name\": \"fall-2026-start\",\n" +
                "  \"name\": \"Fall 2026 (Start)\",\n" +
                "  \"published_at\": \"2026-10-01T00:00:00Z\",\n" +
                "  \"prerelease\": false,\n" +
                "  \"assets\": [\n" +
                "    {\"name\": \"isekai-fall-2026.json\", \"browser_download_url\": \"https://example.com/fall.json\", \"size\": 1024},\n" +
                "    {\"name\": \"isekai-2026.json\", \"browser_download_url\": \"https://example.com/year.json\", \"size\": 2048},\n" +
                "    {\"name\": \"mal-import-isekai-fall-2026.xml\", \"browser_download_url\": \"https://example.com/fall.xml\", \"size\": 512},\n" +
                "    {\"name\": \"app-debug.apk\", \"browser_download_url\": \"https://example.com/app.apk\", \"size\": 50000}\n" +
                "  ]\n" +
                "}";

        SeasonalReleaseClient.ReleaseInfo info =
                SeasonalReleaseClient.parseRelease(new JSONObject(payload));

        assertEquals("fall-2026-start", info.tagName);
        assertEquals(3, info.assets.size()); // .apk excluded from list assets
        assertEquals(2, info.getJsonAssets().size());

        SeasonalReleaseClient.ReleaseAsset primary =
                SeasonalReleaseClient.pickPrimaryJsonAsset(info, null);
        assertNotNull(primary);
        assertEquals("isekai-fall-2026.json", primary.name);

        SeasonalReleaseClient.ReleaseAsset explicit =
                SeasonalReleaseClient.pickPrimaryJsonAsset(info, "isekai-2026.json");
        assertNotNull(explicit);
        assertEquals("isekai-2026.json", explicit.name);
    }

    @Test
    public void serializesAndDeserializesReleaseCache() {
        SeasonalReleaseClient.ReleaseAsset asset = new SeasonalReleaseClient.ReleaseAsset(
                "2025", "isekai-2025.json", "https://example.com/2025.json", 4096);
        SeasonalReleaseClient.ReleaseInfo release = new SeasonalReleaseClient.ReleaseInfo(
                "2025", "2025 Archive", "2025-12-30T00:00:00Z", false,
                Collections.singletonList(asset));

        String serialized = SeasonalReleaseClient.serializeReleases(Arrays.asList(release));
        List<SeasonalReleaseClient.ReleaseInfo> restored =
                SeasonalReleaseClient.deserializeReleases(serialized);

        assertEquals(1, restored.size());
        assertEquals("2025", restored.get(0).tagName);
        assertEquals(1, restored.get(0).assets.size());
        assertEquals("isekai-2025.json", restored.get(0).assets.get(0).name);
    }
}
