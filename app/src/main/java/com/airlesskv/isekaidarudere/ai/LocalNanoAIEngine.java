package com.airlesskv.isekaidarudere.ai;

import com.airlesskv.isekaidarudere.data.local.AnimeEntity;
import com.airlesskv.isekaidarudere.data.repository.AnimeRepository;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Offline-first Anime Assistant Engine for Isekai Darudere.
 *
 * Answers questions about cached seasonal isekai entries deterministically offline
 * (airing days, sequels/prequels, reverse isekai, VRMMO trapped, top rated, studios,
 * genres, and title/synopsis keyword matching) and delegates to Gemini CloudAIAdapter
 * when online and configured.
 */
public class LocalNanoAIEngine {

    public enum Intent {
        AIRING_SCHEDULE,
        SEQUELS,
        REVERSE_ISEKAI,
        VRMMO,
        TOP_RATED,
        FORMAT_FILTER,
        NEW_ANIME,
        GREETING,
        GRATITUDE,
        IDENTITY,
        DATE_TIME,
        SEARCH,
        UNKNOWN
    }

    public static class NanoAIResult {
        public final String answer;
        public final Intent detectedIntent;
        public final float confidence;
        public final List<AnimeEntity> sources;
        public final boolean isOfflineAnswer;

        public NanoAIResult(String answer, Intent intent, float confidence,
                            boolean isOffline, List<AnimeEntity> sources) {
            this.answer = answer;
            this.detectedIntent = intent;
            this.confidence = confidence;
            this.isOfflineAnswer = isOffline;
            this.sources = sources == null ? new ArrayList<>() : new ArrayList<>(sources);
        }
    }

    public static class Turn {
        public final boolean fromUser;
        public final String text;

        public Turn(boolean fromUser, String text) {
            this.fromUser = fromUser;
            this.text = text;
        }
    }

    public interface CloudFallbackProvider {
        NanoAIResult queryCloudFallback(String userQuery, List<AnimeEntity> entries, List<Turn> history);
    }

    private static final Set<String> STOP_WORDS = new HashSet<>(Arrays.asList(
            "the", "and", "for", "with", "that", "this", "what", "which", "when", "where",
            "there", "about", "any", "are", "is", "in", "on", "of", "to", "a", "an",
            "me", "show", "tell", "find", "list", "give", "please", "season", "anime", "isekai"
    ));

    private static final Pattern GREETING_RE = Pattern.compile(
            "\\b(hi|hello|hey|yo|konnichiwa|ohayo|good\\s*(morning|afternoon|evening)|kumusta|kamusta)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern THANKS_RE = Pattern.compile(
            "\\b(thanks|thank you|thx|ty|salamat|arigato|arigatou)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern IDENTITY_RE = Pattern.compile(
            "\\b(who are you|what are you|what can you do|help|about you)\\b",
            Pattern.CASE_INSENSITIVE);

    public NanoAIResult processHybridQuery(String userQuery,
                                           List<AnimeEntity> entries,
                                           CloudFallbackProvider cloudProvider,
                                           List<Turn> history) {
        String q = userQuery == null ? "" : userQuery.trim();
        Intent intent = detectIntent(q);

        if (intent == Intent.GREETING || intent == Intent.GRATITUDE
                || intent == Intent.IDENTITY || intent == Intent.DATE_TIME) {
            return processLocalQuery(q, entries);
        }

        if (cloudProvider != null) {
            NanoAIResult cloudResult = cloudProvider.queryCloudFallback(q, entries, history);
            if (cloudResult != null && cloudResult.answer != null && !cloudResult.answer.trim().isEmpty()) {
                return cloudResult;
            }
        }
        return processLocalQuery(q, entries);
    }

