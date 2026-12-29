package com.phoneproof.core.database.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

import com.phoneproof.core.model.AvailabilityStatus;

/**
 * Inspected device record keyed by UUID. Restricted identifiers are optional and never primary keys.
 */
@Entity(tableName = "devices")
public class DeviceEntity {
    @PrimaryKey
    @NonNull
    public String id;

    @ColumnInfo(name = "usb_vendor_id")
    public Integer usbVendorId;

    @ColumnInfo(name = "usb_product_id")
    public Integer usbProductId;

    @ColumnInfo(name = "usb_manufacturer_hint")
    public String usbManufacturerHint;

    @ColumnInfo(name = "usb_product_name")
    public String usbProductName;

    @ColumnInfo(name = "adb_interface_detected")
    public boolean adbInterfaceDetected;

    public String manufacturer;
    public String model;
    public String codename;

    @ColumnInfo(name = "android_version")
    public String androidVersion;

    @ColumnInfo(name = "sdk_level")
    public Integer sdkLevel;

    @ColumnInfo(name = "build_number")
    public String buildNumber;

    @ColumnInfo(name = "security_patch")
    public String securityPatch;

    @ColumnInfo(name = "cpu_abi")
    public String cpuAbi;

    @ColumnInfo(name = "ram_summary")
    public String ramSummary;

    @ColumnInfo(name = "storage_summary")
    public String storageSummary;

    @ColumnInfo(name = "display_summary")
    public String displaySummary;

    @NonNull
    @ColumnInfo(name = "os_info_status")
    public AvailabilityStatus osInfoStatus;

    @ColumnInfo(name = "optional_serial_masked")
    public String optionalSerialMasked;

    @ColumnInfo(name = "captured_at_ms")
    public long capturedAtMs;

    public DeviceEntity(
            @NonNull String id,
            Integer usbVendorId,
            Integer usbProductId,
            String usbManufacturerHint,
            String usbProductName,
            boolean adbInterfaceDetected,
            String manufacturer,
            String model,
            String codename,
            String androidVersion,
            Integer sdkLevel,
            String buildNumber,
            String securityPatch,
            String cpuAbi,
            String ramSummary,
            String storageSummary,
            String displaySummary,
            @NonNull AvailabilityStatus osInfoStatus,
            String optionalSerialMasked,
            long capturedAtMs
    ) {
        this.id = id;
        this.usbVendorId = usbVendorId;
        this.usbProductId = usbProductId;
        this.usbManufacturerHint = usbManufacturerHint;
        this.usbProductName = usbProductName;
        this.adbInterfaceDetected = adbInterfaceDetected;
        this.manufacturer = manufacturer;
        this.model = model;
        this.codename = codename;
        this.androidVersion = androidVersion;
        this.sdkLevel = sdkLevel;
        this.buildNumber = buildNumber;
        this.securityPatch = securityPatch;
        this.cpuAbi = cpuAbi;
        this.ramSummary = ramSummary;
        this.storageSummary = storageSummary;
        this.displaySummary = displaySummary;
        this.osInfoStatus = osInfoStatus;
        this.optionalSerialMasked = optionalSerialMasked;
        this.capturedAtMs = capturedAtMs;
    }
}
