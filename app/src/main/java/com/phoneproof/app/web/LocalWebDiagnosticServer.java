package com.phoneproof.app.web;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Temporary, token-protected, offline local HTTP server bound strictly on demand when the
 * technician starts a Zero-Developer-Mode QR Browser Self-Test.
 *
 * Security & privacy:
 * - Zero outbound internet calls, zero analytics, zero cloud.
 * - Random 16-hex-char session path token; all other paths return 404.
 * - Request body capped at 32 KB.
 * - Stops immediately when the technician exits or taps Stop.
 */
public final class LocalWebDiagnosticServer {
    private static final int DEFAULT_PORT = 8765;
    private static final int MAX_BODY_BYTES = 32 * 1024;
    private static final int MAX_HEADER_BYTES = 16 * 1024;

    public static final class WebSubmission {
        private final String deviceLabel;
        private final String summaryText;
        private final String notes;
        private final int touchCoveragePct;
        private final int maxTouchPointsSeen;
        private final Map<String, String> testStatuses;
        private final Map<String, String> actualValues;
        private final boolean agentMode;
        private final long receivedAtMs;

        public WebSubmission(
                String deviceLabel,
                String summaryText,
                String notes,
                int touchCoveragePct,
                int maxTouchPointsSeen,
                Map<String, String> testStatuses,
                Map<String, String> actualValues,
                boolean agentMode,
                long receivedAtMs
        ) {
            this.deviceLabel = deviceLabel;
            this.summaryText = summaryText;
            this.notes = notes;
            this.touchCoveragePct = touchCoveragePct;
            this.maxTouchPointsSeen = maxTouchPointsSeen;
            this.testStatuses = Collections.unmodifiableMap(new HashMap<>(testStatuses));
            this.actualValues = Collections.unmodifiableMap(new HashMap<>(actualValues));
            this.agentMode = agentMode;
            this.receivedAtMs = receivedAtMs;
        }

        public String getDeviceLabel() {
            return deviceLabel;
        }

        public String getSummaryText() {
            return summaryText;
        }

        public String getNotes() {
            return notes;
        }

        public int getTouchCoveragePct() {
            return touchCoveragePct;
        }

        public int getMaxTouchPointsSeen() {
            return maxTouchPointsSeen;
        }

        public Map<String, String> getTestStatuses() {
            return testStatuses;
        }

        public Map<String, String> getActualValues() {
            return actualValues;
        }

        public boolean isAgentMode() {
            return agentMode;
        }

        public long getReceivedAtMs() {
            return receivedAtMs;
        }
    }

    public interface Listener {
        void onSubmissionReceived(@NonNull WebSubmission submission);

        void onServerError(@NonNull String message);
    }

    private final Listener listener;
    private volatile boolean running = false;
    @Nullable
    private ServerSocket serverSocket;
    @Nullable
    private ExecutorService executor;
    private String token = "";
    private String activeUrl = "";

    public LocalWebDiagnosticServer(@NonNull Listener listener) {
        this.listener = listener;
    }

    public boolean isRunning() {
        return running;
    }

    public String getActiveUrl() {
        return activeUrl;
    }

    @Nullable
    public String start() {
        stop();
        String ip = findLocalLanIp();
        if (ip == null) {
            listener.onServerError(
                    "No local Wi-Fi or Hotspot IP found. Turn on Mobile Hotspot on THIS phone and connect the other phone to it (no internet data needed), or connect both phones to the same Wi-Fi.");
            return null;
        }

        byte[] tokenBytes = new byte[8];
        new SecureRandom().nextBytes(tokenBytes);
        StringBuilder tok = new StringBuilder(16);
        for (byte b : tokenBytes) {
            tok.append(String.format(Locale.US, "%02x", b & 0xFF));
        }
        token = tok.toString();

        try {
            ServerSocket ss = new ServerSocket();
            ss.setReuseAddress(true);
            try {
                ss.bind(new java.net.InetSocketAddress(DEFAULT_PORT));
            } catch (IOException busy) {
                ss.bind(new java.net.InetSocketAddress(0));
            }
            serverSocket = ss;
            int boundPort = ss.getLocalPort();
            activeUrl = "http://" + ip + ":" + boundPort + "/t/" + token;
            running = true;

            executor = Executors.newCachedThreadPool(r -> {
                Thread t = new Thread(r, "phoneproof-local-qr");
                t.setDaemon(true);
                return t;
            });
            executor.execute(() -> acceptLoop(ss));
            return activeUrl;
        } catch (IOException ex) {
            running = false;
            listener.onServerError("Could not start local server: " + ex.getMessage());
            return null;
        }
    }

