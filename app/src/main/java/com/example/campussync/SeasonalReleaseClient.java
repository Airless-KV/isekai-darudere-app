package com.example.campussync;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Fetches seasonal list assets (.json, .csv, .md, .xml) directly from GitHub Releases
 * so any APK version can pull the latest lists without visiting the releases page.
 */
public class SeasonalReleaseClient {

    private static final String REPO_OWNER = "Airless-KV";
    private static final String REPO_NAME = "isekai-darudere";
    private static final String LATEST_RELEASE_API =
            "https://api.github.com/repos/" + REPO_OWNER + "/" + REPO_NAME + "/releases/latest";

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

    /**
     * Fetches the .json, .csv, .md, and .xml assets from the latest GitHub Release.
     */
    public List<ReleaseAsset> fetchLatestAssets() throws IOException {
        String body = httpGetString(LATEST_RELEASE_API);
        try {
            JSONObject release = new JSONObject(body);
            String tagName = release.optString("tag_name", "");
            JSONArray assets = release.optJSONArray("assets");
            List<ReleaseAsset> result = new ArrayList<>();
            if (assets == null) {
                return result;
            }
            for (int i = 0; i < assets.length(); i++) {
                JSONObject asset = assets.getJSONObject(i);
                String name = asset.optString("name", "");
                if (isSupportedListFile(name)) {
                    String downloadUrl = asset.optString("browser_download_url", "");
                    long size = asset.optLong("size", 0L);
                    result.add(new ReleaseAsset(tagName, name, downloadUrl, size));
                }
            }
            return result;
        } catch (Exception e) {
            throw new IOException("Failed to parse GitHub release response", e);
        }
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

    private static boolean isSupportedListFile(String name) {
        String lower = name.toLowerCase();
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
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        conn.setRequestProperty("User-Agent", REPO_NAME + "-android");
        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) {
            conn.disconnect();
            throw new IOException("HTTP " + code + " from " + urlString);
        }
        return conn;
    }
}
