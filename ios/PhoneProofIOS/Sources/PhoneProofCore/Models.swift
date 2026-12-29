import Foundation

/// Shared contract constants aligned with `docs/contracts/v1.0.0/inspection-schema.json`.
public enum PhoneProofSchema {
    public static let version = "1.0.0"
    public static let catalogVersion = "1.0.0"
    public static let appVersion = "0.1.0-ios-scaffold"
}

public enum ControllerPlatform: String, Codable, CaseIterable {
    case android = "ANDROID"
    case ios = "IOS"
    case windows = "WINDOWS"
}

public enum TargetPlatform: String, Codable, CaseIterable, Identifiable {
    case android = "ANDROID"
    case ios = "IOS"
    case unknown = "UNKNOWN"

    public var id: String { rawValue }

    public var displayName: String {
        switch self {
        case .android: return "Android"
        case .ios: return "iPhone (iOS)"
        case .unknown: return "Unknown"
        }
    }
}

public enum TransportMode: String, Codable {
    case none = "NONE"
    case usbDescriptorOnly = "USB_DESCRIPTOR_ONLY"
    case usbAdbAuthorized = "USB_ADB_AUTHORIZED"
    case guidedManual = "GUIDED_MANUAL"
}

public enum TestCategory: String, Codable, CaseIterable, Identifiable {
    case device = "DEVICE"
    case battery = "BATTERY"
    case display = "DISPLAY"
    case touchscreen = "TOUCHSCREEN"
    case audio = "AUDIO"
    case camera = "CAMERA"
    case sensors = "SENSORS"
    case connectivity = "CONNECTIVITY"
    case physical = "PHYSICAL"
    case functional = "FUNCTIONAL"

    public var id: String { rawValue }

    public var displayName: String {
        switch self {
        case .device: return "Device"
        case .battery: return "Battery"
        case .display: return "Display"
        case .touchscreen: return "Touchscreen"
        case .audio: return "Audio"
        case .camera: return "Camera"
        case .sensors: return "Sensors"
        case .connectivity: return "Connectivity"
        case .physical: return "Physical"
        case .functional: return "Functional"
        }
    }
}

public enum TestStatus: String, Codable, CaseIterable, Identifiable {
    case pass = "PASS"
    case fail = "FAIL"
    case warning = "WARNING"
    case notTested = "NOT_TESTED"
    case unavailable = "UNAVAILABLE"

    public var id: String { rawValue }

    public var displayLabel: String {
        switch self {
        case .pass: return "Pass"
        case .fail: return "Fail"
        case .warning: return "Warning"
        case .notTested: return "Not Tested"
        case .unavailable: return "Unavailable"
        }
    }
}

public enum TestMethod: String, Codable, CaseIterable {
    case usbDescriptor = "USB_DESCRIPTOR"
    case automatedAdb = "AUTOMATED_ADB"
    case guidedManual = "GUIDED_MANUAL"
    case visualReference = "VISUAL_REFERENCE"
    case unavailable = "UNAVAILABLE"

    public var displayLabel: String {
        switch self {
        case .usbDescriptor: return "USB Descriptor"
        case .automatedAdb: return "ADB Read-Only"
        case .guidedManual: return "Guided Manual"
        case .visualReference: return "Visual Reference (Controller)"
        case .unavailable: return "Unavailable"
        }
    }
}

public enum AvailabilityStatus: String, Codable {
    case available = "AVAILABLE"
    case restricted = "RESTRICTED"
    case unavailable = "UNAVAILABLE"
    case notCollected = "NOT_COLLECTED"
}

public enum InspectionStatus: String, Codable, CaseIterable {
    case created = "CREATED"
    case connecting = "CONNECTING"
    case awaitingAuthorization = "AWAITING_AUTHORIZATION"
    case inProgress = "IN_PROGRESS"
    case pausedDisconnected = "PAUSED_DISCONNECTED"
    case completed = "COMPLETED"
    case cancelled = "CANCELLED"

    public var displayLabel: String {
        switch self {
        case .created: return "Created"
        case .connecting: return "Connecting"
        case .awaitingAuthorization: return "Awaiting Authorization"
        case .inProgress: return "In Progress"
        case .pausedDisconnected: return "Paused (Disconnected)"
        case .completed: return "Completed"
        case .cancelled: return "Cancelled"
        }
    }
}

