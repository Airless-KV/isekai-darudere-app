package com.airlesskv.isekaidarudere;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Fetches seasonal anime list assets (.json, .csv, .md, .xml) directly from
 * Airless-KV/isekai-darudere GitHub Releases so the Android companion stays
 * serverless and can browse both the latest drop and archived seasons/years.
 */
public class SeasonalReleaseClient {

    public static final String REPO_OWNER = "Airless-KV";
    public static final String REPO_NAME = "isekai-darudere";
    private static final String RELEASES_API_BASE =
            "https://api.github.com/repos/" + REPO_OWNER + "/" + REPO_NAME + "/releases";

    private static final List<String> SUPPORTED_EXTENSIONS =
            Arrays.asList(".json", ".csv", ".md", ".xml");

    public static class ReleaseAsset {
        public final String releaseTag;
        public final String name;
        public final String downloadUrl;
        public final long sizeBytes;

        public ReleaseAsset(String releaseTag, String name, String downloadUrl, long sizeBytes) {
            this.releaseTag = releaseTag;
            this.name = name;
            this.downloadUrl = downloadUrl;
            this.sizeBytes = sizeBytes;
        }
    }

    public static class ReleaseInfo {
        public final String tagName;
        public final String name;
        public final String publishedAt;
        public final boolean prerelease;
        public final List<ReleaseAsset> assets;

        public ReleaseInfo(String tagName, String name, String publishedAt,
                           boolean prerelease, List<ReleaseAsset> assets) {
            this.tagName = tagName;
            this.name = name;
            this.publishedAt = publishedAt;
            this.prerelease = prerelease;
            this.assets = assets;
        }

        public List<ReleaseAsset> getJsonAssets() {
            List<ReleaseAsset> out = new ArrayList<>();
            for (ReleaseAsset a : assets) {
                if (a.name.toLowerCase(Locale.ROOT).endsWith(".json")) {
                    out.add(a);
                }
            }
            return out;
        }

        public ReleaseAsset findAsset(String assetName) {
            if (assetName == null) return null;
            for (ReleaseAsset a : assets) {
                if (assetName.equals(a.name)) return a;
            }
            return null;
        }
    }

    /** Fetches the latest published GitHub Release (falls back to newest release if /latest is 404). */
    public ReleaseInfo fetchLatestRelease() throws IOException {
        try {
            String body = httpGetString(RELEASES_API_BASE + "/latest");
            return parseRelease(new JSONObject(body));
        } catch (HttpStatusException e) {
            if (e.code == 404) {
                List<ReleaseInfo> releases = fetchReleases(1);
                if (!releases.isEmpty()) return releases.get(0);
            }
            throw e;
        } catch (JSONException e) {
            throw new IOException("Failed to parse GitHub latest release response", e);
        }
    }

    /** Fetches a specific GitHub Release by tag name. */
    public ReleaseInfo fetchReleaseByTag(String tagName) throws IOException {
        String encoded = URLEncoder.encode(tagName, "UTF-8").replace("+", "%20");
        String body = httpGetString(RELEASES_API_BASE + "/tags/" + encoded);
        try {
            return parseRelease(new JSONObject(body));
        } catch (JSONException e) {
            throw new IOException("Failed to parse GitHub release for tag " + tagName, e);
        }
    }

