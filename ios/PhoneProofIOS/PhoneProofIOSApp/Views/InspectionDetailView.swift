import SwiftUI
import PhoneProofCore

struct InspectionDetailView: View {
    @EnvironmentObject private var viewModel: AppViewModel
    @Environment(\.dismiss) private var dismiss

    let bundleId: String

    @State private var previewItem: PreviewPDFItem?
    @State private var exportURL: URL?
    @State private var confirmDelete = false

    private struct PreviewPDFItem: Identifiable {
        let id = UUID()
        let url: URL
    }

    var body: some View {
        Group {
            if let bundle = viewModel.bundle(withId: bundleId) {
                ScrollView {
                    VStack(alignment: .leading, spacing: 14) {
                        headerCard(bundle)
                        capabilitiesCard(bundle)
                        countsCard(bundle)
                        actionsCard(bundle)
                        if let report = bundle.report {
                            reportSummaryCard(bundle, report: report)
                        }
                        auditCard(bundle)
                    }
                    .padding(16)
                }
                .background(PhoneProofTheme.canvas)
                .navigationTitle(bundle.inspection.deviceLabel)
                .navigationBarTitleDisplayMode(.inline)
                .sheet(item: $previewItem) { item in
                    ReportPreviewView(pdfURL: item.url)
                }
                .task(id: bundle.inspection.updatedAtEpochMs) {
                    exportURL = viewModel.exportJsonBundle(bundleId: bundleId)
                }
                .confirmationDialog(
                    "Delete this inspection session and its local report files?",
                    isPresented: $confirmDelete,
                    titleVisibility: .visible
                ) {
                    Button("Delete Inspection", role: .destructive) {
                        viewModel.deleteSession(bundleId: bundleId)
                        dismiss()
                    }
                    Button("Cancel", role: .cancel) {}
                }
            } else {
                ContentUnavailableView("Inspection Not Found", systemImage: "doc.questionmark")
                    .background(PhoneProofTheme.canvas)
            }
        }
    }

