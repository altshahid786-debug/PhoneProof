import Foundation
import SwiftUI
import UIKit
import PhoneProofCore

@MainActor
final class AppViewModel: ObservableObject {
    struct AlertMessage: Identifiable {
        let id = UUID()
        let title: String
        let message: String
    }

    @Published private(set) var bundles: [InspectionBundle] = []
    @Published var settings: ShopSettings
    @Published var activeAlert: AlertMessage?

    private let store: LocalInspectionStore

    init(store: LocalInspectionStore = LocalInspectionStore()) {
        self.store = store
        self.settings = store.loadSettings()
        self.bundles = store.loadAll()
    }

    var totalSessions: Int { bundles.count }
    var activeSessions: Int {
        bundles.filter { $0.inspection.status != .completed && $0.inspection.status != .cancelled }.count
    }
    var failedTestsCount: Int {
        bundles.reduce(0) { acc, b in acc + b.results.filter { $0.status == .fail }.count }
    }
    var reportsCount: Int {
        bundles.filter { $0.report != nil }.count
    }
    var recentReports: [InspectionBundle] {
        bundles
            .filter { $0.report != nil }
            .sorted { ($0.report?.createdAtEpochMs ?? 0) > ($1.report?.createdAtEpochMs ?? 0) }
            .prefix(5)
            .map { $0 }
    }

    func bundle(withId id: String) -> InspectionBundle? {
        bundles.first { $0.id == id }
    }

    @discardableResult
    func createSession(
        targetPlatform: TargetPlatform,
        deviceLabel: String,
        technicianName: String,
        notes: String,
        consentGranted: Bool
    ) -> InspectionBundle? {
        let trimmedLabel = deviceLabel.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmedLabel.isEmpty else {
            activeAlert = AlertMessage(title: "Device Label Required", message: "Enter a model or intake label for the inspected device.")
            return nil
        }
        if settings.requireConsentBeforeSession && !consentGranted {
            activeAlert = AlertMessage(title: "Owner Consent Required", message: "Confirm that the device owner approved this inspection before starting.")
            return nil
        }

        let now = Date.epochMillisecondsNow
        let adapter = GuidedManualAdapter(targetPlatform: targetPlatform)
        let inspectionId = UUID().uuidString.lowercased()
        let tech = technicianName.trimmingCharacters(in: .whitespacesAndNewlines)

        let record = InspectionRecord(
            id: inspectionId,
            deviceLabel: trimmedLabel,
            technicianName: tech.isEmpty ? settings.defaultTechnicianName : tech,
            status: .inProgress,
            consentGranted: consentGranted,
            consentTimestampEpochMs: consentGranted ? now : nil,
            connectionSummary: "Guided manual mode (no generic USB Host API on iPhone)",
            notes: notes.trimmingCharacters(in: .whitespacesAndNewlines),
            createdAtEpochMs: now,
            updatedAtEpochMs: now
        )

        let bundle = InspectionBundle(
            exportedAtEpochMs: now,
            inspection: record,
            controller: ControllerInfo(
                platform: .ios,
                osVersion: "iOS \(UIDevice.current.systemVersion)",
                appVersion: PhoneProofSchema.appVersion,
                usbHostSupported: false
            ),
            target: TargetInfo(
                platform: targetPlatform,
                transportMode: adapter.transportMode,
                capabilities: adapter.capabilities,
                collectedFields: [
                    "usbHostSupport": CollectedValue(
                        value: .bool(false),
                        collectionMethod: .unavailable,
                        availabilityStatus: .unavailable,
                        collectedAtEpochMs: now,
                        limitations: adapter.limitationExplanation
                    )
                ]
            ),
            results: adapter.initialResults(timestampEpochMs: now),
            evidence: [],
            auditEvents: [
                AuditEvent(
                    inspectionId: inspectionId,
                    eventType: "SESSION_CREATED",
                    summary: "Started \(targetPlatform.displayName) guided manual session (consent=\(consentGranted)).",
                    timestampEpochMs: now
                )
            ]
        )

        do {
            try store.save(bundle)
            reload()
            return bundle
        } catch {
            activeAlert = AlertMessage(title: "Save Failed", message: error.localizedDescription)
            return nil
        }
    }

