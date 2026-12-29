package com.phoneproof.app;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Local offline preferences for onboarding state and active inspection session ID.
 */
public final class AppPreferences {
    private static final String PREF_NAME = "phoneproof_prefs";
    private static final String KEY_ONBOARDING_DONE = "onboarding_done";
    private static final String KEY_ACTIVE_INSPECTION_ID = "active_inspection_id";

    private final SharedPreferences prefs;

    public AppPreferences(@NonNull Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public boolean isOnboardingCompleted() {
        return prefs.getBoolean(KEY_ONBOARDING_DONE, false);
    }

    public void setOnboardingCompleted(boolean completed) {
        prefs.edit().putBoolean(KEY_ONBOARDING_DONE, completed).apply();
    }

    @Nullable
    public String getActiveInspectionId() {
        return prefs.getString(KEY_ACTIVE_INSPECTION_ID, null);
    }

    public void setActiveInspectionId(@Nullable String inspectionId) {
        prefs.edit().putString(KEY_ACTIVE_INSPECTION_ID, inspectionId).apply();
    }
}
