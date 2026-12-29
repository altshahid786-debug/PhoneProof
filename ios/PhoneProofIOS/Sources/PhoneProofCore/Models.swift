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

public struct CollectedValue: Codable, Equatable {
    public let value: String?
    public let collectionMethod: TestMethod
    public let availabilityStatus: AvailabilityStatus
    public let collectedAtEpochMs: Int64
    public let limitations: String?

    public init(
        value: String?,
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
        technicianName: String,
        status: InspectionStatus = .created,
        consentGranted: Bool,
        consentTimestampEpochMs: Int64?,
        connectionSummary: String,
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
}

public extension Date {
    static var epochMillisecondsNow: Int64 {
        Int64(Date().timeIntervalSince1970 * 1000.0)
    }
}
