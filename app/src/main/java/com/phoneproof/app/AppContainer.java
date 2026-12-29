package com.phoneproof.app;

import android.content.Context;

import androidx.annotation.NonNull;

import com.phoneproof.core.adb.AdbHostController;
import com.phoneproof.core.database.PhoneProofDatabase;
import com.phoneproof.core.database.repository.InspectionRepository;
import com.phoneproof.core.database.repository.SettingsRepository;
import com.phoneproof.core.usb.UsbConnectionEngine;

/**
 * Explicit manual dependency-injection container shared across PhoneProof.
 * Avoids heavy DI annotation frameworks while maintaining clean separation of concerns.
 */
public final class AppContainer {
    private final PhoneProofDatabase database;
    private final InspectionRepository inspectionRepository;
    private final SettingsRepository settingsRepository;
    private final UsbConnectionEngine usbConnectionEngine;
    private final AdbHostController adbHostController;
    private final AppPreferences appPreferences;

    public AppContainer(@NonNull Context appContext) {
        this.appPreferences = new AppPreferences(appContext);
        this.database = PhoneProofDatabase.getInstance(appContext);
        this.database.ensureSeededAsync();
        this.inspectionRepository = new InspectionRepository(database);
        this.settingsRepository = new SettingsRepository(database);
        this.adbHostController = new AdbHostController(
                appContext,
                (eventType, summary) -> inspectionRepository.recordSystemAuditEvent(
                        appPreferences.getActiveInspectionId(),
                        eventType,
                        summary
                )
        );
        this.usbConnectionEngine = new UsbConnectionEngine(
                appContext,
                (eventType, summary) -> {
                    String activeId = appPreferences.getActiveInspectionId();
                    inspectionRepository.recordSystemAuditEvent(activeId, eventType, summary);
                    if ("USB_DETACHED".equals(eventType)) {
                        adbHostController.disconnect();
                        if (activeId != null && !activeId.isEmpty()) {
                            inspectionRepository.pauseSessionIfActiveOnDisconnect(activeId);
                        }
                    }
                }
        );
        this.usbConnectionEngine.start();
    }

    public PhoneProofDatabase getDatabase() {
        return database;
    }

    public InspectionRepository getInspectionRepository() {
        return inspectionRepository;
    }

    public SettingsRepository getSettingsRepository() {
        return settingsRepository;
    }

    public UsbConnectionEngine getUsbConnectionEngine() {
        return usbConnectionEngine;
    }

    public AdbHostController getAdbHostController() {
        return adbHostController;
    }

    public AppPreferences getAppPreferences() {
        return appPreferences;
    }
}
