package com.airlesskv.isekaidarudere.data.repository;

import com.airlesskv.isekaidarudere.data.local.AnimeDao;
import com.airlesskv.isekaidarudere.data.local.AnimeEntity;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Single data-access facade for cached seasonal anime entries and FTS search.
 * All DB methods must be called off the main thread.
 */
public class AnimeRepository {

    private static final int SEARCH_LIMIT = 80;
    private static final Set<String> DERIVATIVE_TYPES = new HashSet<>(
            Arrays.asList("PREQUEL", "PARENT", "ALTERNATIVE")
    );

    private final AnimeDao animeDao;

    public AnimeRepository(AnimeDao animeDao) {
        this.animeDao = animeDao;
    }

    public List<AnimeEntity> getBySeason(String seasonSlug) {
        if (seasonSlug == null || seasonSlug.isEmpty()) {
            return animeDao.getAll();
        }
        return animeDao.getBySeason(seasonSlug);
    }

    public List<AnimeEntity> getAll() {
        return animeDao.getAll();
    }

    public List<AnimeEntity> search(String text, String seasonSlug) {
        return runSearch(text, seasonSlug, " ");
    }

    public List<AnimeEntity> searchAny(String text, String seasonSlug) {
        return runSearch(text, seasonSlug, " OR ");
    }

    private List<AnimeEntity> runSearch(String text, String seasonSlug, String joiner) {
        boolean scoped = seasonSlug != null && !seasonSlug.isEmpty();
        String ftsQuery = toFtsQuery(text, joiner);
        if (ftsQuery.isEmpty()) {
            if (text == null || text.trim().isEmpty()) {
                return scoped ? animeDao.getBySeason(seasonSlug) : animeDao.getAll();
            }
            return new ArrayList<>();
        }
        List<AnimeEntity> results = scoped
                ? animeDao.searchFts(ftsQuery, seasonSlug, SEARCH_LIMIT)
                : animeDao.searchFtsAll(ftsQuery, SEARCH_LIMIT);
        if (results.isEmpty()) {
            String trimmed = text.trim();
            results = scoped
                    ? animeDao.searchLike(trimmed, seasonSlug)
                    : animeDao.searchLikeAll(trimmed);
        }
        return results;
    }

    /** Sanitizes user text into a safe FTS4 prefix query. */
    public static String toFtsQuery(String text, String joiner) {
        if (text == null) return "";
        String cleaned = text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
        if (cleaned.isEmpty()) return "";

        StringBuilder query = new StringBuilder();
        for (String word : cleaned.split("\\s+")) {
            if (word.length() < 2 || word.equals("or") || word.equals("and")
                    || word.equals("not") || word.equals("near")) {
                continue;
            }
            if (query.length() > 0) query.append(joiner);
            query.append(word).append('*');
        }
        return query.toString();
    }

    public List<AnimeEntity> getWithSchedule() {
        return animeDao.getWithSchedule();
    }

    public List<String> getCachedSeasonSlugs() {
        return animeDao.getCachedSeasonSlugs();
    }

    public void replaceSeason(String seasonSlug, List<AnimeEntity> entries) {
        animeDao.replaceSeason(seasonSlug, entries);
    }

    public int count() {
        return animeDao.count();
    }

    public int countForSeason(String seasonSlug) {
        return animeDao.countForSeason(seasonSlug);
    }

    public static List<AnimeRelation> getRelations(AnimeEntity a) {
        List<AnimeRelation> out = new ArrayList<>();
        if (a == null || a.relationsJson == null || a.relationsJson.isEmpty()) return out;
        try {
            JSONArray arr = new JSONArray(a.relationsJson);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                out.add(new AnimeRelation(
                        o.optString("relation_type", "OTHER"),
                        o.optString("title", ""),
                        o.optString("format", ""),
                        o.optString("url", "")
                ));
            }
        } catch (JSONException ignored) {
        }
        return out;
    }

    public static List<AnimeRelation> getDerivativeRelations(AnimeEntity a) {
        List<AnimeRelation> out = new ArrayList<>();
        for (AnimeRelation r : getRelations(a)) {
            if (DERIVATIVE_TYPES.contains(r.relationType.toUpperCase(Locale.ROOT))) {
                out.add(r);
            }
        }
        return out;
    }

    public static boolean isContinuation(AnimeEntity a) {
        return a != null && (a.isSequel || !getDerivativeRelations(a).isEmpty());
    }

    public static class AnimeRelation {
        public final String relationType;
        public final String title;
        public final String format;
        public final String url;

        public AnimeRelation(String relationType, String title, String format, String url) {
            this.relationType = relationType;
            this.title = title;
            this.format = format;
            this.url = url;
        }
    }
}
