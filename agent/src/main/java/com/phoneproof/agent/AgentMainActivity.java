package com.phoneproof.agent;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.MediaStore;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.snackbar.Snackbar;
import com.phoneproof.agent.databinding.ActivityAgentMainBinding;

import org.json.JSONException;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Main screen for the optional temporary PhoneProof Agent companion APK.
 * Zero Developer Mode, zero USB Debugging, zero cloud, UPI-safe.
 */
public class AgentMainActivity extends AppCompatActivity {
    private static final String[] STATUS_CYCLE = {"NOT_TESTED", "PASS", "WARNING", "FAIL", "UNAVAILABLE"};
    private static final String[][] CONFIRM_ITEMS = {
            {"dsp_uniformity", "Display Uniformity / Dead Pixels"},
            {"dsp_burn_in", "Burn-In / Image Retention"},
            {"tch_zones", "Touchscreen Dead-Zone Grid"},
            {"tch_multitouch", "Multi-Touch / Gestures"},
            {"aud_speaker", "Speaker & Earpiece"},
            {"aud_microphone", "Microphone"},
            {"cam_rear", "Rear Camera, AF & Flash"},
            {"cam_front_video", "Front Camera & Video"},
            {"fnc_buttons_vibe", "Buttons & Vibration"},
            {"fnc_biometrics", "Fingerprint / Face Unlock"},
            {"fnc_nfc_wireless", "NFC / Wireless Charging"}
    };

    private ActivityAgentMainBinding binding;
    private AgentSnapshotCollector.AgentSnapshot latestSnapshot;
    private final AgentAudioHelper audioHelper = new AgentAudioHelper();
    private AgentBatteryStressHelper stressHelper;
    private String stressSummary = "";
    private String stressTestStatus = "";
    private final Map<String, String> manualStatuses = new LinkedHashMap<>();
    private final Map<String, MaterialButton> confirmButtons = new LinkedHashMap<>();
    private int touchCoveragePct = 0;
    private int maxTouchPointsSeen = 0;
    private String micSummary = "";

