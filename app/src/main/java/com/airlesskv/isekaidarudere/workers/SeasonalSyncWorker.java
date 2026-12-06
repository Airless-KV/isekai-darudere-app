package com.airlesskv.isekaidarudere.workers;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.airlesskv.isekaidarudere.SeasonalReleaseClient;
import com.airlesskv.isekaidarudere.data.local.AnimeDao;
import com.airlesskv.isekaidarudere.data.local.AnimeDatabase;
import com.airlesskv.isekaidarudere.data.local.AnimeEntity;
import com.airlesskv.isekaidarudere.data.repository.SeasonalDatasetParser;
import com.airlesskv.isekaidarudere.notifications.IsekaiNotifications;
import com.airlesskv.isekaidarudere.notifications.PremiereReminders;
import com.airlesskv.isekaidarudere.sync.SyncState;

import org.json.JSONException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Syncs seasonal isekai JSON datasets directly from Airless-KV/isekai-darudere
 * GitHub Releases into the local Room database.
 */
public class SeasonalSyncWorker extends Worker {

    public static final String KEY_RELEASE_TAG = "release_tag";
    public static final String KEY_ASSET_NAME = "asset_name";
    private static final String TAG = "IsekaiSync";

    public SeasonalSyncWorker(
            @NonNull Context context,
            @NonNull WorkerParameters workerParams
    ) {
        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        AnimeDatabase db = AnimeDatabase.getInstance(context);
        AnimeDao dao = db.animeDao();
        dao.count();

        String requestedTag = getInputData().getString(KEY_RELEASE_TAG);
        String requestedAsset = getInputData().getString(KEY_ASSET_NAME);
        boolean isDefaultLatestSync = requestedTag == null || requestedTag.trim().isEmpty();

        SeasonalReleaseClient client = new SeasonalReleaseClient();

        try {
            SeasonalReleaseClient.ReleaseInfo release = isDefaultLatestSync
                    ? client.fetchLatestRelease()
                    : client.fetchReleaseByTag(requestedTag.trim());

            SeasonalReleaseClient.ReleaseAsset jsonAsset =
                    SeasonalReleaseClient.pickPrimaryJsonAsset(release, requestedAsset);
            if (jsonAsset == null) {
                String err = "Release " + release.tagName + " has no JSON list asset";
                SyncState.markError(context, err);
                return Result.failure();
            }

            if (isStopped()) {
                return Result.success();
            }

            String jsonBody = client.downloadAssetContent(jsonAsset);
            long now = System.currentTimeMillis();
            SeasonalDatasetParser.ParsedDataset dataset =
                    SeasonalDatasetParser.parse(jsonBody, release.tagName, now);

            boolean firstEverSync = !SyncState.hasEverSynced(context) && dao.count() == 0;
            Set<String> existingIds = new HashSet<>(dao.getIdsForSeason(dataset.slug));
            List<AnimeEntity> newlyAdded = new ArrayList<>();
            for (AnimeEntity entry : dataset.entries) {
                if (!existingIds.contains(entry.id)) {
                    newlyAdded.add(entry);
                }
            }

            dao.replaceSeason(dataset.slug, dataset.entries);

            // Opportunistically refresh the cached releases list for the Season/Year Picker
            try {
                List<SeasonalReleaseClient.ReleaseInfo> releases = client.fetchReleases(30);
                if (!releases.isEmpty()) {
                    SyncState.setCachedReleasesJson(
                            context, SeasonalReleaseClient.serializeReleases(releases));
                }
            } catch (Exception e) {
                Log.w(TAG, "Non-fatal: failed to refresh releases index: " + e.getMessage());
            }

            SyncState.setActiveSelection(
                    context,
                    release.tagName,
                    dataset.slug,
                    dataset.displayTitle(),
                    jsonAsset.name
            );
            SyncState.markRealData(context);
            SyncState.markSuccess(context);

            if (!firstEverSync && isDefaultLatestSync && !newlyAdded.isEmpty()) {
                IsekaiNotifications.notifyNewEntries(context, newlyAdded, dataset.displayTitle());
            }
            PremiereReminders.check(context);

            Log.i(TAG, "Synced " + dataset.entries.size() + " entries for "
                    + dataset.slug + " (tag=" + release.tagName + ")");
            return Result.success();

        } catch (SeasonalReleaseClient.HttpStatusException e) {
            SyncState.markError(context, e.getMessage());
            Log.w(TAG, "GitHub API HTTP error: " + e.getMessage());
            return (e.code >= 500 || e.code == 429) ? Result.retry() : Result.failure();
        } catch (IOException e) {
            SyncState.markError(context, "Network: " + e.getMessage());
            Log.w(TAG, "Network error during release sync", e);
            return Result.retry();
        } catch (JSONException e) {
            SyncState.markError(context, "Bad JSON: " + e.getMessage());
            Log.e(TAG, "Failed to parse seasonal JSON", e);
            return Result.failure();
        }
    }
}
