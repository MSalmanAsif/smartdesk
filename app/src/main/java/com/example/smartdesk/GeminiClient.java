package com.example.smartdesk;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class GeminiClient {

    private static final String API_KEY = "openai/gpt-oss-20b";
    private static final String ENDPOINT = "https://api.groq.com/openai/v1/chat/completions";
    private static final String MODEL = "openai/gpt-oss-20b";

    public static class AiResponse {
        public final String reply;
        public final String intent; // LOG_VISITOR, CHECK_STATUS, DIRECTORY_INFO, GENERAL_CHAT
        public final String name;
        public final String host;
        public final String purpose;
        public final String urgency; // LOW, NORMAL, HIGH
        public final String lookupQuery;

        public AiResponse(String reply, String intent, String name, String host,
                          String purpose, String urgency, String lookupQuery) {
            this.reply = reply;
            this.intent = intent;
            this.name = name;
            this.host = host;
            this.purpose = purpose;
            this.urgency = urgency;
            this.lookupQuery = lookupQuery;
        }
    }

    public interface Callback {
        void onResult(AiResponse response);
        void onError(String error);
    }

    public static void ask(String liveDirectory, String extraKnowledge,
                           List<JSONObject> history, String userSpeech, Callback cb) {
        new Thread(() -> {
            try {
                String systemPrompt = "You are SmartDesk AI, an autonomous front-desk voice receptionist.\n"
                        + "LIVE STAFF DIRECTORY:\n" + liveDirectory + "\n"
                        + "EXTRA OFFICE NOTES:\n" + extraKnowledge + "\n\n"
                        + "RULES:\n"
                        + "1. Respond ONLY in valid JSON with these exact keys:\n"
                        + "{\"reply\":\"short natural spoken response\","
                        + "\"intent\":\"LOG_VISITOR|CHECK_STATUS|DIRECTORY_INFO|GENERAL_CHAT\","
                        + "\"name\":\"visitor name or empty\","
                        + "\"host\":\"staff name or empty\","
                        + "\"purpose\":\"reason or empty\","
                        + "\"urgency\":\"LOW|NORMAL|HIGH\","
                        + "\"lookup_query\":\"pass code or name if checking status\"}\n"
                        + "2. Use LOG_VISITOR ONLY once you have at least the visitor's name AND who they want to meet.\n"
                        + "3. If a host is marked BUSY or AWAY, inform the visitor politely before logging.\n"
                        + "4. Keep replies concise (1-2 sentences) since they are spoken aloud via TTS.";

                JSONArray messages = new JSONArray();
                messages.put(new JSONObject().put("role", "system").put("content", systemPrompt));

                // Include rolling conversation history (multi-turn memory)
                for (JSONObject turn : history) {
                    messages.put(turn);
                }
                messages.put(new JSONObject().put("role", "user").put("content", userSpeech));

                JSONObject body = new JSONObject()
                        .put("model", MODEL)
                        .put("messages", messages)
                        .put("response_format", new JSONObject().put("type", "json_object"))
                        .put("temperature", 0.25);

                HttpURLConnection conn = (HttpURLConnection) new URL(ENDPOINT).openConnection();
                conn.setRequestMethod("POST");
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setRequestProperty("Authorization", "Bearer " + API_KEY);
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(20000);
                conn.setDoOutput(true);

                try (OutputStream os = conn.getOutputStream()) {
                    os.write(body.toString().getBytes(StandardCharsets.UTF_8));
                }

                int code = conn.getResponseCode();
                InputStream is = (code >= 200 && code < 300)
                        ? conn.getInputStream()
                        : conn.getErrorStream();

                BufferedReader br = new BufferedReader(new InputStreamReader(is));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();

                if (code < 200 || code >= 300) {
                    cb.onError("HTTP " + code + ": " + sb.toString());
                    return;
                }

                JSONObject root = new JSONObject(sb.toString());
                String rawJson = root.getJSONArray("choices")
                        .getJSONObject(0)
                        .getJSONObject("message")
                        .getString("content");

                JSONObject p = new JSONObject(rawJson);
                cb.onResult(new AiResponse(
                        p.optString("reply", "How may I help you?"),
                        p.optString("intent", "GENERAL_CHAT"),
                        p.optString("name", ""),
                        p.optString("host", ""),
                        p.optString("purpose", "General Visit"),
                        p.optString("urgency", "NORMAL"),
                        p.optString("lookup_query", "")
                ));
            } catch (Exception e) {
                cb.onError(e.toString());
            }
        }).start();
    }
}