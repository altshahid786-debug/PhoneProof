package com.phoneproof.agent;

import android.app.ActivityManager;
import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.hardware.biometrics.BiometricManager;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.net.wifi.WifiManager;
import android.nfc.NfcAdapter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.telephony.TelephonyManager;
import android.util.DisplayMetrics;
import android.util.Size;
import android.view.Display;
import android.view.WindowManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Collects native Android hardware, battery, storage, RAM, camera metadata, sensor inventory,
 * and radio readiness using standard SDK APIs — ZERO Developer Options, ZERO USB Debugging,
 * ZERO root, and ZERO PII (never reads IMEI, serial, SSID/BSSID/MAC, phone number, or files).
 */
public final class AgentSnapshotCollector {

    public static final class AgentSnapshot {
        public final String deviceLabel;
        public final Map<String, String> actualValues = new LinkedHashMap<>();
        public final Map<String, String> autoStatuses = new LinkedHashMap<>();
        public final String readableSummary;
        public final long collectedAtMs;

        AgentSnapshot(String deviceLabel, String readableSummary, long collectedAtMs) {
            this.deviceLabel = deviceLabel;
            this.readableSummary = readableSummary;
            this.collectedAtMs = collectedAtMs;
        }
    }

    private AgentSnapshotCollector() {
    }

    public static AgentSnapshot collect(Context context) {
        Context app = context.getApplicationContext();
        long now = System.currentTimeMillis();
        StringBuilder sb = new StringBuilder();

        // 1. Device Identity & OS
        String deviceLabel = (Build.MANUFACTURER + " " + Build.MODEL).trim();
        String idText = deviceLabel + " (" + Build.DEVICE + ")";
        String osText = "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")";
        if (Build.VERSION.SECURITY_PATCH != null && !Build.VERSION.SECURITY_PATCH.isEmpty()) {
            osText += " • Patch " + Build.VERSION.SECURITY_PATCH;
        }
        osText += " • " + Build.DISPLAY;
        String cpuText = Arrays.toString(Build.SUPPORTED_ABIS)
                + " • " + Runtime.getRuntime().availableProcessors() + " cores";

        AgentSnapshot snap = new AgentSnapshot(deviceLabel, "", now);
        snap.actualValues.put("dev_identification", idText);
        snap.autoStatuses.put("dev_identification", "PASS");
        snap.actualValues.put("dev_android_build", osText);
        snap.autoStatuses.put("dev_android_build", "PASS");
        snap.actualValues.put("dev_cpu_info", cpuText);
        snap.autoStatuses.put("dev_cpu_info", "PASS");

        sb.append("Device: ").append(idText).append('\n');
        sb.append("OS: ").append(osText).append('\n');
        sb.append("CPU: ").append(cpuText).append('\n');

        // 2. Exact RAM
        try {
            ActivityManager am = (ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                String ram = formatGiB(mi.totalMem) + " total / " + formatGiB(mi.availMem) + " available";
                snap.actualValues.put("dev_ram_info", ram);
                snap.autoStatuses.put("dev_ram_info", "PASS");
                sb.append("RAM: ").append(ram).append('\n');
            }
        } catch (RuntimeException ex) {
            snap.actualValues.put("dev_ram_info", "Unavailable: " + ex.getMessage());
            snap.autoStatuses.put("dev_ram_info", "UNAVAILABLE");
        }

        // 3. Exact Storage
        try {
            StatFs stat = new StatFs(Environment.getDataDirectory().getPath());
            long total = stat.getTotalBytes();
            long avail = stat.getAvailableBytes();
            String storage = formatGiB(total) + " total / " + formatGiB(avail) + " free";
            snap.actualValues.put("dev_storage_info", storage);
            snap.autoStatuses.put("dev_storage_info", "PASS");
            sb.append("Storage: ").append(storage).append('\n');
        } catch (RuntimeException ex) {
            snap.actualValues.put("dev_storage_info", "Unavailable: " + ex.getMessage());
            snap.autoStatuses.put("dev_storage_info", "UNAVAILABLE");
        }

