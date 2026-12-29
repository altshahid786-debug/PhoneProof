# PhoneProof Cross-Platform Architecture & Engineering Blueprint

> **Document Status:** `DRAFT — AWAITING REVIEW & APPROVAL`  
> **Gate Rule:** No existing Android source code (`.java`, `.xml`, `.gradle`, `.toml`) will be modified, and no iOS implementation will begin, until this architecture document and [COMPATIBILITY_MATRIX.md](COMPATIBILITY_MATRIX.md) are reviewed and approved.

---

## 1. Repository Audit (Completed Work as of `262835b`)

Inspected commit `262835b` on branch `main` (clean working tree):

| Component | Status | Verified Artifacts |
| --- | --- | --- |
| **`:core-model`** (pure Java 17) | Completed (Phases 1–2) | 14 domain classes (`TestStatus`, `TestCategory`, `TestMethod`, `InspectionStatus`, `AvailabilityStatus`, `CollectedValue`, `DiagnosticResult`, `DiagnosticTestDefinition`, `DiagnosticTestCatalog` with **29 unique tests across 10 categories**, `AdbCommandAllowlist` with **17 read-only commands**, `UsbTransportKind`, `UsbConnectionState`, `UsbErrorCode`, `UuidGenerator`). **7/7 JUnit tests passing.** |
| **`:core-database`** (Room `2.6.1`) | Completed (Phase 1) | `PhoneProofDatabase` (WAL mode, schema v1 exported to `core-database/schemas/.../1.json`), 10 entities (`inspections`, `devices`, `diagnostic_tests`, `test_results`, `customers`, `technicians`, `reports`, `attachments`, `shop_settings`, `audit_events`), 10 DAOs, `Converters`, `InspectionRepository`, `SettingsRepository`. UUID primary keys only (never IMEI). |
| **`:core-usb`** (Android USB Host API) | Completed (Phase 2) | `UsbHostCapabilityChecker`, `UsbVendorRegistry` (VID hint table), `UsbEndpointSnapshot`, `UsbInterfaceSnapshot`, `UsbDescriptorSnapshot`, `UsbDeviceClassifier`, `UsbDeviceMapper` (`SecurityException`-safe serial handling), `UsbDeviceReport`, `UsbConnectionSnapshot`, `UsbConnectionEngine` (API 33+/34+ `RECEIVER_NOT_EXPORTED`, explicit `FLAG_MUTABLE` `PendingIntent`, single-executor open/claim/release/disconnect). **6/6 JUnit tests passing.** |
| **`:app`** (Material 3 Dark, Java 17) | Completed (Phases 1–2) | Manual DI `AppContainer`, `MainActivity` (SplashScreen, edge-to-edge, bottom nav, `USB_DEVICE_ATTACHED` routing), `PhoneProofViewModel`, 11 fragments, 5 RecyclerView adapters. **Zero `INTERNET` permission.** `android:allowBackup="false"`. Debug APK built (`6.8 MB`, `0.2.0-phase2`, SHA-256 `022d77f0...16df35`) and published at `v0.2.0-phase2`. |
| **Not yet implemented** | Planned (Phases 3–8) | `:core-adb` USB-bulk transport & RSA auth (Phase 3), device telemetry parsers (Phase 4), interactive guided test screens (Phase 5), interrupted-session recovery polish (Phase 6), PDF/QR/Keystore report signing (Phase 7), cross-OEM physical QA (Phase 8), and native Swift/SwiftUI iOS controller app. |
| **Outstanding verification gap** | Pending real hardware | `PHYSICAL_DEVICE_QA_CHECKLIST.md` has not yet been executed on physical Android phones/cables. Android `:app:lintDebug` has not yet run offline (`lint-gradle:31.6.1` uncached in VM). |

**Preservation Guarantee:** All four existing Android Java modules (`:app`, `:core-model`, `:core-database`, `:core-usb`) will be preserved intact. No migration to Kotlin Multiplatform, Flutter, or React Native will occur.

---

## 2. Cross-Platform System Architecture

PhoneProof operates as **two separate native controller applications** sharing **one versioned, platform-independent specification** (`contracts/v1.0.0/`).