/// Scalar value matching `inspection-schema.json` `$defs.collectedValue.properties.value`
/// (`string | number | boolean | null`).
public enum JSONScalar: Codable, Equatable, Sendable {
    case string(String)
    case integer(Int64)
    case double(Double)
    case bool(Bool)
    case null

    public var displayString: String {
        switch self {
        case .string(let v): return v
        case .integer(let v): return String(v)
        case .double(let v): return String(v)
        case .bool(let v): return v ? "true" : "false"
        case .null: return ""
        }
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.singleValueContainer()
        if container.decodeNil() {
            self = .null
        } else if let boolVal = try? container.decode(Bool.self) {
            self = .bool(boolVal)
        } else if let intVal = try? container.decode(Int64.self) {
            self = .integer(intVal)
        } else if let doubleVal = try? container.decode(Double.self) {
            self = .double(doubleVal)
        } else if let strVal = try? container.decode(String.self) {
            self = .string(strVal)
        } else {
            throw DecodingError.dataCorruptedError(
                in: container,
                debugDescription: "Expected JSON scalar (string, number, boolean, or null) for CollectedValue.value"
            )
        }
    }

    public func encode(to encoder: Encoder) throws {
        var container = encoder.singleValueContainer()
        switch self {
        case .string(let v): try container.encode(v)
        case .integer(let v): try container.encode(v)
        case .double(let v): try container.encode(v)
        case .bool(let v): try container.encode(v)
        case .null: try container.encodeNil()
        }
    }
}

public struct CollectedValue: Codable, Equatable {
    public let value: JSONScalar?
    public let collectionMethod: TestMethod
    public let availabilityStatus: AvailabilityStatus
    public let collectedAtEpochMs: Int64
    public let limitations: String?

    public init(
        value: JSONScalar?,
        collectionMethod: TestMethod,
        availabilityStatus: AvailabilityStatus,
        collectedAtEpochMs: Int64,
        limitations: String? = nil
    ) {
        self.value = value
        self.collectionMethod = collectionMethod
        self.availabilityStatus = availabilityStatus
        self.collectedAtEpochMs = collectedAtEpochMs
        self.limitations = limitations
    }

    private enum CodingKeys: String, CodingKey {
        case value, collectionMethod, availabilityStatus, collectedAtEpochMs, limitations
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        if container.contains(.value) {
            if try container.decodeNil(forKey: .value) {
                self.value = .null
            } else {
                self.value = try container.decode(JSONScalar.self, forKey: .value)
            }
        } else {
            self.value = nil
        }
        self.collectionMethod = try container.decode(TestMethod.self, forKey: .collectionMethod)
        self.availabilityStatus = try container.decode(AvailabilityStatus.self, forKey: .availabilityStatus)
        self.collectedAtEpochMs = try container.decode(Int64.self, forKey: .collectedAtEpochMs)
        self.limitations = try container.decodeIfPresent(String.self, forKey: .limitations)
    }
}

public struct DiagnosticTestDefinition: Identifiable, Codable, Equatable {
    public let id: String
    public let category: TestCategory
    public let name: String
    public let defaultMethod: TestMethod
    public let requiresAdb: Bool
    public let guidance: String
    public let limitationNote: String

    public init(
        id: String,
        category: TestCategory,
        name: String,
        defaultMethod: TestMethod,
        requiresAdb: Bool,
        guidance: String,
        limitationNote: String
    ) {
        self.id = id
        self.category = category
        self.name = name
        self.defaultMethod = defaultMethod
        self.requiresAdb = requiresAdb
        self.guidance = guidance
        self.limitationNote = limitationNote
    }
}

public struct DiagnosticResult: Identifiable, Codable, Equatable {
    public var id: String { resultId }
    public let resultId: String
    public let testId: String
    public let category: TestCategory
    public let testName: String
    public var status: TestStatus
    public var testMethod: TestMethod
    public var expectedValue: String
    public var actualValue: String
    public var technicianNotes: String
    public var errorInfo: String
    public var evidenceReference: String
    public var timestampEpochMs: Int64

