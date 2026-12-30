package com.atyaf.shadd;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public class TelegramBridge {

    public interface Callback {
        void onResult(boolean ok, String message, JSONObject data);
    }

    public static void syncBotGetMe(String botToken, Callback cb) {
        new Thread(() -> {
            if (botToken == null || botToken.trim().isEmpty()) {
                cb.onResult(false, "لم يتم إدخال Bot Token", null);
                return;
            }
            try {
                URL url = new URL("https://api.telegram.org/bot" + botToken.trim() + "/getMe");
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(15000);
                int code = conn.getResponseCode();
                BufferedReader br = new BufferedReader(new InputStreamReader(
                        code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream(),
                        StandardCharsets.UTF_8));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                JSONObject json = new JSONObject(sb.toString());
                boolean ok = json.optBoolean("ok", false);
                cb.onResult(ok, ok ? "متصل بـ Bot API" : json.optString("description", "فشل الاتصال"), json);
            } catch (Exception e) {
                cb.onResult(false, e.getMessage(), null);
            }
        }).start();
    }

    public static void postJson(String endpointUrl, JSONObject payload, Callback cb) {
        new Thread(() -> {
            try {
                URL url = new URL(endpointUrl);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("POST");
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                conn.setDoOutput(true);
                conn.setConnectTimeout(20000);
                conn.setReadTimeout(30000);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(payload.toString().getBytes(StandardCharsets.UTF_8));
                }
                int code = conn.getResponseCode();
                BufferedReader br = new BufferedReader(new InputStreamReader(
                        code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream(),
                        StandardCharsets.UTF_8));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                JSONObject json = new JSONObject(sb.toString());
                boolean ok = json.optBoolean("ok", code >= 200 && code < 300);
                cb.onResult(ok, json.optString("message", json.toString()), json);
            } catch (Exception e) {
                cb.onResult(false, e.getMessage(), null);
            }
        }).start();
    }

    public static String encode(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }
}
