package com.airlesskv.isekaidarudere.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import java.util.Locale;

/**
 * One seasonal isekai anime entry cached locally from GitHub Releases.
 * Mirrors the entry schema emitted by generate_seasonal_isekai.py.
 */
@Entity(
        tableName = "anime_entries",
        indices = {
                @Index("id"),
                @Index("seasonSlug"),
                @Index("isekaiType"),
                @Index("format"),
                @Index("premieredOn"),
                @Index("score")
        }
)
public class AnimeEntity {

    /** Composite key: "<seasonSlug>::<id>" so seasonal & yearly archives coexist offline. */
    @NonNull
    @PrimaryKey
    public String recordKey;

    /** Canonical entry id from the release JSON, e.g. "mal-12345" or "al-67890". */
    @NonNull
    public String id;

    public Integer malId;
    public Integer anilistId;

    public String title;
    public String titleEnglish;
    public String titleNative;

    public String format;
    public String status;
    public Integer episodes;
    public Double score;
    public String studio;
    public String source;
    public String genres;
    public String origin;

    public String premieredOn;
    public String broadcastDay;
    public String nextAiringAt;
    public Integer nextEpisode;

    public String synopsis;
    public String coverUrl;
    public String malUrl;
    public String anilistUrl;

    /** "standard", "reverse", or "vrmmo_trapped". */
    public String isekaiType;
    public boolean isSequel;
    public String relationsJson;
    public String discoveredVia;

    /** Release context, e.g. "fall-2026" or "2026". */
    @NonNull
    public String seasonSlug;
    public String releaseTag;
    public long syncedAt;

    public AnimeEntity(@NonNull String recordKey, @NonNull String id, @NonNull String seasonSlug) {
        this.recordKey = recordKey;
        this.id = id;
        this.seasonSlug = seasonSlug;
    }

    public static String makeRecordKey(String seasonSlug, String id) {
        String slug = (seasonSlug == null || seasonSlug.isEmpty()) ? "default" : seasonSlug;
        return slug + "::" + id;
    }

    public String displayTitle() {
        if (titleEnglish != null && !titleEnglish.trim().isEmpty()) {
            return titleEnglish.trim();
        }
        if (title != null && !title.trim().isEmpty()) {
            return title.trim();
        }
        return titleNative != null && !titleNative.trim().isEmpty() ? titleNative.trim() : "Untitled";
    }

    public String secondaryTitle() {
        String primary = displayTitle();
        if (title != null && !title.trim().isEmpty() && !title.trim().equalsIgnoreCase(primary)) {
            return title.trim();
        }
        return "";
    }

    public String primaryUrl() {
        if (malUrl != null && !malUrl.trim().isEmpty()) return malUrl.trim();
        if (anilistUrl != null && !anilistUrl.trim().isEmpty()) return anilistUrl.trim();
        return "";
    }

    public String isekaiTypeLabel() {
        if (isekaiType == null) return "Standard";
        switch (isekaiType.toLowerCase(Locale.ROOT)) {
            case "reverse":
                return "Reverse Isekai";
            case "vrmmo_trapped":
                return "VRMMO";
            default:
                return "Standard";
        }
    }
}
