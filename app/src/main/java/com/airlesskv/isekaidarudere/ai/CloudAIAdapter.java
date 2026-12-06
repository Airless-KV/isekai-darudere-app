package com.airlesskv.isekaidarudere.ai;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.os.Build;
import android.util.Log;

import com.airlesskv.isekaidarudere.BuildConfig;
import com.airlesskv.isekaidarudere.data.local.AnimeEntity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Online answers: sends the user's question, conversation history, and the most
 * relevant cached seasonal isekai entries to Gemini for grounded Q&A.
 * Returns null when offline or unconfigured so LocalNanoAIEngine answers locally.
 */
public class CloudAIAdapter implements LocalNanoAIEngine.CloudFallbackProvider {

    private static final String TAG = "CloudAIAdapter";
    private static final String GEMINI_BASE_URL =
            "https://generativelanguage.googleapis.com/v1beta/models/";
    private static final String[] CANDIDATE_MODELS = {
            "gemini-3.5-flash-lite",
            "gemini-3.6-flash"
    };

    private static final int MAX_CONTEXT_ANIME = 25;
    private static final int MAX_SYNOPSIS_CHARS = 320;
    private static final int MAX_HISTORY_TURNS = 6;

    private final Context context;

    public CloudAIAdapter(Context context) {
        this.context = context != null ? context.getApplicationContext() : null;
    }

    public boolean isOnline() {
        if (context == null) return false;
        try {
            ConnectivityManager cm = (ConnectivityManager)
                    context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                android.net.Network network = cm.getActiveNetwork();
                if (network == null) return false;
                NetworkCapabilities capabilities = cm.getNetworkCapabilities(network);
                return capabilities != null && (
                        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                );
            } else {
                @SuppressWarnings("deprecation")
                NetworkInfo netInfo = cm.getActiveNetworkInfo();
                return netInfo != null && netInfo.isConnected();
            }
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean hasApiKey() {
        String key = BuildConfig.GEMINI_API_KEY;
        return key != null && !key.trim().isEmpty() && !key.equals("null");
    }

    @Override
    public LocalNanoAIEngine.NanoAIResult queryCloudFallback(String userQuery,
                                                            List<AnimeEntity> entries,
                                                            List<LocalNanoAIEngine.Turn> history) {
        if (!hasApiKey() || !isOnline()) {
            return null;
        }

        List<AnimeEntity> contextEntries = pickContextEntries(userQuery, entries);
        String apiKey = BuildConfig.GEMINI_API_KEY.trim();

        for (String modelName : CANDIDATE_MODELS) {
            try {
                JSONObject reply = callGemini(modelName, userQuery, contextEntries, history, apiKey);
                if (reply == null) continue;

                String answer = reply.optString("answer", "").trim();
                if (answer.isEmpty()) continue;

                List<AnimeEntity> used = new ArrayList<>();
                JSONArray ids = reply.optJSONArray("source_ids");
                if (ids != null) {
                    for (int i = 0; i < ids.length() && used.size() < 4; i++) {
                        int index = ids.optInt(i, 0) - 1;
                        if (index >= 0 && index < contextEntries.size()
                                && !used.contains(contextEntries.get(index))) {
                            used.add(contextEntries.get(index));
                        }
                    }
                }
                return new LocalNanoAIEngine.NanoAIResult(
                        answer,
                        LocalNanoAIEngine.Intent.SEARCH,
                        0.95f,
                        false,
                        used
                );
            } catch (Exception e) {
                Log.w(TAG, "Gemini call failed for " + modelName + ": " + e.getMessage());
            }
        }
        return null;
    }

    private List<AnimeEntity> pickContextEntries(String query, List<AnimeEntity> entries) {
        if (entries == null || entries.isEmpty()) return Collections.emptyList();

        Set<String> words = new HashSet<>();
        for (String w : query.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (w.length() > 2) words.add(w);
        }

        List<AnimeEntity> ranked = new ArrayList<>(entries);
        ranked.sort((a, b) -> {
            int sa = matchScore(a, words);
            int sb = matchScore(b, words);
            if (sa != sb) return Integer.compare(sb, sa);
            double scoreA = a.score != null ? a.score : 0.0;
            double scoreB = b.score != null ? b.score : 0.0;
            return Double.compare(scoreB, scoreA);
        });

        return ranked.subList(0, Math.min(MAX_CONTEXT_ANIME, ranked.size()));
    }

    private static int matchScore(AnimeEntity a, Set<String> words) {
        if (words.isEmpty()) return 0;
        String text = (safe(a.displayTitle()) + " " + safe(a.title) + " " + safe(a.studio)
                + " " + safe(a.genres) + " " + safe(a.isekaiTypeLabel())
                + " " + safe(a.broadcastDay) + " " + safe(a.synopsis)).toLowerCase(Locale.ROOT);
        int score = 0;
        for (String w : words) {
            if (text.contains(w)) score++;
        }
        return score;
    }

    private JSONObject callGemini(String modelName, String userQuery,
                                  List<AnimeEntity> entries,
                                  List<LocalNanoAIEngine.Turn> history,
                                  String apiKey) throws Exception {
        URL url = new URL(GEMINI_BASE_URL + modelName + ":generateContent");
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        conn.setRequestProperty("x-goog-api-key", apiKey);
        conn.setConnectTimeout(6000);
        conn.setReadTimeout(15000);
        conn.setDoOutput(true);

        JSONObject root = new JSONObject();
        root.put("systemInstruction", new JSONObject()
                .put("parts", new JSONArray().put(new JSONObject()
                        .put("text", buildInstructions(entries)))));

        JSONArray contents = new JSONArray();
        if (history != null) {
            int start = Math.max(0, history.size() - MAX_HISTORY_TURNS);
            for (int i = start; i < history.size(); i++) {
                LocalNanoAIEngine.Turn turn = history.get(i);
                if (turn.text == null || turn.text.trim().isEmpty()) continue;
                contents.put(new JSONObject()
                        .put("role", turn.fromUser ? "user" : "model")
                        .put("parts", new JSONArray().put(new JSONObject().put("text", turn.text.trim()))));
            }
        }
        contents.put(new JSONObject()
                .put("role", "user")
                .put("parts", new JSONArray().put(new JSONObject().put("text", userQuery.trim()))));
        root.put("contents", contents);

        JSONObject schema = new JSONObject()
                .put("type", "object")
                .put("properties", new JSONObject()
                        .put("answer", new JSONObject().put("type", "string"))
                        .put("source_ids", new JSONObject()
                                .put("type", "array")
                                .put("items", new JSONObject().put("type", "integer"))))
                .put("required", new JSONArray().put("answer").put("source_ids"));

        root.put("generationConfig", new JSONObject()
                .put("temperature", 0.3)
                .put("responseMimeType", "application/json")
                .put("responseJsonSchema", schema));

        byte[] requestBody = root.toString().getBytes(StandardCharsets.UTF_8);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(requestBody);
        }

        int statusCode = conn.getResponseCode();
        if (statusCode < 200 || statusCode >= 300) {
            Log.w(TAG, "Gemini " + modelName + " returned HTTP " + statusCode + ": "
                    + readStream(conn.getErrorStream()));
            return null;
        }

        JSONObject response = new JSONObject(readStream(conn.getInputStream()));
        JSONArray candidates = response.optJSONArray("candidates");
        if (candidates == null || candidates.length() == 0) return null;
        JSONObject content = candidates.getJSONObject(0).optJSONObject("content");
        if (content == null) return null;
        JSONArray parts = content.optJSONArray("parts");
        if (parts == null) return null;

        StringBuilder text = new StringBuilder();
        for (int p = 0; p < parts.length(); p++) {
            JSONObject part = parts.optJSONObject(p);
            if (part != null && !part.optBoolean("thought", false)) {
                text.append(part.optString("text", ""));
            }
        }
        if (text.length() == 0) return null;
        return new JSONObject(text.toString());
    }