        // 4. Display Metrics
        try {
            WindowManager wm = (WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
            if (wm != null) {
                DisplayMetrics dm = new DisplayMetrics();
                Display display = wm.getDefaultDisplay();
                if (display != null) {
                    display.getRealMetrics(dm);
                    float hz = display.getRefreshRate();
                    String dsp = dm.widthPixels + "×" + dm.heightPixels + " px • "
                            + dm.densityDpi + " dpi • " + String.format(Locale.US, "%.0f Hz", hz);
                    sb.append("Display: ").append(dsp).append('\n');
                }
            }
        } catch (RuntimeException ignored) {
            // Non-critical
        }

        // 5. Battery Telemetry & Health (native ACTION_BATTERY_CHANGED — no Developer Mode!)
        collectBattery(app, snap, sb);

        // 6. Hardware Sensor Inventory
        try {
            SensorManager sm = (SensorManager) app.getSystemService(Context.SENSOR_SERVICE);
            if (sm != null) {
                List<Sensor> all = sm.getSensorList(Sensor.TYPE_ALL);
                List<String> core = new ArrayList<>();
                if (sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null) core.add("Accel");
                if (sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null) core.add("Gyro");
                if (sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null) core.add("Mag");
                if (sm.getDefaultSensor(Sensor.TYPE_PROXIMITY) != null) core.add("Prox");
                if (sm.getDefaultSensor(Sensor.TYPE_LIGHT) != null) core.add("Light");
                if (sm.getDefaultSensor(Sensor.TYPE_PRESSURE) != null) core.add("Baro");
                if (sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null) core.add("RotVec");
                String txt = all.size() + " sensors (" + join(core) + ")";
                snap.actualValues.put("sns_adb_inventory", txt);
                snap.autoStatuses.put("sns_adb_inventory", all.isEmpty() ? "UNAVAILABLE" : "PASS");
                sb.append("Sensors: ").append(txt).append('\n');
            }
        } catch (RuntimeException ex) {
            snap.actualValues.put("sns_adb_inventory", "Unavailable");
            snap.autoStatuses.put("sns_adb_inventory", "UNAVAILABLE");
        }

        // 7. Camera Hardware Metadata (no CAMERA permission required!)
        collectCameraInfo(app, snap, sb);

        // 8. Radios, NFC, Biometrics, SIM-ready (privacy-safe, zero SSID/IMEI/MAC)
        collectConnectivityAndHardware(app, snap, sb);

        return new AgentSnapshot(deviceLabel, sb.toString().trim(), now);
    }