    public Intent detectIntent(String query) {
        if (query == null || query.trim().isEmpty()) return Intent.UNKNOWN;
        String q = query.toLowerCase(Locale.ROOT).trim();

        if (GREETING_RE.matcher(q).find() && q.split("\\s+").length <= 5) return Intent.GREETING;
        if (THANKS_RE.matcher(q).find()) return Intent.GRATITUDE;
        if (IDENTITY_RE.matcher(q).find()) return Intent.IDENTITY;
        if (q.contains("what day") || q.contains("today's date") || q.contains("what time")) {
            return Intent.DATE_TIME;
        }
        if (q.contains("reverse isekai") || q.contains("reverse")) return Intent.REVERSE_ISEKAI;
        if (q.contains("vrmmo") || q.contains("trapped") || q.contains("death game")
                || q.contains("virtual")) {
            return Intent.VRMMO;
        }
        if (q.contains("sequel") || q.contains("prequel") || q.contains("continuation")
                || q.contains("season 2") || q.contains("season 3") || q.contains("watch order")) {
            return Intent.SEQUELS;
        }
        if (q.contains("top") || q.contains("best") || q.contains("highest")
                || q.contains("score") || q.contains("rated") || q.contains("recommend")) {
            return Intent.TOP_RATED;
        }
        if (q.contains("movie") || q.contains("ova") || q.contains("ona")
                || q.contains("special")) {
            return Intent.FORMAT_FILTER;
        }
        if (q.contains("airing") || q.contains("airs") || q.contains("air ")
                || q.contains("broadcast") || q.contains("schedule") || q.contains("premiere")
                || q.contains("today") || q.contains("tomorrow") || extractWeekday(q) != null) {
            return Intent.AIRING_SCHEDULE;
        }
        if (q.contains("brand new") || q.contains("new anime") || q.contains("how many")
                || q.contains("lineup") || q.contains("overview")) {
            return Intent.NEW_ANIME;
        }
        return Intent.SEARCH;
    }

