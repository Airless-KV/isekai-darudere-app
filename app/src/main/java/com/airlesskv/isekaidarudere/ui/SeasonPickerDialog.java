package com.airlesskv.isekaidarudere.ui;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.FileProvider;

import com.airlesskv.isekaidarudere.R;
import com.airlesskv.isekaidarudere.SeasonalReleaseClient;
import com.airlesskv.isekaidarudere.data.repository.AnimeRepository;
import com.airlesskv.isekaidarudere.sync.SyncState;

import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;

/**
 * Dialog for browsing GitHub Releases (past seasons, latest drop, and compiled years)
 * and exporting/sharing .xml or .csv release assets.
 */
public final class SeasonPickerDialog {

    public interface OnSelectionListener {
        void onCachedSeasonSelected(String seasonSlug, String title);
        void onRemoteReleaseRequested(String releaseTag, String assetName);
    }

    private SeasonPickerDialog() {}

    public static void show(UiKit ui,
                            AnimeRepository repository,
                            ExecutorService executor,
                            OnSelectionListener listener) {
        LinearLayout root = ui.column();
        root.setPadding(ui.dp(20), ui.dp(18), ui.dp(20), ui.dp(8));

        LinearLayout headerRow = ui.row();
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = ui.column();
        titles.addView(ui.text("Season & Year Releases", 18, ui.dark, true));
        TextView sub = ui.text("From Airless-KV/isekai-darudere on GitHub", 11, ui.muted, false);
        titles.addView(sub);
        headerRow.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));

        TextView refreshBtn = ui.text("Refresh", 12, ui.blue, true);
        refreshBtn.setBackgroundResource(R.drawable.suggestion_pill);
        refreshBtn.setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(6));
        headerRow.addView(refreshBtn);
        root.addView(headerRow);

        ScrollView scroll = new ScrollView(ui.activity);
        LinearLayout list = ui.column();
        list.setPadding(0, ui.dp(12), 0, ui.dp(4));
        scroll.addView(list);

        LinearLayout.LayoutParams sp = ui.params(-1, -2);
        sp.topMargin = ui.dp(6);
        // Cap scroll area height so dialog fits comfortably on phones
        sp.height = ui.dp(360);
        root.addView(scroll, sp);

        AlertDialog dialog = new AlertDialog.Builder(ui.activity)
                .setView(root)
                .setPositiveButton("Close", null)
                .create();

        Runnable renderFromCache = () -> executor.execute(() -> {
            List<String> cachedSlugs = repository.getCachedSeasonSlugs();
            Set<String> cachedSet = new HashSet<>(cachedSlugs);
            List<SeasonalReleaseClient.ReleaseInfo> releases =
                    SeasonalReleaseClient.deserializeReleases(SyncState.getCachedReleasesJson(ui.activity));
            String activeSlug = SyncState.getActiveSeasonSlug(ui.activity);

            ui.activity.runOnUiThread(() -> {
                if (ui.activity.isFinishing()) return;
                populateList(ui, list, cachedSlugs, cachedSet, releases, activeSlug,
                        executor, listener, dialog);
            });
        });

        refreshBtn.setOnClickListener(v -> {
            refreshBtn.setText("Loading…");
            refreshBtn.setEnabled(false);
            executor.execute(() -> {
                try {
                    List<SeasonalReleaseClient.ReleaseInfo> fresh =
                            new SeasonalReleaseClient().fetchReleases(30);
                    SyncState.setCachedReleasesJson(
                            ui.activity, SeasonalReleaseClient.serializeReleases(fresh));
                    ui.activity.runOnUiThread(() -> {
                        refreshBtn.setText("Refresh");
                        refreshBtn.setEnabled(true);
                        renderFromCache.run();
                    });
                } catch (Exception e) {
                    ui.activity.runOnUiThread(() -> {
                        refreshBtn.setText("Refresh");
                        refreshBtn.setEnabled(true);
                        ui.toast("Couldn't fetch releases: " + e.getMessage());
                    });
                }
            });
        });

        renderFromCache.run();
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(ui.roundDrawable(ui.cardBg, 20));
        }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(ui.blue);
    }

    private static void populateList(UiKit ui,
                                     LinearLayout list,
                                     List<String> cachedSlugs,
                                     Set<String> cachedSet,
                                     List<SeasonalReleaseClient.ReleaseInfo> releases,
                                     String activeSlug,
                                     ExecutorService executor,
                                     OnSelectionListener listener,
                                     AlertDialog dialog) {
        list.removeAllViews();

        if (!cachedSlugs.isEmpty()) {
            TextView cachedHeader = ui.text("CACHED ON DEVICE (OFFLINE READY)", 10, ui.muted, true);
            ui.addView(list, cachedHeader, 4, 6);
            for (String slug : cachedSlugs) {
                boolean isActive = slug.equals(activeSlug);
                LinearLayout row = ui.row();
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setBackgroundResource(R.drawable.source_card_background);
                row.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));

                LinearLayout info = ui.column();
                info.addView(ui.text(formatSlugTitle(slug), 13, ui.dark, true));
                info.addView(ui.text(isActive ? "Currently active" : "Saved offline",
                        11, isActive ? ui.success : ui.muted, isActive));
                row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));

                row.addView(ui.badge(isActive ? "Active" : "Open",
                        isActive ? ui.success : ui.blue,
                        isActive ? ui.activity.getColor(R.color.soft_green) : ui.pale));

                row.setOnClickListener(v -> {
                    dialog.dismiss();
                    listener.onCachedSeasonSelected(slug, formatSlugTitle(slug));
                });
                ui.addView(list, row, 0, 6);
            }
        }

        TextView ghHeader = ui.text("GITHUB RELEASES", 10, ui.muted, true);
        ui.addView(list, ghHeader, 10, 6);

        if (releases.isEmpty()) {
            list.addView(ui.text("Tap Refresh above while online to load available seasons & years.",
                    12, ui.muted, false));
            return;
        }

        for (SeasonalReleaseClient.ReleaseInfo rel : releases) {
            LinearLayout card = ui.column();
            card.setBackground(ui.roundDrawable(ui.cardBg, 12, ui.border));
            card.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));

            LinearLayout top = ui.row();
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(ui.text(rel.name, 13, ui.dark, true),
                    new LinearLayout.LayoutParams(0, -2, 1));
            if (rel.publishedAt != null && rel.publishedAt.length() >= 10) {
                top.addView(ui.text(rel.publishedAt.substring(0, 10), 10, ui.muted, false));
            }
            card.addView(top);

            for (SeasonalReleaseClient.ReleaseAsset asset : rel.getJsonAssets()) {
                String inferredSlug = inferSlugFromFilename(asset.name);
                boolean cached = cachedSet.contains(inferredSlug);

                LinearLayout assetRow = ui.row();
                assetRow.setGravity(Gravity.CENTER_VERTICAL);
                assetRow.setPadding(0, ui.dp(8), 0, ui.dp(2));

                assetRow.addView(ui.text(formatSlugTitle(inferredSlug) + "  (" + asset.name + ")",
                        12, ui.blue, true), new LinearLayout.LayoutParams(0, -2, 1));
                assetRow.addView(ui.badge(cached ? "Sync" : "Download",
                        ui.blue, ui.pale));

                assetRow.setOnClickListener(v -> {
                    dialog.dismiss();
                    listener.onRemoteReleaseRequested(rel.tagName, asset.name);
                });
                card.addView(assetRow);
            }

            // Export/share buttons for XML / CSV if present
            LinearLayout exportRow = ui.row();
            for (SeasonalReleaseClient.ReleaseAsset asset : rel.assets) {
                String lower = asset.name.toLowerCase(Locale.ROOT);
                if (!lower.endsWith(".xml") && !lower.endsWith(".csv")) continue;
                String label = lower.endsWith(".xml") ? "Share MAL XML" : "Share CSV";
                TextView btn = ui.text(label, 10, ui.muted, true);
                btn.setPadding(0, ui.dp(6), ui.dp(12), ui.dp(2));
                btn.setOnClickListener(v -> shareAsset(ui, asset, executor));
                exportRow.addView(btn);
            }
            if (exportRow.getChildCount() > 0) {
                card.addView(exportRow);
            }

            ui.addView(list, card, 0, 8);
        }
    }

    public static void shareAsset(UiKit ui,
                                  SeasonalReleaseClient.ReleaseAsset asset,
                                  ExecutorService executor) {
        ui.toast("Downloading " + asset.name + "…");
        executor.execute(() -> {
            try {
                File dir = new File(ui.activity.getCacheDir(), "exports");
                File file = new SeasonalReleaseClient().downloadAssetToFile(asset, dir);
                Uri uri = FileProvider.getUriForFile(
                        ui.activity,
                        ui.activity.getPackageName() + ".fileprovider",
                        file
                );
                ui.activity.runOnUiThread(() -> {
                    Intent send = new Intent(Intent.ACTION_SEND);
                    send.setType(asset.name.endsWith(".xml") ? "application/xml" : "text/csv");
                    send.putExtra(Intent.EXTRA_STREAM, uri);
                    send.putExtra(Intent.EXTRA_SUBJECT, asset.name);
                    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    ui.activity.startActivity(Intent.createChooser(send, "Share " + asset.name));
                });
            } catch (Exception e) {
                ui.activity.runOnUiThread(() ->
                        ui.toast("Export failed: " + e.getMessage()));
            }
        });
    }

    private static String inferSlugFromFilename(String filename) {
        String base = filename;
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        if (base.startsWith("isekai-")) base = base.substring("isekai-".length());
        return base;
    }

    public static String formatSlugTitle(String slug) {
        if (slug == null || slug.isEmpty()) return "Latest Season";
        String[] parts = slug.split("-");
        if (parts.length == 2) {
            String s = parts[0].substring(0, 1).toUpperCase(Locale.ROOT)
                    + parts[0].substring(1).toLowerCase(Locale.ROOT);
            return s + " " + parts[1];
        }
        return slug.substring(0, 1).toUpperCase(Locale.ROOT) + slug.substring(1);
    }
}