    private func headerCard(_ bundle: InspectionBundle) -> some View {
        CardContainer {
            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Text(bundle.inspection.status.displayLabel.uppercased())
                        .font(.caption2.weight(.bold))
                        .foregroundStyle(PhoneProofTheme.primary)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                        .background(PhoneProofTheme.primaryContainer, in: Capsule())
                    Spacer()
                    Text(bundle.target.platform.displayName)
                        .font(.caption.weight(.medium))
                        .foregroundStyle(PhoneProofTheme.textSecondary)
                }
                Text("UUID: \(bundle.inspection.id)")
                    .font(.caption2.monospaced())
                    .foregroundStyle(PhoneProofTheme.textMuted)
                Text("Technician: \(bundle.inspection.technicianName)  •  Consent: \(bundle.inspection.consentGranted ? "Recorded" : "Not Recorded")")
                    .font(.caption)
                    .foregroundStyle(PhoneProofTheme.textSecondary)
                Text("Updated: \(DateDisplay.string(fromEpochMs: bundle.inspection.updatedAtEpochMs))")
                    .font(.caption2)
                    .foregroundStyle(PhoneProofTheme.textMuted)
                if !bundle.inspection.notes.isEmpty {
                    Text(bundle.inspection.notes)
                        .font(.caption)
                        .foregroundStyle(PhoneProofTheme.textPrimary)
                        .padding(.top, 2)
                }
            }
        }
    }

    private func capabilitiesCard(_ bundle: InspectionBundle) -> some View {
        CardContainer {
            VStack(alignment: .leading, spacing: 6) {
                Text("Target Adapter Capabilities")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(PhoneProofTheme.textPrimary)
                capRow("USB Descriptor Read", available: bundle.target.capabilities.usbDescriptorRead)
                capRow("ADB Read-Only Shell", available: bundle.target.capabilities.adbReadOnlyShell)
                capRow("Guided Manual Inspection", available: bundle.target.capabilities.guidedManual)
            }
        }
    }

    private func capRow(_ label: String, available: Bool) -> some View {
        HStack {
            Image(systemName: available ? "checkmark.circle.fill" : "minus.circle")
                .foregroundStyle(available ? PhoneProofTheme.pass : PhoneProofTheme.muted)
            Text(label)
                .font(.caption)
                .foregroundStyle(PhoneProofTheme.textSecondary)
            Spacer()
            Text(available ? "AVAILABLE" : "UNAVAILABLE")
                .font(.caption2.weight(.semibold))
                .foregroundStyle(available ? PhoneProofTheme.pass : PhoneProofTheme.muted)
        }
    }

    private func countsCard(_ bundle: InspectionBundle) -> some View {
        let pass = bundle.results.filter { $0.status == .pass }.count
        let warn = bundle.results.filter { $0.status == .warning }.count
        let fail = bundle.results.filter { $0.status == .fail }.count
        let unavail = bundle.results.filter { $0.status == .unavailable }.count
        let pending = bundle.results.filter { $0.status == .notTested }.count

        return CardContainer {
            HStack(spacing: 8) {
                countChip("PASS", pass, PhoneProofTheme.pass)
                countChip("WARN", warn, PhoneProofTheme.warning)
                countChip("FAIL", fail, PhoneProofTheme.fail)
                countChip("N/A", unavail, PhoneProofTheme.muted)
                countChip("TODO", pending, PhoneProofTheme.info)
            }
        }
    }

    private func countChip(_ label: String, _ count: Int, _ color: Color) -> some View {
        VStack(spacing: 2) {
            Text("\(count)")
                .font(.headline.weight(.bold))
                .foregroundStyle(color)
            Text(label)
                .font(.caption2)
                .foregroundStyle(PhoneProofTheme.textMuted)
        }
        .frame(maxWidth: .infinity)
    }

    private func actionsCard(_ bundle: InspectionBundle) -> some View {
        VStack(spacing: 10) {
            NavigationLink {
                DiagnosticCentreView(bundleId: bundle.id)
            } label: {
                actionButtonLabel(title: "Open Guided Checklist", icon: "checklist", primary: true)
            }

            Button {
                if let url = viewModel.generateReport(bundleId: bundle.id) {
                    previewItem = PreviewPDFItem(url: url)
                }
            } label: {
                actionButtonLabel(title: "Generate Signed PDF Report", icon: "doc.badge.plus", primary: false)
            }

            if let existingURL = exportURL {
                ShareLink(item: existingURL) {
                    actionButtonLabel(title: "Export v1.0.0 JSON Bundle", icon: "square.and.arrow.up", primary: false)
                }
            } else {
                Button {
                    exportURL = viewModel.exportJsonBundle(bundleId: bundle.id)
                } label: {
                    actionButtonLabel(title: "Prepare v1.0.0 JSON Export", icon: "square.and.arrow.up", primary: false)
                }
            }

            HStack(spacing: 10) {
                if bundle.inspection.status == .completed {
                    Button {
                        viewModel.resumeSession(bundleId: bundle.id)
                    } label: {
                        Text("Resume")
                            .font(.subheadline.weight(.semibold))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 11)
                            .background(PhoneProofTheme.secondaryContainer, in: RoundedRectangle(cornerRadius: 12))
                            .foregroundStyle(PhoneProofTheme.secondary)
                    }
                } else {
                    Button {
                        viewModel.completeSession(bundleId: bundle.id)
                    } label: {
                        Text("Mark Completed")
                            .font(.subheadline.weight(.semibold))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 11)
                            .background(PhoneProofTheme.passBg, in: RoundedRectangle(cornerRadius: 12))
                            .foregroundStyle(PhoneProofTheme.pass)
                    }
                }

                Button(role: .destructive) {
                    confirmDelete = true
                } label: {
                    Text("Delete")
                        .font(.subheadline.weight(.semibold))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 11)
                        .background(PhoneProofTheme.failBg, in: RoundedRectangle(cornerRadius: 12))
                        .foregroundStyle(PhoneProofTheme.fail)
                }
            }
        }
    }

    private func actionButtonLabel(title: String, icon: String, primary: Bool) -> some View {
        HStack {
            Image(systemName: icon)
            Text(title)
                .fontWeight(.semibold)
            Spacer()
            Image(systemName: "chevron.right")
                .font(.caption.weight(.bold))
        }
        .padding(13)
        .foregroundStyle(primary ? PhoneProofTheme.onPrimary : PhoneProofTheme.textPrimary)
        .background(
            primary ? PhoneProofTheme.primary : PhoneProofTheme.surfaceElevated,
            in: RoundedRectangle(cornerRadius: 12, style: .continuous)
        )
    }

    private func reportSummaryCard(_ bundle: InspectionBundle, report: ReportMetadata) -> some View {
        CardContainer {
            VStack(alignment: .leading, spacing: 6) {
                Text("Latest Report")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(PhoneProofTheme.textPrimary)
                Text("Verification ID: \(report.verificationId)")
                    .font(.caption.monospaced())
                    .foregroundStyle(PhoneProofTheme.primary)
                Text("Signature: \(report.signatureAlgorithm) (\(report.signedLocally ? "Local Keychain P-256" : "Unsigned"))")
                    .font(.caption)
                    .foregroundStyle(PhoneProofTheme.textSecondary)
                Text("SHA-256: \(String(report.payloadSha256.prefix(32)))…")
                    .font(.caption2.monospaced())
                    .foregroundStyle(PhoneProofTheme.textMuted)
                if let url = viewModel.reportFileURL(for: bundle) {
                    HStack(spacing: 10) {
                        Button("Preview PDF") {
                            previewItem = PreviewPDFItem(url: url)
                        }
                        .buttonStyle(.borderedProminent)
                        ShareLink("Share PDF", item: url)
                            .buttonStyle(.bordered)
                    }
                    .padding(.top, 4)
                }
            }
        }
    }

    private func auditCard(_ bundle: InspectionBundle) -> some View {
        CardContainer {
            VStack(alignment: .leading, spacing: 8) {
                Text("Audit Trail")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(PhoneProofTheme.textPrimary)
                ForEach(bundle.auditEvents.sorted { $0.timestampEpochMs > $1.timestampEpochMs }.prefix(15)) { event in
                    VStack(alignment: .leading, spacing: 2) {
                        Text("\(event.eventType)  •  \(DateDisplay.string(fromEpochMs: event.timestampEpochMs))")
                            .font(.caption2.weight(.semibold))
                            .foregroundStyle(PhoneProofTheme.textSecondary)
                        Text(event.summary)
                            .font(.caption2)
                            .foregroundStyle(PhoneProofTheme.textMuted)
                    }
                }
            }
        }
    }
}