    public NanoAIResult processLocalQuery(String userQuery, List<AnimeEntity> entries) {
        String q = userQuery == null ? "" : userQuery.trim();
        List<AnimeEntity> list = entries == null ? Collections.emptyList() : entries;
        Intent intent = detectIntent(q);
        String lower = q.toLowerCase(Locale.ROOT);

        switch (intent) {
            case GREETING:
                return new NanoAIResult(
                        "Hey! Ask me about the synced seasonal isekai lineup — airing days, sequels/prequels, reverse isekai, VRMMO titles, top-rated picks, or specific studios and genres.",
                        Intent.GREETING, 1.0f, true, Collections.emptyList());

            case GRATITUDE:
                return new NanoAIResult(
                        "You're welcome! Let me know if you want to check another show or airing day.",
                        Intent.GRATITUDE, 1.0f, true, Collections.emptyList());

            case IDENTITY:
                return new NanoAIResult(
                        "I'm **Darudere Assistant**. I search your offline seasonal anime cache (synced from MyAnimeList & AniList via GitHub Releases) to help you find shows, airing schedules, and prequel requirements.",
                        Intent.IDENTITY, 1.0f, true, Collections.emptyList());

            case DATE_TIME: {
                String nowStr = new SimpleDateFormat("EEEE, MMM d, yyyy • h:mm a", Locale.US)
                        .format(new Date());
                return new NanoAIResult("Today is **" + nowStr + "**.",
                        Intent.DATE_TIME, 1.0f, true, Collections.emptyList());
            }

            default:
                break;
        }

        if (list.isEmpty()) {
            return new NanoAIResult(
                    "No seasonal anime list is cached yet. Pull down on the Lineup tab or connect to the internet to sync the latest GitHub Release.",
                    intent, 0.5f, true, Collections.emptyList());
        }

        switch (intent) {
            case REVERSE_ISEKAI: {
                List<AnimeEntity> matches = new ArrayList<>();
                for (AnimeEntity a : list) {
                    if ("reverse".equalsIgnoreCase(a.isekaiType)) matches.add(a);
                }
                return formatListAnswer(
                        matches,
                        "**Reverse Isekai** entries in this list (" + matches.size() + "):",
                        "No **Reverse Isekai** entries were found in the currently loaded list.",
                        Intent.REVERSE_ISEKAI);
            }

            case VRMMO: {
                List<AnimeEntity> matches = new ArrayList<>();
                for (AnimeEntity a : list) {
                    if ("vrmmo_trapped".equalsIgnoreCase(a.isekaiType)) matches.add(a);
                }
                return formatListAnswer(
                        matches,
                        "**Trapped-in-VRMMO** entries in this list (" + matches.size() + "):",
                        "No trapped-in-VRMMO titles were found in the currently loaded list.",
                        Intent.VRMMO);
            }

            case SEQUELS: {
                List<AnimeEntity> matches = new ArrayList<>();
                for (AnimeEntity a : list) {
                    if (AnimeRepository.isContinuation(a)) matches.add(a);
                }
                return formatListAnswer(
                        matches,
                        "**Sequels & related continuations** (" + matches.size() + "):",
                        "Every entry in this list looks like a standalone/new anime (no prequels or parent entries flagged).",
                        Intent.SEQUELS);
            }

            case TOP_RATED: {
                List<AnimeEntity> scored = new ArrayList<>();
                for (AnimeEntity a : list) {
                    if (a.score != null && a.score > 0) scored.add(a);
                }
                scored.sort((x, y) -> Double.compare(y.score, x.score));
                if (scored.isEmpty()) {
                    return new NanoAIResult(
                            "None of the loaded entries have MAL/AniList scores posted yet.",
                            Intent.TOP_RATED, 0.8f, true, Collections.emptyList());
                }
                return formatListAnswer(
                        scored,
                        "**Top rated** in this list:",
                        "No scored anime found.",
                        Intent.TOP_RATED);
            }

            case FORMAT_FILTER: {
                String targetFmt = detectTargetFormat(lower);
                List<AnimeEntity> matches = new ArrayList<>();
                for (AnimeEntity a : list) {
                    if (targetFmt.equalsIgnoreCase(a.format)) {
                        matches.add(a);
                    }
                }
                return formatListAnswer(
                        matches,
                        "**" + targetFmt + "** entries (" + matches.size() + "):",
                        "No **" + targetFmt + "** entries found in the loaded list.",
                        Intent.FORMAT_FILTER);
            }

            case AIRING_SCHEDULE: {
                String day = extractWeekday(lower);
                if (lower.contains("today")) {
                    day = weekdayName(Calendar.getInstance().get(Calendar.DAY_OF_WEEK));
                } else if (lower.contains("tomorrow")) {
                    Calendar c = Calendar.getInstance();
                    c.add(Calendar.DAY_OF_MONTH, 1);
                    day = weekdayName(c.get(Calendar.DAY_OF_WEEK));
                }

                List<AnimeEntity> matches = new ArrayList<>();
                for (AnimeEntity a : list) {
                    if (day != null) {
                        String b = a.broadcastDay == null ? "" : a.broadcastDay.toLowerCase(Locale.ROOT);
                        if (b.contains(day.toLowerCase(Locale.ROOT))) {
                            matches.add(a);
                        }
                    } else if ((a.broadcastDay != null && !a.broadcastDay.isEmpty())
                            || (a.premieredOn != null && !a.premieredOn.isEmpty())
                            || (a.nextAiringAt != null && !a.nextAiringAt.isEmpty())) {
                        matches.add(a);
                    }
                }
                String heading = day != null
                        ? "**Airing on " + day + "s** (" + matches.size() + "):"
                        : "**Upcoming / scheduled** entries (" + matches.size() + "):";
                String empty = day != null
                        ? "No entries with a **" + day + "** broadcast schedule were found in this list."
                        : "No premiere or broadcast dates are available in this list yet.";
                return formatListAnswer(matches, heading, empty, Intent.AIRING_SCHEDULE);
            }

            case NEW_ANIME: {
                List<AnimeEntity> brandNew = new ArrayList<>();
                int sequels = 0;
                for (AnimeEntity a : list) {
                    if (AnimeRepository.isContinuation(a)) sequels++;
                    else brandNew.add(a);
                }
                StringBuilder sb = new StringBuilder();
                sb.append("This list has **").append(list.size()).append("** entries total: **")
                        .append(brandNew.size()).append("** brand-new and **")
                        .append(sequels).append("** sequels/continuations.");
                List<AnimeEntity> cite = new ArrayList<>();
                for (int i = 0; i < brandNew.size() && i < 4; i++) {
                    AnimeEntity a = brandNew.get(i);
                    cite.add(a);
                    sb.append("\n* ").append(formatBullet(a));
                }
                return new NanoAIResult(sb.toString(), Intent.NEW_ANIME, 0.9f, true, cite);
            }

            default:
                return searchEntries(q, list);
        }
    }

    private NanoAIResult searchEntries(String query, List<AnimeEntity> list) {
        Set<String> tokens = tokenize(query);
        if (tokens.isEmpty()) {
            return new NanoAIResult(
                    "Try asking for a title, studio, genre (e.g. *Comedy*, *Fantasy*), airing day (*Fridays*), or type (*Reverse Isekai*, *Sequels*).",
                    Intent.UNKNOWN, 0.4f, true, Collections.emptyList());
        }

        List<ScoredEntry> scored = new ArrayList<>();
        for (AnimeEntity a : list) {
            int score = scoreMatch(a, tokens, query.toLowerCase(Locale.ROOT));
            if (score > 0) scored.add(new ScoredEntry(a, score));
        }
        scored.sort((x, y) -> Integer.compare(y.score, x.score));

        if (scored.isEmpty()) {
            return new NanoAIResult(
                    "I couldn't find any anime matching \"" + query + "\" in the currently loaded list.",
                    Intent.SEARCH, 0.3f, true, Collections.emptyList());
        }

        List<AnimeEntity> matched = new ArrayList<>();
        for (ScoredEntry s : scored) matched.add(s.entry);
        return formatListAnswer(
                matched,
                "Found **" + matched.size() + "** matching entries:",
                "",
                Intent.SEARCH);
    }

