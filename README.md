# PhoneProof

**Offline-first Android USB Smartphone Diagnostic Controller**

PhoneProof uses one Android smartphone (the controller) to inspect another Android smartphone over a physical USB data connection — with **no companion app**, **no root**, **no bootloader unlock**, and **no internet permission required** for core inspections.

## Current Milestone: Phase 1 & Phase 2

Following the phased engineering plan, this repository currently implements:

- **Phase 1 — Project Foundation**
  - Native **Java 17** multi-module Gradle architecture (`:app`, `:core-model`, `:core-database`, `:core-usb`)
  - Material Design 3 dark-first diagnostic UI (`Theme.Material3.Dark.NoActionBar`) with ViewBinding and Jetpack Navigation
  - Offline-first Room 2.6.1 database (`phoneproof.db`, WAL mode, schema export enabled) with all 10 required entities and DAOs (`inspections`, `devices`, `diagnostic_tests`, `test_results`, `customers`, `technicians`, `reports`, `attachments`, `shop_settings`, `audit_events`)
  - UUID primary keys (never IMEI) and explicit owner-consent recording
  - Manual constructor DI via `AppContainer` (`PhoneProofApp`)
  - Zero `INTERNET` permission in `AndroidManifest.xml`

- **Phase 2 — USB Host Connection Engine**
  - `UsbHostCapabilityChecker` (`FEATURE_USB_HOST` + `UsbManager` check; `usb.host` declared `required="false"` so unsupported controllers still install and run Guided Manual Mode)
  - `UsbDescriptorSnapshot` & `UsbDeviceClassifier` (identifies ADB `0xFF/0x42/0x01` + bulk IN/OUT endpoints, MTP, PTP, Mass Storage, AOA, CDC, HID, Audio, Hub, charging-only/zero-interface devices)
  - `UsbConnectionEngine` running on a dedicated single-threaded executor with:
    - Android 13+/14+ compliant `ContextCompat.RECEIVER_NOT_EXPORTED` dynamic receiver registration
    - Android 12+/14+ compliant explicit `PendingIntent.FLAG_MUTABLE` USB permission requests
    - `SecurityException`-safe descriptor reading (`getSerialNumber()` restriction awareness)
    - Safe `openDevice()` / `claimInterface()` / `releaseInterface()` / `close()` verification without crashing on disconnects
    - Clear troubleshooting messages for charging-only cables, USB role negotiation mismatches, OTG limits, and disabled USB debugging

- **Phase 3 Readiness (Read-Only Safety Foundation Only)**
  - `AdbCommandAllowlist` strictly validates read-only diagnostic commands and blocks shell metacharacters and destructive commands.
  - `AdbGuidanceFragment` documents voluntary owner steps to enable/disable USB debugging.
  - **Honest status:** ADB wire protocol framing, RSA key generation/storage, and live shell queries are **not implemented yet** — they begin in Phase 3 after physical hardware verification of Phase 2.

## Modules

| Module | Type | Responsibility |
| --- | --- | --- |
| `:core-model` | Pure Java library | Domain enums, `CollectedValue`, `DiagnosticResult`, `DiagnosticTestCatalog`, `AdbCommandAllowlist`, `UuidGenerator` |
| `:core-database` | Android library (Room) | 10 Room entities, 10 DAOs, `TypeConverters`, `PhoneProofDatabase`, `InspectionRepository`, `SettingsRepository` |
| `:core-usb` | Android library | USB Host capability check, pure-Java descriptor classifier, OEM VID hint registry, `UsbConnectionEngine` |
| `:app` | Android app (M3 Dark) | `MainActivity`, `PhoneProofViewModel`, `AppContainer`, 11 fragments, 5 RecyclerView adapters |

## Requirements & Build

- JDK 17 or 21
- Android SDK Platform 35 & Build Tools 35.0.0
- Gradle 8.8+

```bash
# Run pure-JVM unit tests
gradle :core-model:test :core-usb:testDebugUnitTest

# Build debug APK
gradle :app:assembleDebug

# Run Android Lint
gradle :app:lintDebug
```

## Physical Hardware Verification Gate

Before starting Phase 3 (ADB Host Engine), complete every check in [PHYSICAL_DEVICE_QA_CHECKLIST.md](PHYSICAL_DEVICE_QA_CHECKLIST.md) on real Android phones, cables, and OTG adapters.
