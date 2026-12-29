import Foundation

/// Cross-platform capability contract implemented honestly per controller/target combination.
public protocol TargetDiagnosticAdapter {
    var controllerPlatform: ControllerPlatform { get }
    var targetPlatform: TargetPlatform { get }
    var transportMode: TransportMode { get }
    var capabilities: TargetCapabilities { get }
    var limitationExplanation: String { get }

    func initialResults(timestampEpochMs: Int64) -> [DiagnosticResult]
}

/// Supported adapter for iOS (iPhone) controller inspecting either an Android or iPhone target.
///
/// Why USB/ADB are strictly unavailable on iPhone:
/// - Apple provides no generic USB Host API to third-party iOS apps.
/// - `ExternalAccessory` requires MFi-certified hardware with an Apple authentication chip.
/// - `USBDriverKit` is unavailable on iPhone (restricted to M-series USB-C iPadOS/macOS with Apple-approved VID entitlements).
/// - Undocumented Apple protocols (`lockdownd`, `usbmuxd`, `libimobiledevice`), private APIs, and jailbreaks are forbidden.
public struct GuidedManualAdapter: TargetDiagnosticAdapter {
    public let controllerPlatform: ControllerPlatform = .ios
    public let targetPlatform: TargetPlatform
    public let transportMode: TransportMode = .guidedManual
    public let capabilities = TargetCapabilities(
        usbDescriptorRead: false,
        adbReadOnlyShell: false,
        guidedManual: true
    )

    public init(targetPlatform: TargetPlatform) {
        self.targetPlatform = targetPlatform
    }

    public var limitationExplanation: String {
        switch targetPlatform {
        case .android:
            return "iOS (iPhone) provides no generic USB Host API for direct ADB inspection. Automated USB/ADB checks are marked UNAVAILABLE; guided manual inspection is available without installing software on the Android phone."
        case .ios:
            return "Direct USB communication between two iPhones requires undocumented Apple protocols (forbidden) and lacks generic USB Host access on iPhone. Automated checks are marked UNAVAILABLE; guided manual inspection is available."
        case .unknown:
            return "Select target platform. Only guided manual checks are supported from an iOS controller."
        }
    }

    public func initialResults(timestampEpochMs: Int64 = Date.epochMillisecondsNow) -> [DiagnosticResult] {
        DiagnosticTestCatalog.all.map { def in
            let isUsbOnlyOnIos = def.defaultMethod == .usbDescriptor
            let isUnavailable = def.requiresAdb || isUsbOnlyOnIos
            let status: TestStatus = isUnavailable ? .unavailable : .notTested
            let errorInfo = isUnavailable ? def.limitationNote : ""
            return DiagnosticResult(
                testId: def.id,
                category: def.category,
                testName: def.name,
                status: status,
                testMethod: isUnavailable ? .unavailable : def.defaultMethod,
                errorInfo: errorInfo,
                timestampEpochMs: timestampEpochMs
            )
        }
    }
}