    private NanoAIResult formatListAnswer(List<AnimeEntity> matches, String heading,
                                          String emptyMessage, Intent intent) {
        if (matches.isEmpty()) {
            return new NanoAIResult(emptyMessage, intent, 0.85f, true, Collections.emptyList());
        }
        StringBuilder sb = new StringBuilder(heading);
        List<AnimeEntity> cited = new ArrayList<>();
        int shown = Math.min(matches.size(), 5);
        for (int i = 0; i < shown; i++) {
            AnimeEntity a = matches.get(i);
            sb.append("\n* ").append(formatBullet(a));
            if (i < 4) cited.add(a);
        }
        if (matches.size() > shown) {
            sb.append("\n\n_...and ").append(matches.size() - shown).append(" more in the Lineup tab._");
        }
        return new NanoAIResult(sb.toString(), intent, 0.9f, true, cited);
    }

    private static String formatBullet(AnimeEntity a) {
        StringBuilder b = new StringBuilder("**").append(a.displayTitle()).append("**");
        List<String> meta = new ArrayList<>();
        if (a.format != null && !a.format.isEmpty()) meta.add(a.format);
        if (a.score != null) meta.add("★ " + String.format(Locale.US, "%.2f", a.score));
        if (a.studio != null && !a.studio.isEmpty()) meta.add(a.studio);
        if (a.broadcastDay != null && !a.broadcastDay.isEmpty()) meta.add(a.broadcastDay);
        else if (a.premieredOn != null && !a.premieredOn.isEmpty()) meta.add(a.premieredOn);
        if (!meta.isEmpty()) {
            b.append(" — ").append(String.join(" · ", meta));
        }
        return b.toString();
    }

    private static String detectTargetFormat(String q) {
        if (q.contains("movie")) return "MOVIE";
        if (q.contains("ova")) return "OVA";
        if (q.contains("ona")) return "ONA";
        if (q.contains("special")) return "SPECIAL";
        return "TV";
    }

    private static String extractWeekday(String q) {
        String[] days = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
        for (String d : days) {
            if (q.contains(d.toLowerCase(Locale.ROOT))) return d;
        }
        return null;
    }

    private static String weekdayName(int calDay) {
        switch (calDay) {
            case Calendar.MONDAY: return "Monday";
            case Calendar.TUESDAY: return "Tuesday";
            case Calendar.WEDNESDAY: return "Wednesday";
            case Calendar.THURSDAY: return "Thursday";
            case Calendar.FRIDAY: return "Friday";
            case Calendar.SATURDAY: return "Saturday";
            default: return "Sunday";
        }
    }

    private static Set<String> tokenize(String text) {
        Set<String> out = new HashSet<>();
        for (String w : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (w.length() >= 2 && !STOP_WORDS.contains(w)) out.add(w);
        }
        return out;
    }

    private static int scoreMatch(AnimeEntity a, Set<String> tokens, String fullQuery) {
        String title = (safe(a.displayTitle()) + " " + safe(a.title) + " " + safe(a.titleNative))
                .toLowerCase(Locale.ROOT);
        String meta = (safe(a.studio) + " " + safe(a.genres) + " " + safe(a.source)
                + " " + safe(a.isekaiTypeLabel()) + " " + safe(a.format)).toLowerCase(Locale.ROOT);
        String synopsis = safe(a.synopsis).toLowerCase(Locale.ROOT);

        int score = 0;
        if (fullQuery.length() >= 3 && title.contains(fullQuery)) score += 10;
        for (String t : tokens) {
            if (title.contains(t)) score += 5;
            if (meta.contains(t)) score += 3;
            if (synopsis.contains(t)) score += 1;
        }
        return score;
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    private static class ScoredEntry {
        final AnimeEntity entry;
        final int score;

        ScoredEntry(AnimeEntity entry, int score) {
            this.entry = entry;
            this.score = score;
        }
    }
}
