# PhoneProof Architecture & Dependency Audit

## Module Dependency Graph

```
:app
 ├── :core-usb      ──┐
 ├── :core-database ──┼── :core-model (pure Java 17, zero Android deps)
 └── :core-model    ──┘
```

## Engineering Design Decisions

1. **Java 17 + XML Views + Material 3 Dark Theme**
   - Java is the mandated primary language. Views-based Material Components for Android (`1.12.0`) provides full Material Design 3 support in Java without introducing Kotlin/Compose compiler dependencies.
2. **Manual DI (`AppContainer`)**
   - Keeps build times fast, removes reflection/annotation-processing overhead, and keeps object lifetimes explicit.
3. **Room 2.6.1 (instead of Room 3.0)**
   - Room 3.0 generates Kotlin only and requires KSP. Room 2.6.1 has mature Java `annotationProcessor` code generation with schema export (`core-database/schemas/`).
4. **Offline-First & Least-Privilege Security**
   - No `INTERNET` permission is declared in Phase 1 & 2.
   - `android:allowBackup="false"` plus explicit backup/data-extraction exclusion rules prevent customer records and `phoneproof.db` from syncing to cloud backups automatically.
   - `android.hardware.usb.host` uses `required="false"` so devices without OTG can still install PhoneProof, receive an honest `USB_HOST_UNSUPPORTED` message, and log guided manual checks.
   - USB `PendingIntent` on API 31+/34+ uses an explicit package-scoped `Intent` with `FLAG_MUTABLE`, and dynamic receivers use `RECEIVER_NOT_EXPORTED`.
   - `DiagnosticTestCatalog` marks all ADB-dependent tests `UNAVAILABLE` and manual tests `NOT_TESTED` until actually performed.

## Dependency & License Audit

| Artifact | Version | License | Java / API Notes | Status |
| --- | --- | --- | --- | --- |
| `androidx.appcompat:appcompat` | 1.7.0 | Apache-2.0 | Java OK, API 21+ | Active (Google) |
| `com.google.android.material:material` | 1.12.0 | Apache-2.0 | Java OK, API 21+ (maintenance mode post-I/O 2026 in favor of Compose) | Active maintenance |
| `androidx.constraintlayout:constraintlayout` | 2.2.0 | Apache-2.0 | Java OK, API 21+ | Active |
| `androidx.recyclerview:recyclerview` | 1.3.2 | Apache-2.0 | Java OK, API 19+ | Active |
| `androidx.core:core` | 1.15.0 | Apache-2.0 | Java OK, compileSdk 35 | Active |
| `androidx.core:core-splashscreen` | 1.0.1 | Apache-2.0 | Java OK, API 23+ | Active |
| `androidx.activity:activity` | 1.9.3 | Apache-2.0 | Java OK, compileSdk 35 | Active |
| `androidx.fragment:fragment` | 1.8.5 | Apache-2.0 | Java OK, compileSdk 35 | Active |
| `androidx.lifecycle:lifecycle-viewmodel` / `livedata` | 2.8.7 | Apache-2.0 | Java OK, compileSdk 35 | Active |
| `androidx.navigation:navigation-fragment` / `ui` | 2.8.4 | Apache-2.0 | Java OK, compileSdk 35 | Active |
| `androidx.room:room-runtime` / `room-compiler` | 2.6.1 | Apache-2.0 | Java `annotationProcessor` OK | Stable maintenance |
| `junit:junit` | 4.13.2 | EPL-1.0 | Test-only | Stable |
| `androidx.test.ext:junit` | 1.2.1 | Apache-2.0 | AndroidTest-only | Active |
| `androidx.test.espresso:espresso-core` | 3.6.1 | Apache-2.0 | AndroidTest-only | Active |

## Phase 3 ADB Host Library Evaluation

| Candidate | Transport | License | Security / Maintenance Assessment | Decision |
| --- | --- | --- | --- | --- |
| `cgutman/AdbLib` | TCP sockets | BSD-3-Clause | Unmaintained; TCP-oriented (not Android `UsbDeviceConnection` bulk transport) | Rejected |
| `tananaev/adblib` | TCP sockets | BSD-3-Clause | TCP-oriented fork; still lacks USB bulk framing | Rejected |
| `MuntashirAkon/libadb-android` | TCP / TLS pairing | Dual GPL-3.0-or-later OR Apache-2.0 (pulls LGPL-3.0 `spake2-android`) | Author explicitly notes library has never undergone a security audit; Wireless Debugging TLS deps unnecessary for USB bulk ADB | Rejected for core USB transport |
| First-party `:core-adb` (planned Phase 3) | Android `UsbDeviceConnection.bulkTransfer()` | Project-owned | Small surface area implementing AOSP `CNXN` / `AUTH` / `OPEN` / `OKAY` / `WRTE` / `CLSE` framing, RSA keys in Android Keystore, strictly enforcing `AdbCommandAllowlist` | **Selected for Phase 3** |

## Honest Hardware & OS Limitations

- **No companion app on target:** PhoneProof cannot render full-screen color patterns on the inspected phone's display, capture raw touchscreen heatmaps on the target, or record directly through the target microphone/speakers. Those tests are transparently classified as `VISUAL_REFERENCE` or `GUIDED_MANUAL`.
- **Battery health & cycle count:** Standard Android APIs and `dumpsys battery` often expose only coarse health labels (e.g., Good) and do not provide exact mAh capacity on many OEM builds.
- **IMEI / Serial number:** Restricted on Android 10+ and treated as optional, access-controlled metadata — never used as a primary key.
- **USB role negotiation:** Two USB-C phones connected directly may negotiate either device as host; OTG adapters and charging-only cables vary widely across manufacturers.