    private String buildInstructions(List<AnimeEntity> entries) {
        String today = new SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.US).format(new Date());
        StringBuilder sb = new StringBuilder();
        sb.append("You are Darudere Assistant, a concise anime guide inside the Isekai Darudere Android app.\n")
                .append("Today is ").append(today).append(".\n\n")
                .append("Rules:\n")
                .append("- Answer strictly from the cached seasonal anime entries provided below (synced from MyAnimeList and AniList).\n")
                .append("- Be concise (2–5 sentences or short bullet points). Use **bold** for anime titles.\n")
                .append("- Never invent scores, studios, airing days, or prequel relations not present in the data.\n")
                .append("- In source_ids, list the 1-based numbers of the entries you referenced (never write [1] in the prose).\n\n");

        if (entries.isEmpty()) {
            sb.append("No seasonal anime entries are cached yet.\n");
            return sb.toString();
        }

        sb.append("Cached seasonal anime entries:\n");
        for (int i = 0; i < entries.size(); i++) {
            AnimeEntity a = entries.get(i);
            sb.append("\n[").append(i + 1).append("] ").append(a.displayTitle());
            if (!a.secondaryTitle().isEmpty()) sb.append(" (").append(a.secondaryTitle()).append(")");
            sb.append(" | Type: ").append(a.isekaiTypeLabel())
                    .append(" | Format: ").append(safe(a.format));
            if (a.episodes != null) sb.append(" | Eps: ").append(a.episodes);
            if (a.score != null) sb.append(" | Score: ").append(a.score);
            if (!safe(a.studio).isEmpty()) sb.append(" | Studio: ").append(a.studio);
            if (!safe(a.genres).isEmpty()) sb.append(" | Genres: ").append(a.genres);
            if (!safe(a.premieredOn).isEmpty()) sb.append(" | Premiere: ").append(a.premieredOn);
            if (!safe(a.broadcastDay).isEmpty()) sb.append(" | Airs: ").append(a.broadcastDay);
            if (a.isSequel) sb.append(" | Sequel/Continuation");
            sb.append("\n");
            String syn = safe(a.synopsis).trim();
            if (syn.length() > MAX_SYNOPSIS_CHARS) syn = syn.substring(0, MAX_SYNOPSIS_CHARS) + "...";
            if (!syn.isEmpty()) sb.append("Synopsis: ").append(syn).append("\n");
        }
        return sb.toString();
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    private static String readStream(InputStream is) {
        if (is == null) return "";
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }
}
