package com.phoneproof.agent;

import org.json.JSONException;
import org.json.JSONObject;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Map;

/**
 * Builds canonical JSON payloads compatible with PhoneProof's LocalWebDiagnosticServer
 * and strictly restricts outbound HTTP posts to private LAN/hotspot/loopback IPv4 hosts.
 */
public final class AgentPayloadBuilder {

    private AgentPayloadBuilder() {
    }

    /**
     * Normalizes a controller URL pasted from PhoneProof's QR screen into its /submit endpoint.
     */
    public static String normalizeSubmitUrl(String rawUrl) {
        if (rawUrl == null) {
            return "";
        }
        String trimmed = rawUrl.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        if (trimmed.isEmpty()) {
            return "";
        }
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            trimmed = "http://" + trimmed;
        }
        if (!trimmed.endsWith("/submit")) {
            trimmed = trimmed + "/submit";
        }
        return trimmed;
    }

    /**
     * Enforces offline-only security: PhoneProofAgent refuses to send data to public internet hosts.
     */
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
                    || (a == 127)
                    || (a == 192 && b == 168)
                    || (a == 172 && b >= 16 && b <= 31);
        } catch (URISyntaxException | NumberFormatException ex) {
            return false;
        }
    }

    public static String buildJson(
            AgentSnapshotCollector.AgentSnapshot snap,
            Map<String, String> manualStatuses,
            int touchCoveragePct,
            int maxTouchPointsSeen,
            String micSummary,
            String notes
    ) throws JSONException {
        JSONObject root = new JSONObject();
        root.put("agentMode", true);
        root.put("deviceLabel", snap.deviceLabel);
        root.put("touchCoveragePct", touchCoveragePct);
        root.put("maxTouchPointsSeen", maxTouchPointsSeen);
        root.put("notes", notes == null ? "" : notes.trim());
        String stressObs = snap.actualValues.get("bat_charging_obs");
        root.put("fullSummary", snap.readableSummary
                + (stressObs == null || stressObs.isEmpty() ? "" : "\nBattery Stress Test: " + stressObs)
                + (micSummary == null || micSummary.isEmpty() ? "" : "\nMicrophone: " + micSummary));

        JSONObject results = new JSONObject();
        for (Map.Entry<String, String> e : snap.autoStatuses.entrySet()) {
            results.put(e.getKey(), e.getValue());
        }
        for (Map.Entry<String, String> e : manualStatuses.entrySet()) {
            results.put(e.getKey(), e.getValue());
        }
        root.put("results", results);

        JSONObject actualValues = new JSONObject();
        for (Map.Entry<String, String> e : snap.actualValues.entrySet()) {
            actualValues.put(e.getKey(), e.getValue());
        }
        if (touchCoveragePct > 0 || maxTouchPointsSeen > 0) {
            actualValues.put("tch_zones", "Touch coverage " + touchCoveragePct + "% (max " + maxTouchPointsSeen + " fingers)");
            actualValues.put("tch_multitouch", "Max simultaneous touches: " + maxTouchPointsSeen);
        }
        if (micSummary != null && !micSummary.isEmpty()) {
            actualValues.put("aud_microphone", micSummary);
        }
        root.put("actualValues", actualValues);

        return root.toString(2);
    }
}
