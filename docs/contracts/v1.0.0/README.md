# PhoneProof Shared Data Contracts (`v1.0.0`)

Platform-independent, versioned JSON contracts consumed by both the native **Android (Java)** controller and the future native **iOS (Swift / SwiftUI)** controller.

- [`inspection-schema.json`](inspection-schema.json) — JSON Schema Draft 2020-12 defining the portable `InspectionBundle` envelope (inspection metadata, controller/target platform descriptors, capability matrix flags, collected device values with provenance, test results, evidence attachments, audit trail, and report integrity metadata).
- [`test-catalog-v1.json`](test-catalog-v1.json) — Canonical 29-test catalog across all 10 diagnostic categories, matching `core-model/src/main/java/com/phoneproof/core/model/DiagnosticTestCatalog.java` verbatim.

## Compatibility Rules
1. Primary keys (`inspectionId`, `deviceId`, `resultId`, `evidenceId`, `reportId`) are **UUID v4 strings** — never IMEI or serial numbers.
2. Unperformed tests **must** remain `NOT_TESTED`; unsupported or blocked tests **must** be `UNAVAILABLE` with an explanatory `errorInfo`.
3. Every automated or manual measurement records its exact `testMethod` (`USB_DESCRIPTOR`, `AUTOMATED_ADB`, `GUIDED_MANUAL`, `VISUAL_REFERENCE`, `UNAVAILABLE`).
4. Minor contract versions (`1.x.y`) may add optional properties only; breaking changes require a new folder (`v2.0.0/`).
