import SwiftUI
import PhoneProofCore

struct DashboardView: View {
    @EnvironmentObject private var viewModel: AppViewModel
    @State private var showNewInspection = false
    @State private var createdBundleId: String?

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    // Honest platform limitation banner
                    CardContainer {
                        HStack(alignment: .top, spacing: 12) {
                            Image(systemName: "info.circle.fill")
                                .font(.title3)
                                .foregroundStyle(PhoneProofTheme.warning)
                            VStack(alignment: .leading, spacing: 4) {
                                Text("Guided Manual Mode (iPhone Controller)")
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(PhoneProofTheme.textPrimary)
                                Text("iPhone gives third-party apps no generic USB Host API. Direct USB/ADB inspection and automated battery health queries are marked UNAVAILABLE without undocumented Apple protocols.")
                                    .font(.caption)
                                    .foregroundStyle(PhoneProofTheme.textSecondary)
                            }
                        }
                    }

                    // Live statistics
                    LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 12) {
                        statCard(title: "Inspections", value: "\(viewModel.totalSessions)", icon: "checklist", tint: PhoneProofTheme.primary)
                        statCard(title: "Active", value: "\(viewModel.activeSessions)", icon: "clock.arrow.circlepath", tint: PhoneProofTheme.secondary)
                        statCard(title: "Failed Checks", value: "\(viewModel.failedTestsCount)", icon: "exclamationmark.triangle.fill", tint: PhoneProofTheme.fail)
                        statCard(title: "Reports", value: "\(viewModel.reportsCount)", icon: "doc.richtext", tint: PhoneProofTheme.pass)
                    }

                    // Primary actions
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Actions")
                            .font(.headline)
                            .foregroundStyle(PhoneProofTheme.textPrimary)

                        Button {
                            showNewInspection = true
                        } label: {
                            HStack {
                                Image(systemName: "plus.circle.fill")
                                Text("New Guided Inspection")
                                    .fontWeight(.semibold)
                                Spacer()
                                Image(systemName: "chevron.right")
                                    .font(.caption.weight(.bold))
                            }
                            .padding(14)
                            .foregroundStyle(PhoneProofTheme.onPrimary)
                            .background(PhoneProofTheme.primary, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                        }

                        LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                            NavigationLink {
                                DisplayReferenceView()
                            } label: {
                                toolTile(title: "Display Ref", subtitle: "8 controller patterns", icon: "rectangle.inset.filled")
                            }

                            NavigationLink {
                                AudioReferenceView()
                            } label: {
                                toolTile(title: "Audio Ref", subtitle: "Stereo / L / R tones", icon: "waveform")
                            }

                            NavigationLink {
                                CompatibilityView()
                            } label: {
                                toolTile(title: "Compatibility", subtitle: "2×2 platform matrix", icon: "tablecells")
                            }

                            NavigationLink {
                                SettingsView()
                            } label: {
                                toolTile(title: "Settings", subtitle: "Shop & consent rules", icon: "gearshape")
                            }
                        }
                    }

                    // Recent inspections
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Recent Inspections")
                            .font(.headline)
                            .foregroundStyle(PhoneProofTheme.textPrimary)

                        if viewModel.bundles.isEmpty {
                            CardContainer {
                                VStack(alignment: .leading, spacing: 6) {
                                    Text("No inspections recorded yet")
                                        .font(.subheadline.weight(.medium))
                                        .foregroundStyle(PhoneProofTheme.textPrimary)
                                    Text("Start a guided manual session with owner consent. Works completely offline.")
                                        .font(.caption)
                                        .foregroundStyle(PhoneProofTheme.textSecondary)
                                }
                            }
                        } else {
                            ForEach(viewModel.bundles.prefix(8)) { bundle in
                                NavigationLink {
                                    InspectionDetailView(bundleId: bundle.id)
                                } label: {
                                    sessionRow(bundle)
                                }
                            }
                        }
                    }

                    // Recent reports
                    if !viewModel.recentReports.isEmpty {
                        VStack(alignment: .leading, spacing: 10) {
                            Text("Recent Reports")
                                .font(.headline)
                                .foregroundStyle(PhoneProofTheme.textPrimary)

                            ForEach(viewModel.recentReports) { bundle in
                                if let report = bundle.report {
                                    NavigationLink {
                                        InspectionDetailView(bundleId: bundle.id)
                                    } label: {
                                        CardContainer {
                                            HStack {
                                                VStack(alignment: .leading, spacing: 4) {
                                                    Text(report.verificationId)
                                                        .font(.subheadline.monospaced().weight(.semibold))
                                                        .foregroundStyle(PhoneProofTheme.primary)
                                                    Text(bundle.inspection.deviceLabel)
                                                        .font(.caption)
                                                        .foregroundStyle(PhoneProofTheme.textSecondary)
                                                }
                                                Spacer()
                                                Text(report.signedLocally ? "SIGNED" : "UNSIGNED")
                                                    .font(.caption2.weight(.semibold))
                                                    .foregroundStyle(report.signedLocally ? PhoneProofTheme.pass : PhoneProofTheme.warning)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                .padding(16)
            }
            .background(PhoneProofTheme.canvas)
            .navigationTitle("PhoneProof")
            .sheet(isPresented: $showNewInspection) {
                NewInspectionView { newId in
                    showNewInspection = false
                    createdBundleId = newId
                }
                .environmentObject(viewModel)
            }
            .navigationDestination(item: $createdBundleId) { bundleId in
                InspectionDetailView(bundleId: bundleId)
            }
            .alert(item: $viewModel.activeAlert) { alert in
                Alert(title: Text(alert.title), message: Text(alert.message), dismissButton: .default(Text("OK")))
            }
        }
    }

    private func statCard(title: String, value: String, icon: String, tint: Color) -> some View {
        CardContainer {
            HStack {
                VStack(alignment: .leading, spacing: 4) {
                    Text(value)
                        .font(.title2.weight(.bold))
                        .foregroundStyle(PhoneProofTheme.textPrimary)
                    Text(title)
                        .font(.caption)
                        .foregroundStyle(PhoneProofTheme.textSecondary)
                }
                Spacer()
                Image(systemName: icon)
                    .foregroundStyle(tint)
            }
        }
    }

    private func toolTile(title: String, subtitle: String, icon: String) -> some View {
        CardContainer {
            VStack(alignment: .leading, spacing: 6) {
                Image(systemName: icon)
                    .foregroundStyle(PhoneProofTheme.primary)
                Text(title)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(PhoneProofTheme.textPrimary)
                Text(subtitle)
                    .font(.caption2)
                    .foregroundStyle(PhoneProofTheme.textMuted)
            }
        }
    }

    private func sessionRow(_ bundle: InspectionBundle) -> some View {
        let pass = bundle.results.filter { $0.status == .pass }.count
        let fail = bundle.results.filter { $0.status == .fail }.count
        let unavail = bundle.results.filter { $0.status == .unavailable }.count

        return CardContainer {
            HStack(alignment: .center) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(bundle.inspection.deviceLabel)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(PhoneProofTheme.textPrimary)
                    Text("\(bundle.target.platform.displayName)  •  \(bundle.inspection.status.displayLabel)")
                        .font(.caption)
                        .foregroundStyle(PhoneProofTheme.textSecondary)
                    Text("Pass \(pass)  •  Fail \(fail)  •  Unavailable \(unavail)")
                        .font(.caption2)
                        .foregroundStyle(PhoneProofTheme.textMuted)
                }
                Spacer()
                Image(systemName: "chevron.right")
                    .font(.caption)
                    .foregroundStyle(PhoneProofTheme.textMuted)
            }
        }
    }
}
