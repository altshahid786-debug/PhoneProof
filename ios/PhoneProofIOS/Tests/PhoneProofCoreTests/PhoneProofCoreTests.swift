import XCTest
@testable import PhoneProofCore

final class PhoneProofCoreTests: XCTestCase {

    func testCatalogContainsAll29UniqueTestsAcross10Categories() {
        let catalog = DiagnosticTestCatalog.all
        XCTAssertEqual(catalog.count, 29)

        let uniqueIds = Set(catalog.map(\.id))
        XCTAssertEqual(uniqueIds.count, 29)

        let categories = Set(catalog.map(\.category))
        XCTAssertEqual(categories.count, 10)
        XCTAssertEqual(categories, Set(TestCategory.allCases))
    }

    func testGuidedManualAdapterHonestyForAndroidAndIphoneTargets() {
        for target in [TargetPlatform.android, TargetPlatform.ios] {
            let adapter = GuidedManualAdapter(targetPlatform: target)
            XCTAssertEqual(adapter.controllerPlatform, .ios)
            XCTAssertEqual(adapter.transportMode, .guidedManual)
            XCTAssertFalse(adapter.capabilities.usbDescriptorRead)
            XCTAssertFalse(adapter.capabilities.adbReadOnlyShell)
            XCTAssertTrue(adapter.capabilities.guidedManual)

            let results = adapter.initialResults(timestampEpochMs: 1_700_000_000_000)
            XCTAssertEqual(results.count, DiagnosticTestCatalog.all.count)

            for def in DiagnosticTestCatalog.all {
                guard let result = results.first(where: { $0.testId == def.id }) else {
                    return XCTFail("Missing result for \(def.id)")
                }
                let expectedUnavailable = def.requiresAdb || def.defaultMethod == .usbDescriptor
                if expectedUnavailable {
                    XCTAssertEqual(result.status, .unavailable, "\(def.id) must be UNAVAILABLE on iOS")
                    XCTAssertEqual(result.testMethod, .unavailable)
                    XCTAssertFalse(result.errorInfo.isEmpty, "\(def.id) must explain why unavailable")
                } else {
                    XCTAssertEqual(result.status, .notTested, "\(def.id) must start as NOT_TESTED")
                    XCTAssertNotEqual(result.status, .pass)
                    XCTAssertEqual(result.testMethod, def.defaultMethod)
                }
            }
        }
    }

    func testInspectionBundleJsonRoundTripAndConsentFields() throws {
        let now: Int64 = 1_735_460_000_000
        let adapter = GuidedManualAdapter(targetPlatform: .ios)
        let inspection = InspectionRecord(
            id: "11111111-2222-4333-8444-555555555555",
            deviceLabel: "iPhone 15 Pro (Sample)",
            technicianName: "Alex",
            status: .inProgress,
            consentGranted: true,
            consentTimestampEpochMs: now,
            connectionSummary: "Guided manual mode (no USB host on iPhone)",
            notes: "Owner approved inspection.",
            createdAtEpochMs: now,
            updatedAtEpochMs: now
        )
        let bundle = InspectionBundle(
            exportedAtEpochMs: now,
            inspection: inspection,
            controller: ControllerInfo(
                platform: .ios,
                osVersion: "iOS 17.6",
                appVersion: PhoneProofSchema.appVersion,
                usbHostSupported: false
            ),
            target: TargetInfo(
                platform: .ios,
                transportMode: adapter.transportMode,
                capabilities: adapter.capabilities,
                collectedFields: [
                    "batteryHealthNote": CollectedValue(
                        value: nil,
                        collectionMethod: .unavailable,
                        availabilityStatus: .unavailable,
                        collectedAtEpochMs: now,
                        limitations: "No public iOS API reads battery health of another phone."
                    )
                ]
            ),
            results: adapter.initialResults(timestampEpochMs: now),
            evidence: [],
            auditEvents: [
                AuditEvent(
                    id: "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee",
                    inspectionId: inspection.id,
                    eventType: "SESSION_CREATED",
                    summary: "Created guided manual session with owner consent.",
                    timestampEpochMs: now
                )
            ],
            report: ReportMetadata(
                reportId: "99999999-8888-4777-8666-555555555555",
                verificationId: "PP-11111111-ABC12",
                payloadSha256: String(repeating: "a", count: 64),
                signatureAlgorithm: "ECDSA_P256_SHA256",
                signatureBase64: "c2ln",
                signedLocally: true,
                limitationsDisclaimer: "Guided manual inspection only.",
                createdAtEpochMs: now
            )
        )

        let data = try InspectionBundleCodec.encode(bundle)
        let decoded = try InspectionBundleCodec.decode(data)

        XCTAssertEqual(decoded.schemaVersion, "1.0.0")
        XCTAssertEqual(decoded.inspection.consentGranted, true)
        XCTAssertEqual(decoded.inspection.consentTimestampEpochMs, now)
        XCTAssertEqual(decoded.results.count, 29)
        XCTAssertEqual(decoded.report?.signatureAlgorithm, "ECDSA_P256_SHA256")
        XCTAssertEqual(decoded, bundle)
    }