    /** Fetches recent GitHub Releases (excluding drafts) for the Season / Year Picker. */
    public List<ReleaseInfo> fetchReleases(int perPage) throws IOException {
        int clamped = Math.max(1, Math.min(perPage, 50));
        String body = httpGetString(RELEASES_API_BASE + "?per_page=" + clamped);
        try {
            JSONArray arr = new JSONArray(body);
            List<ReleaseInfo> result = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                if (obj.optBoolean("draft", false)) continue;
                ReleaseInfo info = parseRelease(obj);
                if (!info.getJsonAssets().isEmpty()) {
                    result.add(info);
                }
            }
            return result;
        } catch (JSONException e) {
            throw new IOException("Failed to parse GitHub releases list", e);
        }
    }

    /**
     * Fetches the .json, .csv, .md, and .xml assets from the latest GitHub Release.
     */
    public List<ReleaseAsset> fetchLatestAssets() throws IOException {
        return fetchLatestRelease().assets;
    }

    /** Selects the best primary JSON asset inside a release. */
    public static ReleaseAsset pickPrimaryJsonAsset(ReleaseInfo release, String preferredAssetName) {
        if (release == null) return null;
        List<ReleaseAsset> jsons = release.getJsonAssets();
        if (jsons.isEmpty()) return null;

        if (preferredAssetName != null && !preferredAssetName.isEmpty()) {
            for (ReleaseAsset a : jsons) {
                if (preferredAssetName.equals(a.name)) return a;
            }
        }
        if (jsons.size() == 1) return jsons.get(0);

        String normalizedTag = release.tagName == null ? ""
                : release.tagName.toLowerCase(Locale.ROOT).replace("-start", "");
        for (ReleaseAsset a : jsons) {
            String lower = a.name.toLowerCase(Locale.ROOT);
            if (!normalizedTag.isEmpty() && lower.contains(normalizedTag)) {
                return a;
            }
        }
        // On year-end releases, prefer the compiled <tag>-<year>.json (fewer hyphens than <tag>-<season>-<year>.json)
        ReleaseAsset shortest = jsons.get(0);
        for (ReleaseAsset a : jsons) {
            if (a.name.length() < shortest.name.length()) {
                shortest = a;
            }
        }
        return shortest;
    }

    /**
     * Downloads a release asset's text content directly from its browser_download_url.
     */
    public String downloadAssetContent(ReleaseAsset asset) throws IOException {
        return httpGetString(asset.downloadUrl);
    }

    /**
     * Downloads a release asset to a local file in the given directory.
     */
    public File downloadAssetToFile(ReleaseAsset asset, File targetDir) throws IOException {
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            throw new IOException("Could not create directory: " + targetDir.getAbsolutePath());
        }
        File outFile = new File(targetDir, asset.name);
        HttpURLConnection conn = openConnection(asset.downloadUrl);
        try (InputStream in = conn.getInputStream();
             FileOutputStream out = new FileOutputStream(outFile)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
        } finally {
            conn.disconnect();
        }
        return outFile;
    }

    public static ReleaseInfo parseRelease(JSONObject release) throws JSONException {
        String tagName = release.optString("tag_name", "");
        String name = release.optString("name", tagName);
        if (name.isEmpty()) name = tagName;
        String publishedAt = release.optString("published_at", "");
        boolean prerelease = release.optBoolean("prerelease", false);

        JSONArray assetsJson = release.optJSONArray("assets");
        List<ReleaseAsset> assets = new ArrayList<>();
        if (assetsJson != null) {
            for (int i = 0; i < assetsJson.length(); i++) {
                JSONObject asset = assetsJson.getJSONObject(i);
                String assetName = asset.optString("name", "");
                if (isSupportedListFile(assetName)) {
                    String downloadUrl = asset.optString("browser_download_url", "");
                    long size = asset.optLong("size", 0L);
                    assets.add(new ReleaseAsset(tagName, assetName, downloadUrl, size));
                }
            }
        }
        return new ReleaseInfo(tagName, name, publishedAt, prerelease, assets);
    }

    public static String serializeReleases(List<ReleaseInfo> releases) {
        JSONArray arr = new JSONArray();
        for (ReleaseInfo r : releases) {
            try {
                JSONObject ro = new JSONObject();
                ro.put("tag_name", r.tagName);
                ro.put("name", r.name);
                ro.put("published_at", r.publishedAt);
                ro.put("prerelease", r.prerelease);
                JSONArray assetsArr = new JSONArray();
                for (ReleaseAsset a : r.assets) {
                    JSONObject ao = new JSONObject();
                    ao.put("name", a.name);
                    ao.put("browser_download_url", a.downloadUrl);
                    ao.put("size", a.sizeBytes);
                    assetsArr.put(ao);
                }
                ro.put("assets", assetsArr);
                arr.put(ro);
            } catch (JSONException ignored) {
            }
        }
        return arr.toString();
    }

    public static List<ReleaseInfo> deserializeReleases(String json) {
        List<ReleaseInfo> out = new ArrayList<>();
        if (json == null || json.trim().isEmpty()) return out;
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                out.add(parseRelease(arr.getJSONObject(i)));
            }
        } catch (JSONException ignored) {
        }
        return out;
    }

    private static boolean isSupportedListFile(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        for (String ext : SUPPORTED_EXTENSIONS) {
            if (lower.endsWith(ext)) {
                return true;
            }
        }
        return false;
    }

    private static String httpGetString(String urlString) throws IOException {
        HttpURLConnection conn = openConnection(urlString);
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
            return sb.toString();
        } finally {
            conn.disconnect();
        }
    }

    private static HttpURLConnection openConnection(String urlString) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlString).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(20000);
        if (urlString.contains("api.github.com")) {
            conn.setRequestProperty("Accept", "application/vnd.github+json");
        }
        conn.setRequestProperty("User-Agent", REPO_NAME + "-android");
        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) {
            String remaining = conn.getHeaderField("X-RateLimit-Remaining");
            conn.disconnect();
            if ((code == 403 || code == 429) && "0".equals(remaining)) {
                throw new HttpStatusException(code, "GitHub API rate limit exceeded");
            }
            throw new HttpStatusException(code, "HTTP " + code + " from " + urlString);
        }
        return conn;
    }

    public static class HttpStatusException extends IOException {
        public final int code;

        public HttpStatusException(int code, String message) {
            super(message);
            this.code = code;
        }
    }
}
