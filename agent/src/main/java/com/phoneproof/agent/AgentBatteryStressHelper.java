package com.phoneproof.agent;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;

import com.phoneproof.core.model.BatteryStressAnalyzer;

import java.util.Locale;

/**
 * Runs a safe, bounded 3-minute unplugged battery load & voltage-sag test using 2 CPU worker
 * threads, sampling ACTION_BATTERY_CHANGED every second with an automatic 46°C thermal cutoff.
 */
final class AgentBatteryStressHelper {
    private static final int MAX_DURATION_SEC = 180;
    private static final double THERMAL_CUTOFF_C = 46.0;

    interface Listener {
        void onProgress(String statusText);

        void onFinished(BatteryStressAnalyzer.StressResult result);
    }

    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile boolean running = false;
    private int startPct = -1;
    private int startMv = -1;
    private double startTempC = 0;
    private int elapsedSec = 0;
    private boolean sawCharging = false;
    private Listener activeListener;

    AgentBatteryStressHelper(Context context) {
        this.appContext = context.getApplicationContext();
    }

    boolean isRunning() {
        return running;
    }

    void start(Listener listener) {
        if (running) {
            return;
        }
        Intent initial = readBatteryIntent();
        if (initial == null) {
            listener.onFinished(BatteryStressAnalyzer.evaluateStressTest(
                    -1, -1, -1, -1, 0, 0, 0, false));
            return;
        }
        int plugged = initial.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        if (plugged != 0) {
            listener.onFinished(BatteryStressAnalyzer.evaluateStressTest(
                    0, 0, 0, 0, 0, 0, 0, true));
            return;
        }

        startPct = computePct(initial);
        startMv = initial.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
        startTempC = computeTempC(initial);
        elapsedSec = 0;
        sawCharging = false;
        activeListener = listener;
        running = true;

        // 2 bounded background CPU worker threads to create gentle realistic discharge load
        for (int i = 0; i < 2; i++) {
            new Thread(() -> {
                double acc = 1.001;
                while (running) {
                    for (int k = 0; k < 40_000; k++) {
                        acc = Math.sqrt(acc * 1.0001 + Math.abs(Math.sin(acc)));
                        if (acc > 1e6) acc = 1.001;
                    }
                    Thread.yield();
                }
            }, "agent-stress-" + i).start();
        }

        listener.onProgress(String.format(Locale.US,
                "Running 0/%ds | Start: %d%%, %d mV, %.1f°C — keep unplugged!",
                MAX_DURATION_SEC, startPct, startMv, startTempC));
        mainHandler.postDelayed(tickRunnable, 1000L);
    }

    void stop() {
        if (!running) {
            return;
        }
        running = false;
        mainHandler.removeCallbacks(tickRunnable);
        Intent end = readBatteryIntent();
        int endPct = end != null ? computePct(end) : startPct;
        int endMv = end != null ? end.getIntExtra(BatteryManager.EXTRA_VOLTAGE, startMv) : startMv;
        double endTempC = end != null ? computeTempC(end) : startTempC;
        if (end != null && end.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0) {
            sawCharging = true;
        }
        BatteryStressAnalyzer.StressResult result = BatteryStressAnalyzer.evaluateStressTest(
                startPct, endPct, startMv, endMv, startTempC, endTempC, elapsedSec, sawCharging);
        Listener l = activeListener;
        activeListener = null;
        if (l != null) {
            l.onFinished(result);
        }
    }

    void stopSilently() {
        running = false;
        mainHandler.removeCallbacks(tickRunnable);
        activeListener = null;
    }

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            if (!running) {
                return;
            }
            elapsedSec++;
            Intent cur = readBatteryIntent();
            int pct = cur != null ? computePct(cur) : startPct;
            int mv = cur != null ? cur.getIntExtra(BatteryManager.EXTRA_VOLTAGE, startMv) : startMv;
            double tempC = cur != null ? computeTempC(cur) : startTempC;
            if (cur != null && cur.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0) {
                sawCharging = true;
                stop();
                return;
            }

            if (activeListener != null) {
                activeListener.onProgress(String.format(Locale.US,
                        "Running %d/%ds | Now: %d%% (%+d%%) | %d mV (sag %d mV) | %.1f°C",
                        elapsedSec, MAX_DURATION_SEC,
                        pct, pct - startPct,
                        mv, startMv - mv,
                        tempC));
            }

            if (tempC >= THERMAL_CUTOFF_C || elapsedSec >= MAX_DURATION_SEC) {
                stop();
            } else {
                mainHandler.postDelayed(this, 1000L);
            }
        }
    };

    private Intent readBatteryIntent() {
        try {
            return appContext.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static int computePct(Intent i) {
        int lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int sc = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        return (lvl >= 0 && sc > 0) ? (int) Math.round((lvl * 100.0) / sc) : -1;
    }

    private static double computeTempC(Intent i) {
        int deci = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
        return deci / 10.0;
    }
}