    func testDecodeRejectsUnsupportedSchemaVersion() throws {
        let now: Int64 = 1_735_460_000_000
        let bundle = InspectionBundle(
            schemaVersion: "2.0.0",
            exportedAtEpochMs: now,
            inspection: InspectionRecord(
                deviceLabel: "Unsupported",
                technicianName: "Tech",
                consentGranted: true,
                consentTimestampEpochMs: now,
                connectionSummary: "Guided manual"
            ),
            controller: ControllerInfo(
                platform: .ios,
                osVersion: "iOS 17.0",
                appVersion: PhoneProofSchema.appVersion,
                usbHostSupported: false
            ),
            target: TargetInfo(
                platform: .android,
                transportMode: .guidedManual,
                capabilities: TargetCapabilities(
                    usbDescriptorRead: false,
                    adbReadOnlyShell: false,
                    guidedManual: true
                )
            ),
            results: [],
            auditEvents: []
        )

        let data = try InspectionBundleCodec.encode(bundle)
        XCTAssertThrowsError(try InspectionBundleCodec.decode(data)) { error in
            guard case InspectionBundleCodec.CodecError.unsupportedSchemaVersion("2.0.0") = error else {
                return XCTFail("Unexpected error: \(error)")
            }
        }
    }

    func testLocalInspectionStoreSaveLoadDeleteAndSettings() throws {
        let tempDir = FileManager.default.temporaryDirectory
            .appendingPathComponent("PhoneProofCoreTests-\(UUID().uuidString)", isDirectory: true)
        defer { try? FileManager.default.removeItem(at: tempDir) }

        let store = LocalInspectionStore(baseDirectory: tempDir)
        let now = Date.epochMillisecondsNow
        let adapter = GuidedManualAdapter(targetPlatform: .android)
        let bundle = InspectionBundle(
            inspection: InspectionRecord(
                deviceLabel: "Pixel 8",
                technicianName: "Sam",
                consentGranted: true,
                consentTimestampEpochMs: now,
                connectionSummary: "Guided manual"
            ),
            controller: ControllerInfo(
                platform: .ios,
                osVersion: "iOS 17.5",
                appVersion: PhoneProofSchema.appVersion,
                usbHostSupported: false
            ),
            target: TargetInfo(
                platform: .android,
                transportMode: adapter.transportMode,
                capabilities: adapter.capabilities
            ),
            results: adapter.initialResults(timestampEpochMs: now),
            auditEvents: []
        )

        try store.save(bundle)
        let loaded = store.loadAll()
        XCTAssertEqual(loaded.count, 1)
        XCTAssertEqual(loaded.first?.id, bundle.id)

        var settings = store.loadSettings()
        settings.shopName = "Demo Repair Shop"
        try store.saveSettings(settings)
        XCTAssertEqual(store.loadSettings().shopName, "Demo Repair Shop")

        try store.delete(id: bundle.id)
        XCTAssertTrue(store.loadAll().isEmpty)
    }

