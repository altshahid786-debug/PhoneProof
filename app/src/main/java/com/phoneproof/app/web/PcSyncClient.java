package com.phoneproof.app.web;

import androidx.annotation.NonNull;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Offline local-LAN HTTP client for connecting PhoneProof Android <-> PhoneProof Windows Desktop.
 *
 * Security: Strictly refuses public internet hosts; only allows RFC-1918 private LAN IPs
 * (10.x.x.x, 172.16-31.x.x, 192.168.x.x) and loopback (127.x.x.x / localhost).
 */
public final class PcSyncClient {
    private static final int MAX_RESPONSE_BYTES = 1_048_576;

    public static final class RemoteBundleSummary {
        public final String id;
        public final String deviceLabel;
        public final String targetPlatform;
        public final String controllerPlatform;
        public final String status;

        public RemoteBundleSummary(
                String id,
                String deviceLabel,
                String targetPlatform,
                String controllerPlatform,
                String status
        ) {
            this.id = id;
            this.deviceLabel = deviceLabel;
            this.targetPlatform = targetPlatform;
            this.controllerPlatform = controllerPlatform;
            this.status = status;
        }

        public String displayText() {
            return deviceLabel + " [" + targetPlatform + " via " + controllerPlatform + "] — " + status;
        }
    }

    private PcSyncClient() {
    }

    public static String normalizeBaseUrl(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        if (trimmed.isEmpty()) {
            return "";
        }
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            trimmed = "http://" + trimmed;
        }
        return trimmed;
    }

    public static boolean isAllowedLocalHost(String urlString) {
        if (urlString == null || urlString.trim().isEmpty()) {
            return false;
        }
        try {
            URI uri = new URI(urlString.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) {
                return false;
            }
            if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
                return false;
            }
            if ("localhost".equalsIgnoreCase(host)) {
                return true;
            }
            String[] parts = host.split("\\.");
            if (parts.length != 4) {
                return false;
            }
            int[] octets = new int[4];
            for (int i = 0; i < 4; i++) {
                int v = Integer.parseInt(parts[i]);
                if (v < 0 || v > 255) {
                    return false;
                }
                octets[i] = v;
            }
            int a = octets[0];
            int b = octets[1];
            return a == 10
                    || a == 127
                    || (a == 192 && b == 168)
                    || (a == 172 && b >= 16 && b <= 31);
        } catch (URISyntaxException | NumberFormatException ex) {
            return false;
        }
    }

    @NonNull
    public static String checkStatus(@NonNull String rawBaseUrl) throws IOException, JSONException {
        String base = requireAllowed(rawBaseUrl);
        String body = httpGet(base + "/status");
        JSONObject obj = new JSONObject(body);
        return "Connected to " + obj.optString("app", "PhoneProof Windows")
                + " (" + obj.optString("appVersion", "?") + ") • "
                + obj.optInt("bundleCount", 0) + " session(s) on PC.";
    }

    public static void pushBundle(@NonNull String rawBaseUrl, @NonNull String bundleJson) throws IOException {
        String base = requireAllowed(rawBaseUrl);
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(base + "/bundle").openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(8000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            byte[] bytes = bundleJson.getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(bytes);
            }
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IOException("PC rejected bundle (HTTP " + code + ").");
            }
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    @NonNull
    public static List<RemoteBundleSummary> listBundles(@NonNull String rawBaseUrl)
            throws IOException, JSONException {
        String base = requireAllowed(rawBaseUrl);
        String body = httpGet(base + "/bundles");
        JSONObject root = new JSONObject(body);
        JSONArray arr = root.optJSONArray("bundles");
        List<RemoteBundleSummary> list = new ArrayList<>();
        if (arr == null) {
            return list;
        }
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            list.add(new RemoteBundleSummary(
                    o.optString("id", ""),
                    o.optString("device_label", "Unnamed"),
                    o.optString("target_platform", "UNKNOWN"),
                    o.optString("controller_platform", "WINDOWS"),
                    o.optString("status", "IN_PROGRESS")
            ));
        }
        return list;
    }

    @NonNull
    public static String fetchBundleJson(@NonNull String rawBaseUrl, @NonNull String uuid) throws IOException {
        String base = requireAllowed(rawBaseUrl);
        return httpGet(base + "/bundle/" + uuid.trim());
    }

    private static String requireAllowed(String rawBaseUrl) throws IOException {
        String base = normalizeBaseUrl(rawBaseUrl);
        if (!isAllowedLocalHost(base)) {
            throw new IOException("Blocked: URL must be a local Wi-Fi/Hotspot IP (192.168.x.x, 10.x.x.x, 172.16-31.x.x, or localhost).");
        }
        return base;
    }

    private static String httpGet(String targetUrl) throws IOException {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(targetUrl).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(8000);
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IOException("HTTP " + code + " from PC bridge.");
            }
            try (InputStream is = conn.getInputStream();
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int remaining = MAX_RESPONSE_BYTES;
                while (remaining > 0) {
                    int n = is.read(buf, 0, Math.min(buf.length, remaining));
                    if (n < 0) {
                        break;
                    }
                    out.write(buf, 0, n);
                    remaining -= n;
                }
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }
}