    public init(
        resultId: String = UUID().uuidString.lowercased(),
        testId: String,
        category: TestCategory,
        testName: String,
        status: TestStatus,
        testMethod: TestMethod,
        expectedValue: String = "",
        actualValue: String = "",
        technicianNotes: String = "",
        errorInfo: String = "",
        evidenceReference: String = "",
        timestampEpochMs: Int64 = Date.epochMillisecondsNow
    ) {
        self.resultId = resultId
        self.testId = testId
        self.category = category
        self.testName = testName
        self.status = status
        self.testMethod = testMethod
        self.expectedValue = expectedValue
        self.actualValue = actualValue
        self.technicianNotes = technicianNotes
        self.errorInfo = errorInfo
        self.evidenceReference = evidenceReference
        self.timestampEpochMs = timestampEpochMs
    }

    private enum CodingKeys: String, CodingKey {
        case resultId, testId, category, testName, status, testMethod
        case expectedValue, actualValue, technicianNotes, errorInfo
        case evidenceReference, timestampEpochMs
    }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.resultId = try c.decodeIfPresent(String.self, forKey: .resultId) ?? UUID().uuidString.lowercased()
        self.testId = try c.decode(String.self, forKey: .testId)
        self.category = try c.decode(TestCategory.self, forKey: .category)
        self.testName = try c.decode(String.self, forKey: .testName)
        self.status = try c.decode(TestStatus.self, forKey: .status)
        self.testMethod = try c.decode(TestMethod.self, forKey: .testMethod)
        self.expectedValue = try c.decodeIfPresent(String.self, forKey: .expectedValue) ?? ""
        self.actualValue = try c.decodeIfPresent(String.self, forKey: .actualValue) ?? ""
        self.technicianNotes = try c.decodeIfPresent(String.self, forKey: .technicianNotes) ?? ""
        self.errorInfo = try c.decodeIfPresent(String.self, forKey: .errorInfo) ?? ""
        self.evidenceReference = try c.decodeIfPresent(String.self, forKey: .evidenceReference) ?? ""
        self.timestampEpochMs = try c.decode(Int64.self, forKey: .timestampEpochMs)
    }
}

public struct EvidenceAttachment: Identifiable, Codable, Equatable {
    public let id: String
    public let inspectionId: String
    public let testId: String?
    public let mimeType: String
    public let relativeFileName: String
    public let sha256Hash: String
    public let caption: String
    public let createdAtEpochMs: Int64

    private enum CodingKeys: String, CodingKey {
        case id, inspectionId, testId, mimeType, relativeFileName, sha256Hash, caption, createdAtEpochMs
    }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.id = try c.decode(String.self, forKey: .id)
        self.inspectionId = try c.decode(String.self, forKey: .inspectionId)
        self.testId = try c.decodeIfPresent(String.self, forKey: .testId)
        self.mimeType = try c.decode(String.self, forKey: .mimeType)
        self.relativeFileName = try c.decodeIfPresent(String.self, forKey: .relativeFileName) ?? ""
        self.sha256Hash = try c.decode(String.self, forKey: .sha256Hash)
        self.caption = try c.decodeIfPresent(String.self, forKey: .caption) ?? ""
        self.createdAtEpochMs = try c.decode(Int64.self, forKey: .createdAtEpochMs)
    }
}

public struct AuditEvent: Identifiable, Codable, Equatable {
    public let id: String
    public let inspectionId: String?
    public let eventType: String
    public let summary: String
    public let timestampEpochMs: Int64

    public init(
        id: String = UUID().uuidString.lowercased(),
        inspectionId: String?,
        eventType: String,
        summary: String,
        timestampEpochMs: Int64 = Date.epochMillisecondsNow
    ) {
        self.id = id
        self.inspectionId = inspectionId
        self.eventType = eventType
        self.summary = summary
        self.timestampEpochMs = timestampEpochMs
    }
}

public struct ReportMetadata: Codable, Equatable {
    public let reportId: String
    public let verificationId: String
    public let payloadSha256: String
    public let signatureAlgorithm: String
    public let signatureBase64: String?
    public let signedLocally: Bool
    public let limitationsDisclaimer: String
    public let createdAtEpochMs: Int64