```
┌───────────────────────────────────────────────────────────────────────────┐
│                 SHARED SPECIFICATION  (docs/contracts/v1.0.0/)            │
│  • inspection-schema.json (JSON Schema 2020-12, schemaVersion: "1.0.0")   │
│  • test-catalog-v1.json   (29 canonical test IDs, 10 categories)          │
│  • Common enums: PASS | FAIL | WARNING | NOT_TESTED | UNAVAILABLE         │
│  • Capability flags, report integrity envelope, verification ID rules     │
└───────────────────────────┬───────────────────────────┬───────────────────┘
                            │ conforms to               │ conforms to
                            ▼                           ▼
┌───────────────────────────────────────┐   ┌───────────────────────────────────┐
│   ANDROID CONTROLLER (Java 17, XML)   │   │  iOS CONTROLLER (Swift / SwiftUI) │
│   Repo path: / (existing modules)     │   │  Repo path: /ios/PhoneProofIOS/   │
│                                       │   │  (DO NOT START until Android      │
│  :app (M3 Dark, ViewModel, LiveData)  │   │   Phase 3 + contracts stabilize)  │
│   ├── :core-model (Java domain/enums) │   │                                   │
│   ├── :core-database (Room 2.6.1)     │   │  App (SwiftUI, MVVM/Observation)  │
│   ├── :core-usb (USB Host API)        │   │   ├── PhoneProofCore (SwiftPkg)   │
│   ├── :core-adb [Phase 3]             │   │   ├── Persistence (SwiftData /    │
│   │    └── UsbBulkAdbTransport        │   │   │    SQLite mirror of schema)   │
│   │    └── AdbRsaKeyStore             │   │   ├── TargetAdapters              │
│   │    └── AdbProtocolSession         │   │   │    ├── GuidedManualAdapter    │
│   ├── :core-diagnostics [Phase 4–5]   │   │   │    └── (Optional future LAN)  │
│   └── :core-reporting [Phase 7]       │   │   └── ReportEngine (PDFKit +      │
│        └── PdfDocument + QR +         │   │        CoreImage QR + CryptoKit)  │
│            Android Keystore           │   │                                   │
└───────────────────────────────────────┘   └───────────────────────────────────┘
```

### Target Adapter Pattern (Platform-Honest Execution)

Both controllers implement a `TargetDiagnosticAdapter` abstraction (Java interface on Android, Swift `protocol` on iOS) that explicitly declares its capabilities before any test runs:

| Adapter | Controller | Target | Transport | Automated Read-Only Scope | Guided Manual Scope |
| --- | --- | --- | --- | --- | --- |
| `AndroidUsbAdbAdapter` *(Phase 3–4)* | Android | Android | USB Host + ADB bulk (`0xFF/0x42/0x01`) + owner RSA auth | Device ID, OS build, CPU ABI, RAM, `/data` storage, display size/density, battery telemetry, sensor list, Wi-Fi/BT status (strictly allowlisted) | Always available alongside ADB for display, touch, audio, camera, physical, biometrics |
| `AndroidUsbDescriptorOnlyAdapter` *(Phase 2 — active)* | Android | Android (ADB off) or iPhone | USB Host descriptor read only | VID/PID, class/subclass/protocol, vendor hint (`0x05AC` = Apple Inc. for iPhone; PTP when unlocked) | Full 29-test guided workflow; OS/ADB telemetry marked `UNAVAILABLE` |
| `GuidedManualAdapter` *(Both platforms)* | Android / iOS | Android / iPhone | None (no cable or unsupported USB role) | None — **never fabricates values** | Full physical, display reference, touch, audio, camera, button, and consent workflow |
| *(Out of scope / forbidden)* | Any | iPhone | `usbmuxd` / `lockdownd` / `libimobiledevice` | **FORBIDDEN** — undocumented Apple protocols | — |
| *(Out of scope / unavailable)* | iPhone (iOS) | Android / iPhone | Generic USB Host / `USBDriverKit` | **UNAVAILABLE** on iPhone (MFi required for `ExternalAccessory`; `USBDriverKit` is M-series iPadOS/macOS only with restricted entitlements) | — |

---

## 3. Shared Data Contracts (`schemaVersion: "1.0.0"`)

