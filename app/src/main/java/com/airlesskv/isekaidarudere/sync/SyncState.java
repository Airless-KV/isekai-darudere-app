package com.airlesskv.isekaidarudere.sync;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Persists GitHub Release sync metadata, active season selection, and cached release index.
 */
public final class SyncState {

    private static final String PREFS = "isekai_sync_state";
    private static final String KEY_LAST_SYNC = "last_sync_time";
    private static final String KEY_LAST_ERROR = "last_error";
    private static final String KEY_LAST_RELEASE_TAG = "last_release_tag";
    private static final String KEY_ACTIVE_SEASON_SLUG = "active_season_slug";
    private static final String KEY_ACTIVE_SEASON_TITLE = "active_season_title";
    private static final String KEY_ACTIVE_ASSET_NAME = "active_asset_name";
    private static final String KEY_CACHED_RELEASES = "cached_releases_json";
    private static final String KEY_HAS_REAL_DATA = "has_real_data";

    private SyncState() {}

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static long getLastSyncTime(Context context) {
        return prefs(context).getLong(KEY_LAST_SYNC, 0L);
    }

    public static boolean hasEverSynced(Context context) {
        return getLastSyncTime(context) > 0;
    }

    public static boolean hasRealData(Context context) {
        return prefs(context).getBoolean(KEY_HAS_REAL_DATA, false);
    }

    public static void markRealData(Context context) {
        prefs(context).edit().putBoolean(KEY_HAS_REAL_DATA, true).apply();
    }

    public static String getLastReleaseTag(Context context) {
        return prefs(context).getString(KEY_LAST_RELEASE_TAG, "");
    }

    public static String getActiveSeasonSlug(Context context) {
        return prefs(context).getString(KEY_ACTIVE_SEASON_SLUG, "");
    }

    public static String getActiveSeasonTitle(Context context) {
        return prefs(context).getString(KEY_ACTIVE_SEASON_TITLE, "");
    }

    public static String getActiveAssetName(Context context) {
        return prefs(context).getString(KEY_ACTIVE_ASSET_NAME, "");
    }

    public static void setActiveSelection(Context context, String releaseTag,
                                          String seasonSlug, String seasonTitle, String assetName) {
        prefs(context).edit()
                .putString(KEY_LAST_RELEASE_TAG, releaseTag == null ? "" : releaseTag)
                .putString(KEY_ACTIVE_SEASON_SLUG, seasonSlug == null ? "" : seasonSlug)
                .putString(KEY_ACTIVE_SEASON_TITLE, seasonTitle == null ? "" : seasonTitle)
                .putString(KEY_ACTIVE_ASSET_NAME, assetName == null ? "" : assetName)
                .apply();
    }

    public static String getCachedReleasesJson(Context context) {
        return prefs(context).getString(KEY_CACHED_RELEASES, "");
    }

    public static void setCachedReleasesJson(Context context, String json) {
        prefs(context).edit().putString(KEY_CACHED_RELEASES, json == null ? "" : json).apply();
    }

    public static void markSuccess(Context context) {
        prefs(context).edit()
                .putLong(KEY_LAST_SYNC, System.currentTimeMillis())
                .remove(KEY_LAST_ERROR)
                .apply();
    }

    public static String getLastError(Context context) {
        return prefs(context).getString(KEY_LAST_ERROR, null);
    }

    public static void markError(Context context, String error) {
        prefs(context).edit().putString(KEY_LAST_ERROR, error).apply();
    }

    public static void reset(Context context) {
        prefs(context).edit().clear().apply();
    }
}