    func updateResult(
        bundleId: String,
        resultId: String,
        status: TestStatus,
        actualValue: String,
        notes: String
    ) {
        guard var target = bundle(withId: bundleId),
              let idx = target.results.firstIndex(where: { $0.resultId == resultId }) else { return }

        let now = Date.epochMillisecondsNow
        let oldStatus = target.results[idx].status
        target.results[idx].status = status
        target.results[idx].actualValue = actualValue.trimmingCharacters(in: .whitespacesAndNewlines)
        target.results[idx].technicianNotes = notes.trimmingCharacters(in: .whitespacesAndNewlines)
        target.results[idx].timestampEpochMs = now
        if status != .unavailable && target.results[idx].testMethod == .unavailable {
            target.results[idx].testMethod = .guidedManual
        }

        target.inspection.updatedAtEpochMs = now
        if target.inspection.status == .created || target.inspection.status == .pausedDisconnected {
            target.inspection.status = .inProgress
        }
        target.exportedAtEpochMs = now

        if oldStatus != status {
            target.auditEvents.append(AuditEvent(
                inspectionId: bundleId,
                eventType: "RESULT_UPDATED",
                summary: "\(target.results[idx].testId): \(oldStatus.rawValue) -> \(status.rawValue)",
                timestampEpochMs: now
            ))
        }
        persist(target)
    }

    func completeSession(bundleId: String) {
        guard var target = bundle(withId: bundleId) else { return }
        let now = Date.epochMillisecondsNow
        target.inspection.status = .completed
        target.inspection.updatedAtEpochMs = now
        target.inspection.completedAtEpochMs = now
        target.exportedAtEpochMs = now
        target.auditEvents.append(AuditEvent(
            inspectionId: bundleId,
            eventType: "SESSION_COMPLETED",
            summary: "Technician marked inspection session completed.",
            timestampEpochMs: now
        ))
        persist(target)
    }

    func resumeSession(bundleId: String) {
        guard var target = bundle(withId: bundleId) else { return }
        let now = Date.epochMillisecondsNow
        target.inspection.status = .inProgress
        target.inspection.updatedAtEpochMs = now
        target.inspection.completedAtEpochMs = nil
        target.exportedAtEpochMs = now
        target.auditEvents.append(AuditEvent(
            inspectionId: bundleId,
            eventType: "SESSION_RESUMED",
            summary: "Technician resumed inspection session.",
            timestampEpochMs: now
        ))
        persist(target)
    }

    func deleteSession(bundleId: String) {
        if let existing = bundle(withId: bundleId), let report = existing.report {
            let pdfURL = ReportService.reportsDirectory().appendingPathComponent("PhoneProof-\(report.verificationId).pdf")
            try? FileManager.default.removeItem(at: pdfURL)
        }
        let jsonURL = ReportService.exportsDirectory().appendingPathComponent("PhoneProof-\(bundleId).json")
        try? FileManager.default.removeItem(at: jsonURL)

        do {
            try store.delete(id: bundleId)
            reload()
        } catch {
            activeAlert = AlertMessage(title: "Delete Failed", message: error.localizedDescription)
        }
    }

    func generateReport(bundleId: String) -> URL? {
        guard var target = bundle(withId: bundleId) else { return nil }
        do {
            let generated = try ReportService.generateSignedReport(bundle: target, settings: settings)
            let now = generated.metadata.createdAtEpochMs
            target.report = generated.metadata
            target.inspection.updatedAtEpochMs = now
            target.exportedAtEpochMs = now
            target.auditEvents.append(AuditEvent(
                inspectionId: bundleId,
                eventType: "REPORT_GENERATED",
                summary: "Generated PDF report \(generated.metadata.verificationId) (signed=\(generated.metadata.signedLocally)).",
                timestampEpochMs: now
            ))
            persist(target)
            return generated.pdfURL
        } catch {
            activeAlert = AlertMessage(title: "Report Generation Failed", message: error.localizedDescription)
            return nil
        }
    }

    func reportFileURL(for bundle: InspectionBundle) -> URL? {
        guard let report = bundle.report else { return nil }
        let url = ReportService.reportsDirectory().appendingPathComponent("PhoneProof-\(report.verificationId).pdf")
        return FileManager.default.fileExists(atPath: url.path) ? url : nil
    }

    func exportJsonBundle(bundleId: String) -> URL? {
        guard let target = bundle(withId: bundleId) else { return nil }
        do {
            let data = try InspectionBundleCodec.encode(target)
            let url = ReportService.exportsDirectory().appendingPathComponent("PhoneProof-\(bundleId).json")
            try data.write(to: url, options: [.atomic])
            return url
        } catch {
            activeAlert = AlertMessage(title: "Export Failed", message: error.localizedDescription)
            return nil
        }
    }

    func saveSettings(_ newSettings: ShopSettings) {
        do {
            try store.saveSettings(newSettings)
            settings = newSettings
        } catch {
            activeAlert = AlertMessage(title: "Settings Save Failed", message: error.localizedDescription)
        }
    }

    private func persist(_ bundle: InspectionBundle) {
        do {
            try store.save(bundle)
            reload()
        } catch {
            activeAlert = AlertMessage(title: "Save Failed", message: error.localizedDescription)
        }
    }

    private func reload() {
        bundles = store.loadAll()
    }
}