    public init(
        reportId: String,
        verificationId: String,
        payloadSha256: String,
        signatureAlgorithm: String,
        signatureBase64: String?,
        signedLocally: Bool,
        limitationsDisclaimer: String,
        createdAtEpochMs: Int64
    ) {
        self.reportId = reportId
        self.verificationId = verificationId
        self.payloadSha256 = payloadSha256
        self.signatureAlgorithm = signatureAlgorithm
        self.signatureBase64 = signatureBase64
        self.signedLocally = signedLocally
        self.limitationsDisclaimer = limitationsDisclaimer
        self.createdAtEpochMs = createdAtEpochMs
    }

    private enum CodingKeys: String, CodingKey {
        case reportId, verificationId, payloadSha256, signatureAlgorithm
        case signatureBase64, signedLocally, limitationsDisclaimer, createdAtEpochMs
    }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.reportId = try c.decode(String.self, forKey: .reportId)
        self.verificationId = try c.decode(String.self, forKey: .verificationId)
        self.payloadSha256 = try c.decode(String.self, forKey: .payloadSha256)
        self.signatureAlgorithm = try c.decodeIfPresent(String.self, forKey: .signatureAlgorithm) ?? "NONE"
        self.signatureBase64 = try c.decodeIfPresent(String.self, forKey: .signatureBase64)
        self.signedLocally = try c.decode(Bool.self, forKey: .signedLocally)
        self.limitationsDisclaimer = try c.decode(String.self, forKey: .limitationsDisclaimer)
        self.createdAtEpochMs = try c.decode(Int64.self, forKey: .createdAtEpochMs)
    }
}

public struct TargetCapabilities: Codable, Equatable {
    public let usbDescriptorRead: Bool
    public let adbReadOnlyShell: Bool
    public let guidedManual: Bool

    public init(usbDescriptorRead: Bool, adbReadOnlyShell: Bool, guidedManual: Bool) {
        self.usbDescriptorRead = usbDescriptorRead
        self.adbReadOnlyShell = adbReadOnlyShell
        self.guidedManual = guidedManual
    }
}

public struct ControllerInfo: Codable, Equatable {
    public let platform: ControllerPlatform
    public let osVersion: String
    public let appVersion: String
    public let usbHostSupported: Bool

    public init(platform: ControllerPlatform, osVersion: String, appVersion: String, usbHostSupported: Bool) {
        self.platform = platform
        self.osVersion = osVersion
        self.appVersion = appVersion
        self.usbHostSupported = usbHostSupported
    }
}

public struct TargetInfo: Codable, Equatable {
    public let platform: TargetPlatform
    public let transportMode: TransportMode
    public let capabilities: TargetCapabilities
    public var collectedFields: [String: CollectedValue]

    public init(
        platform: TargetPlatform,
        transportMode: TransportMode,
        capabilities: TargetCapabilities,
        collectedFields: [String: CollectedValue] = [:]
    ) {
        self.platform = platform
        self.transportMode = transportMode
        self.capabilities = capabilities
        self.collectedFields = collectedFields
    }

    private enum CodingKeys: String, CodingKey {
        case platform, transportMode, capabilities, collectedFields
    }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.platform = try c.decode(TargetPlatform.self, forKey: .platform)
        self.transportMode = try c.decode(TransportMode.self, forKey: .transportMode)
        self.capabilities = try c.decode(TargetCapabilities.self, forKey: .capabilities)
        self.collectedFields = try c.decodeIfPresent([String: CollectedValue].self, forKey: .collectedFields) ?? [:]
    }
}

public struct InspectionRecord: Identifiable, Codable, Equatable {
    public let id: String
    public let deviceLabel: String
    public let technicianName: String
    public var status: InspectionStatus
    public let consentGranted: Bool
    public let consentTimestampEpochMs: Int64?
    public var connectionSummary: String
    public var notes: String
    public let createdAtEpochMs: Int64
    public var updatedAtEpochMs: Int64
    public var completedAtEpochMs: Int64?

