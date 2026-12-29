import Foundation

/// Local offline shop branding and consent settings persisted on the iOS controller.
public struct ShopSettings: Codable, Equatable {
    public var shopName: String
    public var shopAddress: String
    public var shopPhone: String
    public var defaultTechnicianName: String
    public var reportDisclaimer: String
    public var requireConsentBeforeSession: Bool

    public init(
        shopName: String = "PhoneProof Inspection Desk",
        shopAddress: String = "",
        shopPhone: String = "",
        defaultTechnicianName: String = "Lead Technician",
        reportDisclaimer: String = "This report reflects guided manual checks and technician observations at the time of inspection. Automated USB/ADB diagnostics are UNAVAILABLE from an iOS controller. It does not certify hidden internal hardware condition or device authenticity.",
        requireConsentBeforeSession: Bool = true
    ) {
        self.shopName = shopName
        self.shopAddress = shopAddress
        self.shopPhone = shopPhone
        self.defaultTechnicianName = defaultTechnicianName
        self.reportDisclaimer = reportDisclaimer
        self.requireConsentBeforeSession = requireConsentBeforeSession
    }
}

/// Offline-first local file store saving each UUID-keyed InspectionBundle as JSON.
public final class LocalInspectionStore {
    private let baseURL: URL
    private let inspectionsDir: URL
    private let settingsURL: URL
    private let fm = FileManager.default

    public init(baseDirectory: URL? = nil) {
        if let custom = baseDirectory {
            self.baseURL = custom
        } else {
            let appSupport = fm.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
                ?? fm.temporaryDirectory
            self.baseURL = appSupport.appendingPathComponent("PhoneProofIOS", isDirectory: true)
        }
        self.inspectionsDir = self.baseURL.appendingPathComponent("inspections", isDirectory: true)
        self.settingsURL = self.baseURL.appendingPathComponent("shop_settings.json")
        try? fm.createDirectory(at: inspectionsDir, withIntermediateDirectories: true)
    }

    public func loadAll() -> [InspectionBundle] {
        guard let urls = try? fm.contentsOfDirectory(at: inspectionsDir, includingPropertiesForKeys: nil) else {
            return []
        }
        return urls
            .filter { $0.pathExtension == "json" }
            .compactMap { url in
                guard let data = try? Data(contentsOf: url) else { return nil }
                return try? InspectionBundleCodec.decode(data)
            }
            .sorted { $0.inspection.updatedAtEpochMs > $1.inspection.updatedAtEpochMs }
    }

    public func save(_ bundle: InspectionBundle) throws {
        try fm.createDirectory(at: inspectionsDir, withIntermediateDirectories: true)
        let data = try InspectionBundleCodec.encode(bundle)
        let url = inspectionsDir.appendingPathComponent("\(bundle.id).json")
        try data.write(to: url, options: [.atomic])
    }

    public func delete(id: String) throws {
        let url = inspectionsDir.appendingPathComponent("\(id).json")
        if fm.fileExists(atPath: url.path) {
            try fm.removeItem(at: url)
        }
    }

    public func loadSettings() -> ShopSettings {
        guard let data = try? Data(contentsOf: settingsURL),
              let settings = try? JSONDecoder().decode(ShopSettings.self, from: data) else {
            return ShopSettings()
        }
        return settings
    }

    public func saveSettings(_ settings: ShopSettings) throws {
        try fm.createDirectory(at: baseURL, withIntermediateDirectories: true)
        let data = try JSONEncoder().encode(settings)
        try data.write(to: settingsURL, options: [.atomic])
    }
}
