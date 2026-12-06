package com.airlesskv.isekaidarudere.sync;

import android.content.Context;

import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.Data;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import com.airlesskv.isekaidarudere.workers.SeasonalSyncWorker;

import java.util.concurrent.TimeUnit;

/** Schedules background and manual GitHub Release syncs. */
public final class SyncScheduler {

    public static final String PERIODIC_WORK = "seasonal_sync_periodic";
    public static final String ONE_TIME_WORK = "seasonal_sync_now";

    private static final long SYNC_EVERY_HOURS = 12;

    private SyncScheduler() {}

    private static Constraints needsInternet() {
        return new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();
    }

    public static void start(Context context) {
        PeriodicWorkRequest periodic = new PeriodicWorkRequest.Builder(
                SeasonalSyncWorker.class, SYNC_EVERY_HOURS, TimeUnit.HOURS)
                .setConstraints(needsInternet())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build();

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK, ExistingPeriodicWorkPolicy.KEEP, periodic);

        syncNow(context);
    }

    public static void syncNow(Context context) {
        syncNow(context, false);
    }

    public static void syncNow(Context context, boolean userRequested) {
        syncRelease(context, null, null, userRequested);
    }

    public static void syncRelease(Context context, String releaseTag, String assetName, boolean userRequested) {
        Data.Builder data = new Data.Builder();
        if (releaseTag != null && !releaseTag.isEmpty()) {
            data.putString(SeasonalSyncWorker.KEY_RELEASE_TAG, releaseTag);
        }
        if (assetName != null && !assetName.isEmpty()) {
            data.putString(SeasonalSyncWorker.KEY_ASSET_NAME, assetName);
        }

        OneTimeWorkRequest now = new OneTimeWorkRequest.Builder(SeasonalSyncWorker.class)
                .setConstraints(needsInternet())
                .setInputData(data.build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build();

        WorkManager.getInstance(context).enqueueUniqueWork(
                ONE_TIME_WORK,
                userRequested ? ExistingWorkPolicy.REPLACE : ExistingWorkPolicy.KEEP,
                now);
    }
}