    public init(
        id: String = UUID().uuidString.lowercased(),
        deviceLabel: String,
        technicianName: String = "",
        status: InspectionStatus = .created,
        consentGranted: Bool,
        consentTimestampEpochMs: Int64?,
        connectionSummary: String = "",
        notes: String = "",
        createdAtEpochMs: Int64 = Date.epochMillisecondsNow,
        updatedAtEpochMs: Int64 = Date.epochMillisecondsNow,
        completedAtEpochMs: Int64? = nil
    ) {
        self.id = id
        self.deviceLabel = deviceLabel
        self.technicianName = technicianName
        self.status = status
        self.consentGranted = consentGranted
        self.consentTimestampEpochMs = consentTimestampEpochMs
        self.connectionSummary = connectionSummary
        self.notes = notes
        self.createdAtEpochMs = createdAtEpochMs
        self.updatedAtEpochMs = updatedAtEpochMs
        self.completedAtEpochMs = completedAtEpochMs
    }

    private enum CodingKeys: String, CodingKey {
        case id, deviceLabel, technicianName, status, consentGranted, consentTimestampEpochMs
        case connectionSummary, notes, createdAtEpochMs, updatedAtEpochMs, completedAtEpochMs
    }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.id = try c.decode(String.self, forKey: .id)
        self.deviceLabel = try c.decode(String.self, forKey: .deviceLabel)
        self.technicianName = try c.decodeIfPresent(String.self, forKey: .technicianName) ?? ""
        self.status = try c.decode(InspectionStatus.self, forKey: .status)
        self.consentGranted = try c.decode(Bool.self, forKey: .consentGranted)
        self.consentTimestampEpochMs = try c.decodeIfPresent(Int64.self, forKey: .consentTimestampEpochMs)
        self.connectionSummary = try c.decodeIfPresent(String.self, forKey: .connectionSummary) ?? ""
        self.notes = try c.decodeIfPresent(String.self, forKey: .notes) ?? ""
        self.createdAtEpochMs = try c.decode(Int64.self, forKey: .createdAtEpochMs)
        self.updatedAtEpochMs = try c.decode(Int64.self, forKey: .updatedAtEpochMs)
        self.completedAtEpochMs = try c.decodeIfPresent(Int64.self, forKey: .completedAtEpochMs)
    }
}

/// Top-level portable JSON envelope matching `docs/contracts/v1.0.0/inspection-schema.json`.
public struct InspectionBundle: Identifiable, Codable, Equatable {
    public var id: String { inspection.id }
    public let schemaVersion: String
    public var exportedAtEpochMs: Int64
    public var inspection: InspectionRecord
    public let controller: ControllerInfo
    public var target: TargetInfo
    public var results: [DiagnosticResult]
    public var evidence: [EvidenceAttachment]
    public var auditEvents: [AuditEvent]
    public var report: ReportMetadata?

    public init(
        schemaVersion: String = PhoneProofSchema.version,
        exportedAtEpochMs: Int64 = Date.epochMillisecondsNow,
        inspection: InspectionRecord,
        controller: ControllerInfo,
        target: TargetInfo,
        results: [DiagnosticResult],
        evidence: [EvidenceAttachment] = [],
        auditEvents: [AuditEvent],
        report: ReportMetadata? = nil
    ) {
        self.schemaVersion = schemaVersion
        self.exportedAtEpochMs = exportedAtEpochMs
        self.inspection = inspection
        self.controller = controller
        self.target = target
        self.results = results
        self.evidence = evidence
        self.auditEvents = auditEvents
        self.report = report
    }

    private enum CodingKeys: String, CodingKey {
        case schemaVersion, exportedAtEpochMs, inspection, controller
        case target, results, evidence, auditEvents, report
    }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.schemaVersion = try c.decode(String.self, forKey: .schemaVersion)
        self.exportedAtEpochMs = try c.decodeIfPresent(Int64.self, forKey: .exportedAtEpochMs) ?? 0
        self.inspection = try c.decode(InspectionRecord.self, forKey: .inspection)
        self.controller = try c.decode(ControllerInfo.self, forKey: .controller)
        self.target = try c.decode(TargetInfo.self, forKey: .target)
        self.results = try c.decode([DiagnosticResult].self, forKey: .results)
        self.evidence = try c.decodeIfPresent([EvidenceAttachment].self, forKey: .evidence) ?? []
        self.auditEvents = try c.decode([AuditEvent].self, forKey: .auditEvents)
        self.report = try c.decodeIfPresent(ReportMetadata.self, forKey: .report)
    }
}

public extension Date {
    static var epochMillisecondsNow: Int64 {
        Int64(Date().timeIntervalSince1970 * 1000.0)
    }
}
