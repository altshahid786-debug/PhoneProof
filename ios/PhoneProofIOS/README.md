# PhoneProof for iOS (Native Swift / SwiftUI Scaffold)

Separate native iOS controller application for **PhoneProof**, aligned to the platform-independent [`v1.0.0` data contracts](../../docs/contracts/v1.0.0/inspection-schema.json) and canonical 29-test catalog ([`test-catalog-v1.json`](../../docs/contracts/v1.0.0/test-catalog-v1.json)).

> **Verification Status:** This scaffold was authored on a Linux build host where `swift` / `swiftc` and Xcode are **not installed**. Swift compilation, `swift test`, Xcode builds, and iOS Simulator / device runtime tests have **NOT** been executed here and must be run on macOS with Xcode 15+. Only static Python parity checks against `docs/contracts/v1.0.0/` and syntax balance checks were run on Linux.

## What Is Included

- **Swift Package (`PhoneProofCore`)** — zero third-party dependencies, iOS 17+ / macOS 14+:
  - `Sources/PhoneProofCore/Models.swift` — `Codable` `v1.0.0` contract types (`InspectionBundle`, `DiagnosticResult`, `ReportMetadata`, `AuditEvent`, `EvidenceAttachment`, `CollectedValue`, enums).
  - `Sources/PhoneProofCore/TestCatalog.swift` — all 29 canonical diagnostic test definitions across 10 categories matching Android `DiagnosticTestCatalog.java`.
  - `Sources/PhoneProofCore/TargetAdapter.swift` — `TargetDiagnosticAdapter` protocol and `GuidedManualAdapter` (marks USB/ADB checks `UNAVAILABLE` and manual/visual checks `NOT_TESTED` for both Android and iPhone targets).
  - `Sources/PhoneProofCore/InspectionBundleCodec.swift` — JSON encoder/decoder enforcing `schemaVersion` prefix `"1."`.
  - `Sources/PhoneProofCore/LocalInspectionStore.swift` — offline-first JSON storage under Application Support + `ShopSettings`.
  - `Tests/PhoneProofCoreTests/PhoneProofCoreTests.swift` — XCTest suite covering catalog count/uniqueness, adapter honesty, JSON round-trip, unsupported schema rejection, and local store CRUD.
- **Native SwiftUI App (`PhoneProofIOSApp`)** — zero third-party dependencies, offline-first, dark-first palette matching Android `colors.xml`:
  - `project.yml` — XcodeGen spec (`com.phoneproof.ios`, iOS 17.0+, no network entitlements).
  - `Services/ReportService.swift` — `UIGraphicsPDFRenderer` A4 PDF generation, `CoreImage` (`CIQRCodeGenerator`) QR payload (`PHONEPROOF:V1:<verificationId>:<sha256_16>`), and Keychain-persisted `CryptoKit` ECDSA P-256 signing (`ECDSA_P256_SHA256`).
  - `ViewModels/AppViewModel.swift` — `@MainActor` session manager enforcing owner consent and incremental persistence.
  - `Views/` — `DashboardView`, `NewInspectionView`, `InspectionDetailView`, `DiagnosticCentreView`, `DisplayReferenceView` (8 controller-side reference patterns), `AudioReferenceView` (`AVAudioEngine` 250/1000/4000 Hz Stereo/L/R controller-side tones), `CompatibilityView` (2×2 matrix), `ReportPreviewView` (`PDFKit`), and `SettingsView`.

## Honest iOS Platform Boundaries

- **No generic USB Host API on iPhone:** Third-party iOS apps cannot perform raw USB descriptor discovery or host an ADB session.
- **MFi / DriverKit restrictions:** `ExternalAccessory` requires MFi-certified hardware; `USBDriverKit` is restricted to M-series USB-C iPadOS/macOS with Apple-approved VID entitlements.
- **No undocumented protocols:** PhoneProof never uses `lockdownd`, `usbmuxd`, `libimobiledevice`, private APIs, or jailbreaks.
- **Battery health honesty:** Automated battery health reading of another phone is strictly `UNAVAILABLE` from an iPhone controller; technicians may record visual observations only if the owner opens Settings > Battery > Battery Health on the inspected phone.
- **Reference tools:** Display patterns and audio tones run on the **controller iPhone** only and never claim direct access to the target phone's display or speakers.

## Building & Testing on macOS

### 1. Run `PhoneProofCore` unit tests (SwiftPM)

```bash
cd ios/PhoneProofIOS
swift test
```

### 2. Generate the Xcode project and run the iOS app

Requires Xcode 15+ and optionally [XcodeGen](https://github.com/yonaskolb/XcodeGen):

```bash
cd ios/PhoneProofIOS/PhoneProofIOSApp
xcodegen generate
open PhoneProofIOS.xcodeproj
```

Or create an iOS App project manually in Xcode targeting iOS 17.0+, add `ios/PhoneProofIOS` as a local Swift package (`PhoneProofCore`), and include the Swift files from `ios/PhoneProofIOS/PhoneProofIOSApp/`.

## Interoperability with PhoneProof Android

Exported JSON bundles (`PhoneProof-<uuid>.json`) follow `docs/contracts/v1.0.0/inspection-schema.json`:

- Same `schemaVersion` (`"1.0.0"`)
- Same 29 test IDs across 10 categories
- Same status values (`PASS`, `FAIL`, `WARNING`, `NOT_TESTED`, `UNAVAILABLE`)
- Same QR verification string (`PHONEPROOF:V1:<verificationId>:<sha256_16>`) and signing algorithm identifier (`ECDSA_P256_SHA256`)

Android Java modules (`:app`, `:core-model`, `:core-database`, `:core-usb`, `:core-adb`, `:core-reporting`) remain unchanged.