    public void stop() {
        running = false;
        activeUrl = "";
        ServerSocket ss = serverSocket;
        serverSocket = null;
        if (ss != null) {
            try {
                ss.close();
            } catch (IOException ignored) {
                // Closing socket wakes accept()
            }
        }
        ExecutorService exec = executor;
        executor = null;
        if (exec != null) {
            exec.shutdownNow();
        }
    }

    private void acceptLoop(ServerSocket ss) {
        while (running && !ss.isClosed()) {
            try {
                Socket client = ss.accept();
                client.setSoTimeout(8000);
                ExecutorService exec = executor;
                if (exec != null && !exec.isShutdown()) {
                    exec.execute(() -> handleClient(client));
                } else {
                    client.close();
                }
            } catch (IOException ex) {
                if (running) {
                    listener.onServerError("Local server stopped: " + ex.getMessage());
                }
                break;
            }
        }
    }

    private void handleClient(Socket socket) {
        try (Socket s = socket;
             InputStream in = new BufferedInputStream(s.getInputStream());
             OutputStream out = s.getOutputStream()) {

            ByteArrayOutputStream headerBuf = new ByteArrayOutputStream();
            int prev = 0, curr;
            int state = 0;
            while (headerBuf.size() < MAX_HEADER_BYTES && (curr = in.read()) != -1) {
                headerBuf.write(curr);
                if (state == 0 && curr == '\r') state = 1;
                else if (state == 1 && curr == '\n') state = 2;
                else if (state == 2 && curr == '\r') state = 3;
                else if (state == 3 && curr == '\n') break;
                else state = (curr == '\r') ? 1 : 0;
                prev = curr;
            }
            String headerText = headerBuf.toString(StandardCharsets.US_ASCII.name());
            String[] lines = headerText.split("\r\n");
            if (lines.length == 0) {
                return;
            }
            String[] requestLine = lines[0].split(" ");
            if (requestLine.length < 2) {
                writeResponse(out, 400, "Bad Request", "text/plain", "Bad Request");
                return;
            }
            String method = requestLine[0];
            String path = requestLine[1];
            int qIdx = path.indexOf('?');
            if (qIdx >= 0) {
                path = path.substring(0, qIdx);
            }

            String basePath = "/t/" + token;
            if ("GET".equals(method) && basePath.equals(path)) {
                writeResponse(out, 200, "OK", "text/html; charset=utf-8",
                        LocalWebDiagnosticHtml.buildPage(token));
                return;
            }

            if ("POST".equals(method) && (basePath + "/submit").equals(path)) {
                int contentLength = 0;
                for (int i = 1; i < lines.length; i++) {
                    String lower = lines[i].toLowerCase(Locale.US);
                    if (lower.startsWith("content-length:")) {
                        try {
                            contentLength = Integer.parseInt(lines[i].substring(15).trim());
                        } catch (NumberFormatException ignored) {
                            contentLength = 0;
                        }
                    }
                }
                if (contentLength <= 0 || contentLength > MAX_BODY_BYTES) {
                    writeResponse(out, 413, "Payload Too Large", "text/plain", "Invalid body size");
                    return;
                }
                byte[] body = new byte[contentLength];
                int read = 0;
                while (read < contentLength) {
                    int n = in.read(body, read, contentLength - read);
                    if (n < 0) break;
                    read += n;
                }
                String jsonStr = new String(body, 0, read, StandardCharsets.UTF_8);
                WebSubmission sub = parseSubmission(jsonStr);
                listener.onSubmissionReceived(sub);
                writeResponse(out, 200, "OK", "application/json", "{\"ok\":true}");
                return;
            }

            writeResponse(out, 404, "Not Found", "text/plain", "Not Found");
        } catch (IOException | JSONException ex) {
            listener.onServerError("Client error: " + ex.getMessage());
        }
    }

