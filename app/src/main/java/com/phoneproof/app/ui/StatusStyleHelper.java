package com.phoneproof.app.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.core.content.ContextCompat;

import com.phoneproof.app.R;
import com.phoneproof.core.adb.model.AdbSessionState;
import com.phoneproof.core.model.InspectionStatus;
import com.phoneproof.core.model.TestStatus;
import com.phoneproof.core.model.UsbConnectionState;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Shared formatting and semantic color mapping for diagnostic statuses and timestamps.
 */
public final class StatusStyleHelper {
    private static final SimpleDateFormat DATE_FORMAT =
            new SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault());

    private StatusStyleHelper() {
    }

    public static String formatTimestamp(long epochMs) {
        if (epochMs <= 0) {
            return "—";
        }
        synchronized (DATE_FORMAT) {
            return DATE_FORMAT.format(new Date(epochMs));
        }
    }

    public static void applyTestStatus(TextView view, TestStatus status) {
        Context ctx = view.getContext();
        view.setText(status.getDisplayLabel().toUpperCase(Locale.ROOT));
        switch (status) {
            case PASS:
                setPill(view, ctx, R.color.pp_status_pass, R.color.pp_status_pass_bg);
                break;
            case FAIL:
                setPill(view, ctx, R.color.pp_status_fail, R.color.pp_status_fail_bg);
                break;
            case WARNING:
                setPill(view, ctx, R.color.pp_status_warning, R.color.pp_status_warning_bg);
                break;
            case UNAVAILABLE:
            case NOT_TESTED:
            default:
                setPill(view, ctx, R.color.pp_status_muted, R.color.pp_status_muted_bg);
                break;
        }
    }

    public static void applyInspectionStatus(TextView view, InspectionStatus status) {
        Context ctx = view.getContext();
        view.setText(status.getDisplayLabel());
        switch (status) {
            case COMPLETED:
                setPill(view, ctx, R.color.pp_status_pass, R.color.pp_status_pass_bg);
                break;
            case PAUSED_DISCONNECTED:
            case AWAITING_AUTHORIZATION:
                setPill(view, ctx, R.color.pp_status_warning, R.color.pp_status_warning_bg);
                break;
            case CANCELLED:
                setPill(view, ctx, R.color.pp_status_fail, R.color.pp_status_fail_bg);
                break;
            case IN_PROGRESS:
            case CONNECTING:
                setPill(view, ctx, R.color.pp_status_info, R.color.pp_status_info_bg);
                break;
            default:
                setPill(view, ctx, R.color.pp_status_muted, R.color.pp_status_muted_bg);
                break;
        }
    }

    public static void applyUsbState(TextView view, UsbConnectionState state) {
        Context ctx = view.getContext();
        view.setText(state.getDisplayLabel());
        switch (state) {
            case INTERFACE_CLAIMED:
            case CONNECTED_ADB_INTERFACE_READY:
                setPill(view, ctx, R.color.pp_status_pass, R.color.pp_status_pass_bg);
                break;
            case DEVICE_DETECTED_NEEDS_PERMISSION:
            case PERMISSION_REQUESTED:
            case CONNECTED_NO_ADB_INTERFACE:
            case RECONNECTING:
                setPill(view, ctx, R.color.pp_status_warning, R.color.pp_status_warning_bg);
                break;
            case ERROR:
            case PERMISSION_DENIED:
            case USB_HOST_UNSUPPORTED:
                setPill(view, ctx, R.color.pp_status_fail, R.color.pp_status_fail_bg);
                break;
            case OPENING:
                setPill(view, ctx, R.color.pp_status_info, R.color.pp_status_info_bg);
                break;
            default:
                setPill(view, ctx, R.color.pp_status_muted, R.color.pp_status_muted_bg);
                break;
        }
    }

    public static void applyAdbState(TextView view, AdbSessionState state) {
        Context ctx = view.getContext();
        view.setText(state.getDisplayLabel());
        switch (state) {
            case AUTHORIZED:
                setPill(view, ctx, R.color.pp_status_pass, R.color.pp_status_pass_bg);
                break;
            case CONNECTING:
            case AUTH_SIGNING:
            case READING_TELEMETRY:
                setPill(view, ctx, R.color.pp_status_info, R.color.pp_status_info_bg);
                break;
            case AWAITING_OWNER_APPROVAL:
                setPill(view, ctx, R.color.pp_status_warning, R.color.pp_status_warning_bg);
                break;
            case AUTH_REJECTED:
            case TIMEOUT:
            case ERROR:
                setPill(view, ctx, R.color.pp_status_fail, R.color.pp_status_fail_bg);
                break;
            default:
                setPill(view, ctx, R.color.pp_status_muted, R.color.pp_status_muted_bg);
                break;
        }
    }

    private static void setPill(TextView view, Context ctx, @ColorRes int fgRes, @ColorRes int bgRes) {
        view.setTextColor(ContextCompat.getColor(ctx, fgRes));
        view.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, bgRes)));
    }
}
