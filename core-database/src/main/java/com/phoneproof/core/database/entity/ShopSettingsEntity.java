package com.phoneproof.core.database.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Single-row local shop branding and preferences table.
 */
@Entity(tableName = "shop_settings")
public class ShopSettingsEntity {
    public static final String DEFAULT_ID = "default_shop";

    @PrimaryKey
    @NonNull
    public String id;

    @NonNull
    @ColumnInfo(name = "shop_name")
    public String shopName;

    @NonNull
    @ColumnInfo(name = "shop_address")
    public String shopAddress;

    @NonNull
    @ColumnInfo(name = "shop_phone")
    public String shopPhone;

    @NonNull
    @ColumnInfo(name = "default_technician_name")
    public String defaultTechnicianName;

    @NonNull
    @ColumnInfo(name = "report_disclaimer")
    public String reportDisclaimer;

    @ColumnInfo(name = "require_consent_before_session")
    public boolean requireConsentBeforeSession;

    @ColumnInfo(name = "updated_at_ms")
    public long updatedAtMs;

    public ShopSettingsEntity(
            @NonNull String id,
            @NonNull String shopName,
            @NonNull String shopAddress,
            @NonNull String shopPhone,
            @NonNull String defaultTechnicianName,
            @NonNull String reportDisclaimer,
            boolean requireConsentBeforeSession,
            long updatedAtMs
    ) {
        this.id = id;
        this.shopName = shopName;
        this.shopAddress = shopAddress;
        this.shopPhone = shopPhone;
        this.defaultTechnicianName = defaultTechnicianName;
        this.reportDisclaimer = reportDisclaimer;
        this.requireConsentBeforeSession = requireConsentBeforeSession;
        this.updatedAtMs = updatedAtMs;
    }
}
