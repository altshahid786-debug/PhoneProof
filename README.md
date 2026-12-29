# PhoneProof

**Offline-first Android USB Smartphone Diagnostic Controller**

PhoneProof uses one Android smartphone (the controller) to inspect another Android smartphone over a physical USB data connection — with **no companion app**, **no root**, **no bootloader unlock**, and **no internet permission required** for core inspections.

## Current Milestones: Phases 1–7 (Code Complete, Physical HW QA Pending)

- **Phase 1 — Project Foundation:** Native Java 17 multi-module Gradle project (`:app`, `:core-model`, `:core-database`, `:core-usb`, `:core-adb`, `:core-reporting`), Material Design 3 dark theme, Room `2.6.1` database (10 entities/DAOs, UUID PKs, WAL mode), manual DI (`AppContainer`), zero `INTERNET` permission.
- **Phase 2 — USB Host Connection Engine:** `UsbHostCapabilityChecker`, `UsbDeviceClassifier`, `UsbVendorRegistry`, `UsbDeviceMapper`, and `UsbConnectionEngine` (API 33+/34+ compliant `RECEIVER_NOT_EXPORTED` + explicit `FLAG_MUTABLE` `PendingIntent`, safe claim/release/disconnect).
- **Phase 3 — ADB Host Engine & Battery Health:** First-party `:core-adb` module over `UsbDeviceConnection.bulkTransfer()`, `AndroidKeyStore`-wrapped RSA-2048 key management (`AdbKeyManager`), strict `AdbCommandAllowlist` enforcement, `BatteryHealthParser`, and `DeviceInfoParser`.
- **Phase 4 — Sensors, Connectivity & Shared Contracts:** `ConnectivityAndSensorParser` (privacy-safe Wi-Fi/BT adapter state + sensor inventory), cross-platform `v1.0.0` JSON contract export (`InspectionBundleExporter` matching [`docs/contracts/v1.0.0/inspection-schema.json`](docs/contracts/v1.0.0/inspection-schema.json)).
- **Phase 5 — Guided Inspection Tools:** Upgraded `DiagnosticCentreFragment` with progress bar & 10-category filter chips, controller Display Reference patterns (`DisplayReferenceFragment`), and controller Audio Reference PCM tone generator (`AudioReferenceFragment`), clearly labeled as controller-side references.
- **Phase 6 — Disconnect Recovery & Lifecycle:** Auto-pause active inspection sessions to `PAUSED_DISCONNECTED` on mid-session `USB_DETACHED` (preserving saved results), plus Resume and confirmed Delete controls.
- **Phase 7 — Offline PDF Reports, QR & Signing:** New `:core-reporting` module generating multi-page A4 `PdfDocument` reports with embedded ZXing Core `3.5.3` (Apache-2.0) QR verification codes, `AndroidKeyStore` ECDSA P-256 local signatures, file SHA-256 hashing, and Room `reports` persistence.

## Cross-Platform Documentation & Specs
- [ARCHITECTURE.md](ARCHITECTURE.md) — Dual native architecture (Android Java + future separate Swift/SwiftUI iOS)
- [COMPATIBILITY_MATRIX.md](COMPATIBILITY_MATRIX.md) — 2×2 Controller × Target & 29-test capability matrix
- [PHASE3_ADB_DESIGN.md](PHASE3_ADB_DESIGN.md) — AOSP USB-bulk wire protocol & Keystore design
- [docs/contracts/v1.0.0/](docs/contracts/v1.0.0/README.md) — Shared JSON Schema & canonical 29-test catalog

## Modules

| Module | Type | Responsibility |
| --- | --- | --- |
| `:core-model` | Pure Java library | Domain enums, `CollectedValue`, `DiagnosticResult`, `DiagnosticTestCatalog`, `AdbCommandAllowlist`, `UuidGenerator` |
| `:core-database` | Android library (Room) | 10 Room entities/DAOs, repositories, `InspectionBundleExporter` (`v1.0.0` JSON) |
| `:core-usb` | Android library | USB Host capability check, descriptor classifier, `UsbConnectionEngine`, `UsbClaimedChannel` |
| `:core-adb` | Android library | AOSP USB-bulk ADB codec, `AdbKeyManager`, `BatteryHealthParser`, `DeviceInfoParser`, `ConnectivityAndSensorParser`, `AdbHostController` |
| `:core-reporting` | Android library | `PdfReportGenerator` (`PdfDocument`), `QrCodeRenderer` (ZXing `3.5.3`), `ReportSigner` (`AndroidKeyStore` ECDSA P-256) |
| `:app` | Android app (M3 Dark) | `MainActivity`, `PhoneProofViewModel`, `AppContainer`, 13 fragments, 5 adapters, custom views & audio player |

## Requirements & Build

- JDK 17 or 21, Android SDK Platform 35 & Build Tools 35.0.0, Gradle 8.8+ (AGP `8.6.1`)

```bash
# Run JVM unit tests across all modules
gradle :core-model:test :core-usb:testDebugUnitTest :core-adb:testDebugUnitTest :core-reporting:testDebugUnitTest

# Build debug APK
gradle :app:assembleDebug
```

## Physical Hardware Verification Gate

Before starting Phase 5+ or iOS implementation, complete [PHYSICAL_DEVICE_QA_CHECKLIST.md](PHYSICAL_DEVICE_QA_CHECKLIST.md) on real Android phones, cables, and OTG adapters.
