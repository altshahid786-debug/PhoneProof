package com.phoneproof.core.database.repository;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;

import com.phoneproof.core.database.PhoneProofDatabase;
import com.phoneproof.core.database.entity.AuditEventEntity;
import com.phoneproof.core.database.entity.ShopSettingsEntity;
import com.phoneproof.core.model.UuidGenerator;

import java.util.concurrent.ExecutorService;

/**
 * Manages offline shop settings persistence.
 */
public final class SettingsRepository {
    private final PhoneProofDatabase db;
    private final ExecutorService executor;

    public SettingsRepository(@NonNull PhoneProofDatabase db) {
        this.db = db;
        this.executor = PhoneProofDatabase.getIoExecutor();
    }

    public LiveData<ShopSettingsEntity> observeShopSettings() {
        return db.shopSettingsDao().observeById(ShopSettingsEntity.DEFAULT_ID);
    }

    public void saveShopSettings(
            @NonNull String shopName,
            @NonNull String shopAddress,
            @NonNull String shopPhone,
            @NonNull String defaultTechnicianName,
            @NonNull String reportDisclaimer,
            boolean requireConsentBeforeSession
    ) {
        executor.execute(() -> {
            long now = System.currentTimeMillis();
            ShopSettingsEntity updated = new ShopSettingsEntity(
                    ShopSettingsEntity.DEFAULT_ID,
                    shopName.trim(),
                    shopAddress.trim(),
                    shopPhone.trim(),
                    defaultTechnicianName.trim(),
                    reportDisclaimer.trim(),
                    requireConsentBeforeSession,
                    now
            );
            db.shopSettingsDao().upsert(updated);
            db.auditEventDao().insert(new AuditEventEntity(
                    UuidGenerator.newId(),
                    null,
                    "SETTINGS_UPDATED",
                    "Local shop settings updated.",
                    now
            ));
        });
    }
}