    private final ActivityResultLauncher<Intent> touchLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    touchCoveragePct = result.getData().getIntExtra(AgentTouchTestActivity.EXTRA_COVERAGE_PCT, 0);
                    maxTouchPointsSeen = result.getData().getIntExtra(AgentTouchTestActivity.EXTRA_MAX_TOUCHES, 0);
                    binding.tvTouchResult.setText("Touch coverage: " + touchCoveragePct
                            + "% • Max simultaneous fingers: " + maxTouchPointsSeen);
                    if (touchCoveragePct >= 95) {
                        setConfirmStatus("tch_zones", "PASS");
                    }
                    if (maxTouchPointsSeen >= 2) {
                        setConfirmStatus("tch_multitouch", "PASS");
                    }
                }
            });

    private final ActivityResultLauncher<String> micPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    runMicSample();
                } else {
                    binding.tvMicResult.setText("Microphone permission denied — mark Mic manually.");
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAgentMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        stressHelper = new AgentBatteryStressHelper(this);
        buildConfirmationRows();
        refreshHardware();

        binding.btnRefresh.setOnClickListener(v -> refreshHardware());
        binding.btnDisplayTest.setOnClickListener(v ->
                startActivity(new Intent(this, AgentDisplayTestActivity.class)));
        binding.btnTouchTest.setOnClickListener(v ->
                touchLauncher.launch(new Intent(this, AgentTouchTestActivity.class)));

        binding.btnToneStereo.setOnClickListener(v -> audioHelper.playTone(1000, 0));
        binding.btnToneLeft.setOnClickListener(v -> audioHelper.playTone(1000, 1));
        binding.btnToneRight.setOnClickListener(v -> audioHelper.playTone(1000, 2));
        binding.btnToneStop.setOnClickListener(v -> audioHelper.stopTone());

        binding.btnMicCheck.setOnClickListener(v -> {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED) {
                runMicSample();
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
            }
        });

        binding.btnVibrate.setOnClickListener(v -> triggerVibration());
        binding.btnOpenCamera.setOnClickListener(v -> {
            try {
                startActivity(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA));
            } catch (RuntimeException ex) {
                Snackbar.make(v, "Could not launch Camera app.", Snackbar.LENGTH_SHORT).show();
            }
        });

        binding.btnStressTest.setOnClickListener(v -> toggleStressTest());

        binding.btnSendLocal.setOnClickListener(v -> sendToController());
        binding.btnCopyJson.setOnClickListener(v -> copyJson(v));
        binding.btnShareJson.setOnClickListener(v -> shareJson());
        binding.btnUninstallAgent.setOnClickListener(v -> {
            Intent del = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + getPackageName()));
            startActivity(del);
        });
    }

    private void toggleStressTest() {
        if (stressHelper.isRunning()) {
            stressHelper.stop();
            return;
        }
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        binding.btnStressTest.setText("Stop Stress Test Early");
        stressHelper.start(new AgentBatteryStressHelper.Listener() {
            @Override
            public void onProgress(String statusText) {
                if (binding != null) {
                    binding.tvStressResult.setText(statusText);
                }
            }

            @Override
            public void onFinished(com.phoneproof.core.model.BatteryStressAnalyzer.StressResult result) {
                if (isDestroyed() || isFinishing()) {
                    return;
                }
                getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                stressSummary = result.getSummary();
                stressTestStatus = result.getTestStatus().name();
                if (latestSnapshot != null) {
                    latestSnapshot.actualValues.put("bat_charging_obs", stressSummary);
                    latestSnapshot.autoStatuses.put("bat_charging_obs", stressTestStatus);
                }
                if (binding != null) {
                    binding.tvStressResult.setText(result.getRiskLevel().getLabel() + ": " + stressSummary);
                    binding.btnStressTest.setText("Re-run 3-Min Battery Stress Test");
                }
            }
        });
    }

    private void refreshHardware() {
        latestSnapshot = AgentSnapshotCollector.collect(this);
        if (!stressSummary.isEmpty() && !stressTestStatus.isEmpty()) {
            latestSnapshot.actualValues.put("bat_charging_obs", stressSummary);
            latestSnapshot.autoStatuses.put("bat_charging_obs", stressTestStatus);
        }
        binding.tvSummary.setText(latestSnapshot.readableSummary);
    }

    private void buildConfirmationRows() {
        LinearLayout container = binding.containerConfirmations;
        container.removeAllViews();
        for (String[] item : CONFIRM_ITEMS) {
            String testId = item[0];
            String label = item[1];
            manualStatuses.put(testId, "NOT_TESTED");

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, 6, 0, 6);

            TextView tv = new TextView(this);
            tv.setText(label);
            tv.setTextColor(Color.parseColor("#E2E8F0"));
            tv.setTextSize(12f);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            row.addView(tv, tlp);

            MaterialButton btn = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btn.setText("NOT TESTED");
            btn.setTextSize(10f);
            btn.setAllCaps(true);
            btn.setOnClickListener(v -> {
                String cur = manualStatuses.get(testId);
                int idx = 0;
                for (int i = 0; i < STATUS_CYCLE.length; i++) {
                    if (STATUS_CYCLE[i].equals(cur)) {
                        idx = (i + 1) % STATUS_CYCLE.length;
                        break;
                    }
                }
                setConfirmStatus(testId, STATUS_CYCLE[idx]);
            });
            confirmButtons.put(testId, btn);
            row.addView(btn);
            container.addView(row);
        }
    }

    private void setConfirmStatus(String testId, String status) {
        manualStatuses.put(testId, status);
        MaterialButton btn = confirmButtons.get(testId);
        if (btn == null) {
            return;
        }
        btn.setText(status.replace('_', ' '));
        switch (status) {
            case "PASS":
                btn.setTextColor(Color.parseColor("#22C55E"));
                break;
            case "WARNING":
                btn.setTextColor(Color.parseColor("#F59E0B"));
                break;
            case "FAIL":
                btn.setTextColor(Color.parseColor("#EF4444"));
                break;
            default:
                btn.setTextColor(Color.parseColor("#94A3B8"));
                break;
        }
    }

    private void runMicSample() {
        binding.tvMicResult.setText("Listening for 2.5s — speak or tap near mic...");
        binding.btnMicCheck.setEnabled(false);
        audioHelper.sampleMicrophone((summary, ok) -> runOnUiThread(() -> {
            micSummary = summary;
            binding.tvMicResult.setText(summary);
            binding.btnMicCheck.setEnabled(true);
            if (ok) {
                setConfirmStatus("aud_microphone", "PASS");
            }
        }));
    }

    private void triggerVibration() {
        try {
            Vibrator vib = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (vib == null || !vib.hasVibrator()) {
                Snackbar.make(binding.getRoot(), "No vibrator hardware reported.", Snackbar.LENGTH_SHORT).show();
                setConfirmStatus("fnc_buttons_vibe", "UNAVAILABLE");
                return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(250, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vib.vibrate(250);
            }
            Snackbar.make(binding.getRoot(), "Vibration triggered — tap Buttons & Vibration to confirm.", Snackbar.LENGTH_SHORT).show();
        } catch (RuntimeException ex) {
            Snackbar.make(binding.getRoot(), "Vibration error: " + ex.getMessage(), Snackbar.LENGTH_SHORT).show();
        }
    }

    private String buildPayloadJson() throws JSONException {
        if (latestSnapshot == null) {
            latestSnapshot = AgentSnapshotCollector.collect(this);
        }
        String notes = binding.etNotes.getText() == null ? "" : binding.etNotes.getText().toString();
        return AgentPayloadBuilder.buildJson(
                latestSnapshot, manualStatuses, touchCoveragePct, maxTouchPointsSeen, micSummary, notes);
    }

    private void sendToController() {
        String raw = binding.etControllerUrl.getText() == null ? "" : binding.etControllerUrl.getText().toString();
        String targetUrl = AgentPayloadBuilder.normalizeSubmitUrl(raw);
        if (!AgentPayloadBuilder.isAllowedLocalHost(targetUrl)) {
            binding.tvSendStatus.setText(
                    "Blocked: URL must be a private local Wi-Fi/Hotspot IP (192.168.x.x, 10.x.x.x, 172.16-31.x.x, or localhost).");
            return;
        }
        String payload;
        try {
            payload = buildPayloadJson();
        } catch (JSONException ex) {
            binding.tvSendStatus.setText("JSON error: " + ex.getMessage());
            return;
        }
        binding.btnSendLocal.setEnabled(false);
        binding.tvSendStatus.setText("Sending to " + targetUrl + "...");
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(targetUrl).openConnection();
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(8000);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
                conn.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(bytes);
                }
                int code = conn.getResponseCode();
                runOnUiThread(() -> {
                    binding.btnSendLocal.setEnabled(true);
                    if (code >= 200 && code < 300) {
                        binding.tvSendStatus.setText("Sent cleanly to PhoneProof controller (HTTP " + code + ")!");
                    } else {
                        binding.tvSendStatus.setText("Controller rejected upload (HTTP " + code + "). Check URL & token.");
                    }
                });
            } catch (Exception ex) {
                runOnUiThread(() -> {
                    binding.btnSendLocal.setEnabled(true);
                    binding.tvSendStatus.setText("Send failed: " + ex.getMessage());
                });
            } finally {
                if (conn != null) conn.disconnect();
            }
        }, "agent-http-send").start();
    }

    private void copyJson(android.view.View anchor) {
        try {
            String json = buildPayloadJson();
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("PhoneProof Agent Report", json));
                Snackbar.make(anchor, "Full JSON report copied to clipboard.", Snackbar.LENGTH_SHORT).show();
            }
        } catch (JSONException ex) {
            Snackbar.make(anchor, "Copy failed: " + ex.getMessage(), Snackbar.LENGTH_SHORT).show();
        }
    }

    private void shareJson() {
        try {
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/plain");
            share.putExtra(Intent.EXTRA_SUBJECT, "PhoneProof Agent Report");
            share.putExtra(Intent.EXTRA_TEXT, buildPayloadJson());
            startActivity(Intent.createChooser(share, "Share PhoneProof Agent JSON"));
        } catch (JSONException ex) {
            Snackbar.make(binding.getRoot(), "Share failed: " + ex.getMessage(), Snackbar.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onPause() {
        audioHelper.stopTone();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        audioHelper.stopTone();
        if (stressHelper != null) {
            stressHelper.stopSilently();
        }
        super.onDestroy();
    }
}