    private static void collectBattery(Context app, AgentSnapshot snap, StringBuilder sb) {
        Intent bat = null;
        try {
            bat = app.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        } catch (RuntimeException ignored) {
            bat = null;
        }
        if (bat == null) {
            snap.actualValues.put("bat_telemetry", "ACTION_BATTERY_CHANGED unavailable");
            snap.autoStatuses.put("bat_telemetry", "UNAVAILABLE");
            snap.actualValues.put("bat_health_state", "Unavailable");
            snap.autoStatuses.put("bat_health_state", "UNAVAILABLE");
            sb.append("Battery: Unavailable\n");
            return;
        }

        int level = bat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = bat.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int pct = (level >= 0 && scale > 0) ? (int) Math.round((level * 100.0) / scale) : -1;
        int voltageMv = bat.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
        int tempDeciC = bat.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
        String tech = bat.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY);
        int status = bat.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN);
        int plugged = bat.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        int health = bat.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN);

        String healthLabel = mapHealth(health);
        String statusLabel = mapChargeStatus(status, plugged);
        String tempText = tempDeciC != Integer.MIN_VALUE
                ? String.format(Locale.US, "%.1f°C", tempDeciC / 10.0)
                : "Unavailable";

        StringBuilder tel = new StringBuilder();
        tel.append(pct >= 0 ? pct + "%" : "—")
                .append(" • ").append(statusLabel)
                .append(" • ").append(voltageMv > 0 ? voltageMv + " mV" : "— mV")
                .append(" • ").append(tempText);
        if (tech != null && !tech.isEmpty()) {
            tel.append(" • ").append(tech);
        }

        // Android 14+ (API 34) cycle count when exposed by OS
        int cycleCount = -1;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            cycleCount = bat.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1);
        }
        long chargeCounterUah = -1L;
        try {
            BatteryManager bm = (BatteryManager) app.getSystemService(Context.BATTERY_SERVICE);
            if (bm != null) {
                chargeCounterUah = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
            }
        } catch (RuntimeException ignored) {
            chargeCounterUah = -1L;
        }

        StringBuilder healthText = new StringBuilder("OS Health: ").append(healthLabel);
        if (cycleCount >= 0) {
            healthText.append(" • Cycles: ").append(cycleCount);
        } else {
            healthText.append(" • Cycles: N/A");
        }
        if (chargeCounterUah > 0) {
            healthText.append(String.format(Locale.US, " • Charge counter: %.0f mAh", chargeCounterUah / 1000.0));
        }
        healthText.append(" (Exact chemical wear % not exposed by stock Android SDK)");

        String evalStatus;
        if (health == BatteryManager.BATTERY_HEALTH_GOOD) {
            evalStatus = (tempDeciC != Integer.MIN_VALUE && tempDeciC >= 430) ? "WARNING" : "PASS";
        } else if (health == BatteryManager.BATTERY_HEALTH_OVERHEAT
                || health == BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE
                || health == BatteryManager.BATTERY_HEALTH_COLD) {
            evalStatus = "WARNING";
        } else if (health == BatteryManager.BATTERY_HEALTH_DEAD
                || health == BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE) {
            evalStatus = "FAIL";
        } else {
            evalStatus = "UNAVAILABLE";
        }

        snap.actualValues.put("bat_telemetry", tel.toString());
        snap.autoStatuses.put("bat_telemetry", pct >= 0 ? "PASS" : "UNAVAILABLE");
        snap.actualValues.put("bat_health_state", healthText.toString());
        snap.autoStatuses.put("bat_health_state", evalStatus);

        sb.append("Battery: ").append(tel).append('\n');
        sb.append("Battery Health: ").append(healthText).append('\n');
    }

    private static void collectCameraInfo(Context app, AgentSnapshot snap, StringBuilder sb) {
        try {
            CameraManager cm = (CameraManager) app.getSystemService(Context.CAMERA_SERVICE);
            if (cm == null) {
                return;
            }
            int back = 0, front = 0;
            boolean rearFlash = false;
            float maxBackMp = 0f, maxFrontMp = 0f;
            for (String id : cm.getCameraIdList()) {
                CameraCharacteristics cc = cm.getCameraCharacteristics(id);
                Integer facing = cc.get(CameraCharacteristics.LENS_FACING);
                Boolean flash = cc.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                Size pixelArray = cc.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE);
                float mp = pixelArray != null
                        ? (pixelArray.getWidth() * (float) pixelArray.getHeight()) / 1_000_000f
                        : 0f;
                if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
                    back++;
                    if (Boolean.TRUE.equals(flash)) rearFlash = true;
                    if (mp > maxBackMp) maxBackMp = mp;
                } else if (facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT) {
                    front++;
                    if (mp > maxFrontMp) maxFrontMp = mp;
                }
            }
            String camText = String.format(Locale.US,
                    "Rear: %d (max %.1f MP, flash=%s) • Front: %d (max %.1f MP)",
                    back, maxBackMp, rearFlash ? "Yes" : "No", front, maxFrontMp);
            sb.append("Cameras: ").append(camText).append('\n');
            snap.actualValues.put("cam_rear", "Rear sensors=" + back + " (max " + String.format(Locale.US, "%.1f", maxBackMp) + " MP, flash=" + (rearFlash ? "Yes" : "No") + ")");
            snap.actualValues.put("cam_front_video", "Front sensors=" + front + " (max " + String.format(Locale.US, "%.1f", maxFrontMp) + " MP)");
        } catch (CameraAccessException | RuntimeException ex) {
            sb.append("Cameras: Metadata unavailable\n");
        }
    }

    private static void collectConnectivityAndHardware(Context app, AgentSnapshot snap, StringBuilder sb) {
        String wifiState = "Unknown";
        try {
            WifiManager wm = (WifiManager) app.getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                wifiState = wm.isWifiEnabled() ? "ON" : "OFF";
            }
        } catch (RuntimeException ignored) {
            wifiState = "Restricted";
        }

        String btState = "Unknown";
        try {
            BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
            if (bt == null) {
                btState = "None";
            } else {
                btState = bt.isEnabled() ? "ON" : "OFF";
            }
        } catch (SecurityException ex) {
            btState = "Permission restricted (API 31+)";
        } catch (RuntimeException ex) {
            btState = "Restricted";
        }

        String radioText = "Wi-Fi: " + wifiState + " • Bluetooth: " + btState;
        snap.actualValues.put("con_wifi_bt", radioText);
        snap.autoStatuses.put("con_wifi_bt", "PASS");
        sb.append("Radios: ").append(radioText).append('\n');

        // SIM ready state only (no IMEI / phone number / operator PII)
        String simText = "Unknown";
        try {
            TelephonyManager tm = (TelephonyManager) app.getSystemService(Context.TELEPHONY_SERVICE);
            if (tm != null) {
                int st = tm.getSimState();
                simText = st == TelephonyManager.SIM_STATE_READY ? "SIM Ready"
                        : (st == TelephonyManager.SIM_STATE_ABSENT ? "No SIM" : "State " + st);
            }
        } catch (RuntimeException ignored) {
            simText = "Restricted";
        }
        sb.append("SIM: ").append(simText).append('\n');

        // NFC
        String nfcText;
        try {
            NfcAdapter nfc = NfcAdapter.getDefaultAdapter(app);
            if (nfc == null) {
                nfcText = "No NFC hardware";
                snap.autoStatuses.put("fnc_nfc_wireless", "UNAVAILABLE");
            } else {
                nfcText = nfc.isEnabled() ? "NFC ON" : "NFC present (OFF)";
            }
            snap.actualValues.put("fnc_nfc_wireless", nfcText);
        } catch (RuntimeException ex) {
            nfcText = "Restricted";
        }
        sb.append("NFC: ").append(nfcText).append('\n');

        // Biometrics hardware capability (never reads biometric data)
        String bioText;
        try {
            PackageManager pm = app.getPackageManager();
            boolean hasFp = pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT);
            boolean hasFace = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                    && pm.hasSystemFeature(PackageManager.FEATURE_FACE);
            String hw = "FP=" + (hasFp ? "Yes" : "No") + ", Face=" + (hasFace ? "Yes" : "No");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                BiometricManager bm = app.getSystemService(BiometricManager.class);
                if (bm != null) {
                    int can = bm.canAuthenticate();
                    hw += " (" + (can == BiometricManager.BIOMETRIC_SUCCESS ? "Ready/Enrolled"
                            : can == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ? "HW OK, none enrolled"
                            : can == BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE ? "No HW"
                            : "Code " + can) + ")";
                }
            }
            bioText = hw;
            snap.actualValues.put("fnc_biometrics", bioText);
        } catch (RuntimeException ex) {
            bioText = "Unavailable";
        }
        sb.append("Biometrics: ").append(bioText);
    }

    private static String mapHealth(int h) {
        switch (h) {
            case BatteryManager.BATTERY_HEALTH_GOOD: return "GOOD";
            case BatteryManager.BATTERY_HEALTH_OVERHEAT: return "OVERHEAT";
            case BatteryManager.BATTERY_HEALTH_DEAD: return "DEAD";
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE: return "OVER_VOLTAGE";
            case BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE: return "FAILURE";
            case BatteryManager.BATTERY_HEALTH_COLD: return "COLD";
            default: return "UNKNOWN";
        }
    }

    private static String mapChargeStatus(int status, int plugged) {
        String plug = "";
        if (plugged == BatteryManager.BATTERY_PLUGGED_AC) plug = "AC";
        else if (plugged == BatteryManager.BATTERY_PLUGGED_USB) plug = "USB";
        else if (plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS) plug = "Wireless";
        switch (status) {
            case BatteryManager.BATTERY_STATUS_CHARGING:
                return plug.isEmpty() ? "Charging" : "Charging (" + plug + ")";
            case BatteryManager.BATTERY_STATUS_FULL:
                return "Full";
            case BatteryManager.BATTERY_STATUS_DISCHARGING:
                return "Discharging";
            case BatteryManager.BATTERY_STATUS_NOT_CHARGING:
                return "Not Charging";
            default:
                return "Unknown";
        }
    }

    private static String formatGiB(long bytes) {
        return String.format(Locale.US, "%.1f GiB", bytes / 1073741824.0);
    }

    private static String join(List<String> items) {
        if (items.isEmpty()) return "none";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(items.get(i));
        }
        return sb.toString();
    }
}