    func testAndroidExportedBundleDecodesWithOptionalFieldsAndMixedScalars() throws {
        // Matches InspectionBundleExporter.java output (no technicianName, report: null, mixed scalars)
        let androidJson = """
        {
          "schemaVersion": "1.0.0",
          "exportedAtEpochMs": 1735460000000,
          "inspection": {
            "id": "22222222-3333-4444-8555-666666666666",
            "deviceLabel": "Pixel 8 Pro",
            "status": "COMPLETED",
            "consentGranted": true,
            "consentTimestampEpochMs": 1735459900000,
            "connectionSummary": "USB ADB authorized",
            "notes": "",
            "createdAtEpochMs": 1735459900000,
            "updatedAtEpochMs": 1735460000000,
            "completedAtEpochMs": 1735460000000
          },
          "controller": {
            "platform": "ANDROID",
            "osVersion": "Android 15 (API 35)",
            "appVersion": "0.7.0-phase7",
            "usbHostSupported": true
          },
          "target": {
            "platform": "ANDROID",
            "transportMode": "USB_ADB_AUTHORIZED",
            "capabilities": {
              "usbDescriptorRead": true,
              "adbReadOnlyShell": true,
              "guidedManual": true
            },
            "collectedFields": {
              "usbVidPid": {
                "value": "0x18D1:0x4EE7",
                "collectionMethod": "USB_DESCRIPTOR",
                "availabilityStatus": "AVAILABLE",
                "collectedAtEpochMs": 1735459910000,
                "limitations": "USB VID/PID hint only."
              },
              "batteryTempDeciC": {
                "value": 312,
                "collectionMethod": "AUTOMATED_ADB",
                "availabilityStatus": "AVAILABLE",
                "collectedAtEpochMs": 1735459920000
              },
              "voltageV": {
                "value": 4.18,
                "collectionMethod": "AUTOMATED_ADB",
                "availabilityStatus": "AVAILABLE",
                "collectedAtEpochMs": 1735459920000
              },
              "isCharging": {
                "value": true,
                "collectionMethod": "AUTOMATED_ADB",
                "availabilityStatus": "AVAILABLE",
                "collectedAtEpochMs": 1735459920000
              },
              "imei": {
                "value": null,
                "collectionMethod": "UNAVAILABLE",
                "availabilityStatus": "RESTRICTED",
                "collectedAtEpochMs": 1735459920000
              }
            }
          },
          "results": [
            {
              "testId": "bat_telemetry",
              "category": "BATTERY",
              "testName": "Battery Level, Voltage & Temperature",
              "status": "PASS",
              "testMethod": "AUTOMATED_ADB",
              "timestampEpochMs": 1735459920000
            }
          ],
          "auditEvents": [
            {
              "id": "bbbbbbbb-cccc-4ddd-8eee-ffffffffffff",
              "inspectionId": "22222222-3333-4444-8555-666666666666",
              "eventType": "SESSION_COMPLETED",
              "summary": "Completed on Android.",
              "timestampEpochMs": 1735460000000
            }
          ],
          "report": null
        }
        """

        let decoded = try InspectionBundleCodec.decode(Data(androidJson.utf8))
        XCTAssertEqual(decoded.controller.platform, .android)
        XCTAssertEqual(decoded.inspection.technicianName, "")
        XCTAssertNil(decoded.report)
        XCTAssertEqual(decoded.evidence.count, 0)
        XCTAssertEqual(decoded.target.collectedFields["usbVidPid"]?.value, .string("0x18D1:0x4EE7"))
        XCTAssertEqual(decoded.target.collectedFields["batteryTempDeciC"]?.value, .integer(312))
        XCTAssertEqual(decoded.target.collectedFields["voltageV"]?.value, .double(4.18))
        XCTAssertEqual(decoded.target.collectedFields["isCharging"]?.value, .bool(true))
        XCTAssertEqual(decoded.target.collectedFields["imei"]?.value, .null)
        XCTAssertEqual(decoded.results.first?.actualValue, "")
    }
}
