import SwiftUI
import PhoneProofCore

struct NewInspectionView: View {
    @EnvironmentObject private var viewModel: AppViewModel
    @Environment(\.dismiss) private var dismiss

    let onCreated: (String) -> Void

    @State private var targetPlatform: TargetPlatform = .ios
    @State private var deviceLabel = ""
    @State private var technicianName = ""
    @State private var notes = ""
    @State private var consentGranted = false

    var body: some View {
        NavigationStack {
            Form {
                Section("Inspected Device") {
                    Picker("Target Platform", selection: $targetPlatform) {
                        Text("iPhone (iOS)").tag(TargetPlatform.ios)
                        Text("Android").tag(TargetPlatform.android)
                    }
                    TextField("Device label (e.g., iPhone 14 Pro Black)", text: $deviceLabel)
                    TextField("Technician name", text: $technicianName)
                    TextField("Intake notes (optional)", text: $notes, axis: .vertical)
                        .lineLimit(2...4)
                }

                Section("Platform Capabilities") {
                    let adapter = GuidedManualAdapter(targetPlatform: targetPlatform)
                    Label("USB Descriptor Read: UNAVAILABLE", systemImage: "xmark.circle")
                        .foregroundStyle(PhoneProofTheme.muted)
                    Label("ADB Read-Only Shell: UNAVAILABLE", systemImage: "xmark.circle")
                        .foregroundStyle(PhoneProofTheme.muted)
                    Label("Guided Manual Checks: AVAILABLE", systemImage: "checkmark.circle.fill")
                        .foregroundStyle(PhoneProofTheme.pass)
                    Text(adapter.limitationExplanation)
                        .font(.caption)
                        .foregroundStyle(PhoneProofTheme.textSecondary)
                }

                Section("Customer Consent & Privacy") {
                    Toggle("Owner approved this inspection", isOn: $consentGranted)
                    Text("No companion app is installed on the inspected device, no personal files are read, and no undocumented Apple protocols are used. Avoid recording IMEI or sensitive customer data unless strictly authorized.")
                        .font(.caption)
                        .foregroundStyle(PhoneProofTheme.textMuted)
                }
            }
            .scrollContentBackground(.hidden)
            .background(PhoneProofTheme.canvas)
            .navigationTitle("New Inspection")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Start") {
                        if let created = viewModel.createSession(
                            targetPlatform: targetPlatform,
                            deviceLabel: deviceLabel,
                            technicianName: technicianName,
                            notes: notes,
                            consentGranted: consentGranted
                        ) {
                            onCreated(created.id)
                        }
                    }
                    .fontWeight(.semibold)
                }
            }
            .onAppear {
                if technicianName.isEmpty {
                    technicianName = viewModel.settings.defaultTechnicianName
                }
            }
        }
    }
}
