package com.airlesskv.isekaidarudere.data.repository;

import com.airlesskv.isekaidarudere.data.local.AnimeEntity;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure-JSON parser for seasonal isekai datasets published on GitHub Releases.
 * Kept Android-free so it can be unit-tested directly on the JVM.
 */
public final class SeasonalDatasetParser {

    private SeasonalDatasetParser() {}

    public static class ParsedDataset {
        public final String tag;
        public final String tagSlug;
        public final String season;
        public final int year;
        public final String slug;
        public final String generatedAt;
        public final List<AnimeEntity> entries;

        public ParsedDataset(String tag, String tagSlug, String season, int year,
                             String slug, String generatedAt, List<AnimeEntity> entries) {
            this.tag = tag;
            this.tagSlug = tagSlug;
            this.season = season;
            this.year = year;
            this.slug = slug;
            this.generatedAt = generatedAt;
            this.entries = entries;
        }

        public String displayTitle() {
            if ("ALL".equalsIgnoreCase(season) || slug.matches("\\d{4}")) {
                return year > 0 ? String.valueOf(year) : slug;
            }
            String s = season == null || season.isEmpty()
                    ? ""
                    : season.substring(0, 1).toUpperCase(Locale.ROOT)
                            + season.substring(1).toLowerCase(Locale.ROOT);
            return (s + " " + (year > 0 ? year : "")).trim();
        }
    }

    public static ParsedDataset parse(String jsonText, String releaseTag, long syncedAt) throws JSONException {
        JSONObject root = new JSONObject(jsonText);
        String tag = str(root, "tag", "Isekai");
        String tagSlug = str(root, "tag_slug", "isekai");
        String season = str(root, "season", "");
        int year = root.optInt("year", 0);
        String slug = str(root, "slug", "");
        if (slug.isEmpty()) {
            slug = "ALL".equalsIgnoreCase(season)
                    ? String.valueOf(year)
                    : (season.toLowerCase(Locale.ROOT) + "-" + year);
        }
        String generatedAt = str(root, "generated_at", "");

        JSONArray arr = root.optJSONArray("entries");
        List<AnimeEntity> entries = new ArrayList<>();
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                AnimeEntity entity = toEntity(o, slug, releaseTag, syncedAt);
                if (entity != null) entries.add(entity);
            }
        }
        return new ParsedDataset(tag, tagSlug, season, year, slug, generatedAt, entries);
    }

    public static AnimeEntity toEntity(JSONObject o, String seasonSlug, String releaseTag, long syncedAt) {
        if (o == null) return null;
        Integer malId = optIntOrNull(o, "mal_id");
        Integer anilistId = optIntOrNull(o, "anilist_id");
        String id = strOrNull(o, "id");
        if (id == null) {
            if (malId != null) id = "mal-" + malId;
            else if (anilistId != null) id = "al-" + anilistId;
            else return null;
        }
        String slug = (seasonSlug == null || seasonSlug.isEmpty()) ? "latest" : seasonSlug;
        AnimeEntity e = new AnimeEntity(AnimeEntity.makeRecordKey(slug, id), id, slug);
        e.malId = malId;
        e.anilistId = anilistId;
        e.title = str(o, "title", "");
        e.titleEnglish = str(o, "title_english", "");
        e.titleNative = str(o, "title_native", "");
        e.format = str(o, "format", "UNKNOWN").toUpperCase(Locale.ROOT);
        e.status = str(o, "status", "").toUpperCase(Locale.ROOT);
        e.episodes = optIntOrNull(o, "episodes");
        e.score = optDoubleOrNull(o, "score");
        e.studio = str(o, "studio", "");
        e.source = str(o, "source", "");
        e.genres = str(o, "genres", "");
        e.origin = str(o, "origin", "");
        e.premieredOn = strOrNull(o, "premiered_on");
        e.broadcastDay = str(o, "broadcast_day", "");
        e.nextAiringAt = strOrNull(o, "next_airing_at");
        e.nextEpisode = optIntOrNull(o, "next_episode");
        e.synopsis = str(o, "synopsis", "");
        e.coverUrl = str(o, "cover_url", "");
        e.malUrl = str(o, "mal_url", "");
        e.anilistUrl = str(o, "anilist_url", "");
        e.isekaiType = str(o, "isekai_type", "standard");
        e.isSequel = o.optBoolean("is_sequel", false);

        JSONArray rels = o.optJSONArray("relations");
        e.relationsJson = rels != null ? rels.toString() : "[]";

        JSONArray via = o.optJSONArray("discovered_via");
        if (via != null && via.length() > 0) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < via.length(); i++) {
                String v = via.optString(i, "").trim();
                if (v.isEmpty()) continue;
                if (sb.length() > 0) sb.append(", ");
                sb.append(v);
            }
            e.discoveredVia = sb.toString();
        } else {
            e.discoveredVia = "";
        }

        e.releaseTag = releaseTag != null ? releaseTag : "";
        e.syncedAt = syncedAt;
        return e;
    }

    private static String str(JSONObject o, String key, String fallback) {
        String v = strOrNull(o, key);
        return v == null ? fallback : v;
    }

    private static String strOrNull(JSONObject o, String key) {
        if (!o.has(key) || o.isNull(key)) return null;
        String value = o.optString(key, null);
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    private static Integer optIntOrNull(JSONObject o, String key) {
        if (!o.has(key) || o.isNull(key)) return null;
        Object raw = o.opt(key);
        if (raw instanceof Number) return ((Number) raw).intValue();
        try {
            return Integer.parseInt(String.valueOf(raw).trim());
        } catch (Exception ignored) {
            return null;
        }
    }

    private static Double optDoubleOrNull(JSONObject o, String key) {
        if (!o.has(key) || o.isNull(key)) return null;
        Object raw = o.opt(key);
        if (raw instanceof Number) return ((Number) raw).doubleValue();
        try {
            return Double.parseDouble(String.valueOf(raw).trim());
        } catch (Exception ignored) {
            return null;
        }
    }
}