    private static WebSubmission parseSubmission(String jsonStr) throws JSONException {
        JSONObject root = new JSONObject(jsonStr);
        boolean agentMode = root.optBoolean("agentMode", false);
        String label = root.optString("deviceLabel", "").trim();
        String notes = root.optString("notes", "").trim();
        int touchPct = root.optInt("touchCoveragePct", 0);
        int maxTouch = root.optInt("maxTouchPointsSeen", 0);

        StringBuilder summary = new StringBuilder();
        String fullSummary = root.optString("fullSummary", "").trim();
        if (!fullSummary.isEmpty()) {
            summary.append(fullSummary);
        } else {
            JSONObject info = root.optJSONObject("info");
            if (info != null) {
                summary.append("Display: ").append(info.optInt("physW", 0))
                        .append("×").append(info.optInt("physH", 0))
                        .append(" px (DPR ").append(info.optDouble("dpr", 1.0)).append(")\n");
                summary.append("CPU Cores: ").append(info.optInt("cpuCores", 0)).append('\n');
                if (!info.isNull("deviceMemoryGB")) {
                    summary.append("RAM (approx): ").append(info.opt("deviceMemoryGB")).append(" GB\n");
                }
                summary.append("Touch Grid: ").append(touchPct).append("% • Max fingers: ")
                        .append(maxTouch).append('\n');
                summary.append("Battery (browser): ").append(info.optString("batteryText", "Unavailable")).append('\n');
                summary.append("UA: ").append(info.optString("ua", ""));
            }
        }

        Map<String, String> statuses = new HashMap<>();
        JSONObject resObj = root.optJSONObject("results");
        if (resObj != null) {
            Iterator<String> keys = resObj.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                String v = resObj.optString(k, "").trim().toUpperCase(Locale.US);
                if ("PASS".equals(v) || "WARNING".equals(v) || "FAIL".equals(v)
                        || "UNAVAILABLE".equals(v) || "NOT_TESTED".equals(v)) {
                    statuses.put(k, v);
                }
            }
        }

        Map<String, String> actualValues = new HashMap<>();
        JSONObject actualObj = root.optJSONObject("actualValues");
        if (actualObj != null) {
            Iterator<String> keys = actualObj.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                String v = actualObj.optString(k, "").trim();
                if (!v.isEmpty()) {
                    actualValues.put(k, v);
                }
            }
        }

        return new WebSubmission(label, summary.toString().trim(), notes,
                touchPct, maxTouch, statuses, actualValues, agentMode, System.currentTimeMillis());
    }

    private static void writeResponse(
            OutputStream out, int code, String reason, String contentType, String body
    ) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        String headers = "HTTP/1.1 " + code + " " + reason + "\r\n"
                + "Content-Type: " + contentType + "\r\n"
                + "Content-Length: " + bytes.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "X-Content-Type-Options: nosniff\r\n"
                + "Connection: close\r\n\r\n";
        out.write(headers.getBytes(StandardCharsets.US_ASCII));
        out.write(bytes);
        out.flush();
    }

    @Nullable
    public static String findLocalLanIp() {
        String fallback = null;
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            if (ifaces == null) {
                return null;
            }
            while (ifaces.hasMoreElements()) {
                NetworkInterface ni = ifaces.nextElement();
                if (!ni.isUp() || ni.isLoopback()) {
                    continue;
                }
                String name = ni.getName().toLowerCase(Locale.US);
                if (name.startsWith("rmnet") || name.startsWith("tun") || name.startsWith("ccmni")) {
                    continue;
                }
                boolean preferred = name.startsWith("wlan") || name.startsWith("ap")
                        || name.startsWith("swlan") || name.startsWith("p2p") || name.startsWith("eth");
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress() && addr.isSiteLocalAddress()) {
                        String host = addr.getHostAddress();
                        if (preferred) {
                            return host;
                        }
                        if (fallback == null) {
                            fallback = host;
                        }
                    }
                }
            }
        } catch (SocketException ignored) {
            return null;
        }
        return fallback;
    }
}