Canonical JSON contracts live under `docs/contracts/v1.0.0/`:
- [docs/contracts/v1.0.0/inspection-schema.json](docs/contracts/v1.0.0/inspection-schema.json) — JSON Schema Draft 2020-12 defining an interchangeable `InspectionBundle` (`inspection`, `controller`, `target`, `deviceProfile`, `capabilities`, `results[]`, `evidence[]`, `auditEvents[]`, `report`).
- [docs/contracts/v1.0.0/test-catalog-v1.json](docs/contracts/v1.0.0/test-catalog-v1.json) — Authoritative mirror of all **29 test IDs** currently defined in `DiagnosticTestCatalog.java`.

### Versioning Policy
- Semantic versioning (`MAJOR.MINOR.PATCH`):
  - **PATCH:** typo/guidance text clarification; no ID or shape change.
  - **MINOR:** additive optional fields or new test IDs (older readers ignore unknown fields and preserve them on re-export).
  - **MAJOR:** breaking enum/field rename or removal; requires explicit migration adapter and side-by-side schema file (`v2.0.0/`).
- Every persisted and exported inspection record **must** include `schemaVersion`, `inspectionId` (UUID v4 — **never IMEI/serial**), `controllerPlatform` (`ANDROID` | `IOS`), and `targetPlatform` (`ANDROID` | `IOS` | `UNKNOWN`).

### Canonical Result Semantics (Identical on Android & iOS)
- `PASS`: Verified directly by an available adapter or explicit technician confirmation against defined criteria.
- `FAIL`: Verified defect, mismatch, or failed inspection criterion.
- `WARNING`: Partial pass, degraded observation, cable/mode mismatch (e.g., MTP without ADB), or coarse OS value with caveats.
- `NOT_TESTED`: Supported/possible check that has **not** been executed yet. Never treated as `PASS`.
- `UNAVAILABLE`: Technically unavailable on the current controller→target combination, OS version, permission state, or hardware SKU. Always accompanied by `errorInfo` explaining *why*.

### Report Integrity Envelope (Phase 7)
- `reportId` (UUID v4), `verificationId` (unique lookup code embedded in QR payload), `payloadSha256` (hex SHA-256 of canonicalized JSON), `signatureAlgorithm` (`ECDSA_P256_SHA256` or `NONE`), `signedLocally` (`boolean`), and `limitationsDisclaimer` (explicitly states report does not certify hidden internal components or device authenticity).
- Android keys live in `AndroidKeyStore`; future iOS keys live in `Secure Enclave` / Keychain via `CryptoKit`.

---

## 4. Android Incremental Module Plan

1. **Preserve untouched:** `:core-model`, `:core-database`, `:core-usb`, `:app`.
2. **Phase 3 (new module `:core-adb`):** Pure-Java ADB protocol codec (`AdbMessage`, `AdbAuthProtocol`, `AdbStreamState`) + Android USB-bulk adapter (`UsbBulkAdbTransport`) + `AndroidKeyStore`/encrypted RSA-2048 ADB key manager (`AdbKeyManager`) + `AdbHostClient` enforcing `AdbCommandAllowlist`. Detailed wire specification in [PHASE3_ADB_DESIGN.md](PHASE3_ADB_DESIGN.md).
3. **Contract Serialization Module (or package in `:core-model`):** Add lightweight JSON export/import conforming to `inspection-schema.json` using Android's built-in `org.json` (zero extra third-party dependencies!).
4. **Phase 4 (`:core-diagnostics` parsers):** Pure-Java parsers for `getprop`, `/proc/meminfo`, `df -k /data`, `wm size`, `wm density`, `dumpsys battery`, `dumpsys sensorservice`, `dumpsys wifi`, `dumpsys bluetooth_manager` with provenance (`CollectedValue<T>`), graceful partial-output handling, and OEM fixture unit tests.
5. **Phase 5–7:** Guided interactive test screens, session recovery polish, PDF/QR/Keystore reporting (`android.graphics.pdf.PdfDocument` + QR library after license review).
6. **iOS Initiation Gate:** Do **not** scaffold `/ios/PhoneProofIOS/` until:
   - `docs/contracts/v1.0.0/` is approved and validated with golden JSON fixtures,
   - Android Phase 3 (`:core-adb`) and Phase 4 parsers pass unit tests and real-device smoke tests, and
   - Room database export/import round-trips `InspectionBundle` v1.0.0 without data loss.

---

## 5. Dependency & License Audit (Existing + Planned Phase 3)

### Existing Modules (Verified in Phase 1–2)
| Artifact | Version | License | Notes |
| --- | --- | --- | --- |
| `androidx.appcompat`, `core`, `splashscreen`, `activity`, `fragment`, `constraintlayout`, `recyclerview`, `lifecycle`, `navigation`, `room` (`2.6.1`) | Pinned in `gradle/libs.versions.toml` | Apache-2.0 | Java 17 compatible; Room 2.6.1 chosen over Room 3.0 (Kotlin/KSP-only). |
| `com.google.android.material:material` | `1.12.0` | Apache-2.0 | Views-based M3 dark theme (maintenance mode post-I/O 2026; retained because Java is mandated). |
| `junit:junit` | `4.13.2` | EPL-1.0 | Test-only. |

### Phase 3 ADB Library Decision
| Candidate | Transport | License | Decision |
| --- | --- | --- | --- |
| `cgutman/AdbLib` / `tananaev/adblib` | TCP socket | BSD-3-Clause | Rejected — unmaintained / TCP-oriented, not USB bulk. |
| `MuntashirAkon/libadb-android` | TCP / TLS pairing | Dual GPL-3.0-or-later / Apache-2.0 + LGPL-3.0 `spake2-android` | Rejected — author notes library has never had a security audit; Wireless TLS deps unnecessary for USB bulk. |
| **First-party `:core-adb`** | `UsbDeviceConnection.bulkTransfer()` | Project-owned | **Selected** — zero new third-party runtime dependencies; strictly enforces `AdbCommandAllowlist`; RSA-2048 keys generated using standard JDK `java.security` + Android Keystore wrapping. |

### Planned Phase 7 Dependency Note
- PDF generation uses platform `android.graphics.pdf.PdfDocument` (zero dependency).
- QR generation candidate for later license review: `com.google.zxing:core` (Apache-2.0, pure Java, no Android transitive deps).
- iOS (future): 100% Apple system frameworks (`SwiftUI`, `SwiftData`, `PDFKit`, `CoreImage`, `CryptoKit`, `AVFoundation`, `ExternalAccessory` only if MFi hardware is ever introduced) — zero third-party deps required.

---

## 6. Non-Negotiable Security & Honesty Boundaries

1. **Zero companion app** on the inspected Android or iOS device.
2. **Zero undocumented protocols:** No `usbmuxd`, `lockdownd`, private Apple frameworks, jailbreaks, root, bootloader unlocks, or ADB security bypasses.
3. **Zero arbitrary shell:** `:core-adb` refuses any command failing `AdbCommandAllowlist.requireAllowed()`.
4. **Offline-first:** No `INTERNET` permission in core Android builds; iOS similarly requires no network permission for core guided inspections and local reports.
5. **Privacy-by-default:** `allowBackup="false"`, UUID primary keys (never IMEI), explicit owner consent gate, audit trail omits customer PII and raw secrets/tokens.
6. **Honest limitations:** Reference color screens, touch tracking, microphone/speaker checks, cameras, and physical chassis checks are always tagged `VISUAL_REFERENCE` or `GUIDED_MANUAL` when performed without a target-side app.

---

## 7. Approval Gate Checklist

Before modifying any existing code or creating `:core-adb`, please confirm:
- [ ] Approve the 2-app native architecture (preserve Android Java + future separate Swift/SwiftUI iOS).
- [ ] Approve [COMPATIBILITY_MATRIX.md](COMPATIBILITY_MATRIX.md) (explicitly accepting `UNAVAILABLE` for automated diagnostics on Android→iPhone, iOS→Android, and iOS→iPhone without undocumented protocols/MFi).
- [ ] Approve `docs/contracts/v1.0.0/` schema and the 29 canonical test IDs.
- [ ] Approve [PHASE3_ADB_DESIGN.md](PHASE3_ADB_DESIGN.md) to begin implementing `:core-adb` incrementally (codec + tests first, then USB transport + Keystore key manager, then UI wiring).
- [ ] Confirm whether to proceed with Phase 3 coding in parallel while physical Phase 2 QA is pending, noting that live USB-bulk ADB verification still requires real Android devices.
