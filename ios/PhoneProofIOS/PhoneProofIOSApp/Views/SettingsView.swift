import SwiftUI
import PhoneProofCore

struct SettingsView: View {
    @EnvironmentObject private var viewModel: AppViewModel
    @State private var draft = ShopSettings()
    @State private var savedBanner = false

    var body: some View {
        Form {
            Section("Shop Branding (Printed on PDF Reports)") {
                TextField("Shop name", text: $draft.shopName)
                TextField("Address", text: $draft.shopAddress)
                TextField("Phone", text: $draft.shopPhone)
                TextField("Default technician", text: $draft.defaultTechnicianName)
            }

            Section("Report Disclaimer") {
                TextField("Disclaimer text", text: $draft.reportDisclaimer, axis: .vertical)
                    .lineLimit(3...6)
            }

            Section("Consent & Privacy") {
                Toggle("Require owner consent before starting session", isOn: $draft.requireConsentBeforeSession)
            }

            Section {
                Button("Save Settings") {
                    viewModel.saveSettings(draft)
                    savedBanner = true
                }
                .fontWeight(.semibold)
                .foregroundStyle(PhoneProofTheme.primary)

                if savedBanner {
                    Text("Settings saved locally (offline).")
                        .font(.caption)
                        .foregroundStyle(PhoneProofTheme.pass)
                }
            }

            Section("About PhoneProof iOS") {
                LabeledContent("App Version", value: PhoneProofSchema.appVersion)
                LabeledContent("Shared Contract", value: "v\(PhoneProofSchema.version)")
                LabeledContent("Test Catalog", value: "29 tests / 10 categories")
                LabeledContent("Network Access", value: "None (Offline-First)")
                LabeledContent("External Dependencies", value: "Zero (Apple SDKs only)")
                Text("Uses native SwiftUI, Foundation, CryptoKit, Security (Keychain), CoreImage, UIKit PDF rendering, PDFKit, and AVFoundation. Compatible with PhoneProof Android v1.0.0 JSON exports.")
                    .font(.caption)
                    .foregroundStyle(PhoneProofTheme.textMuted)
            }
        }
        .scrollContentBackground(.hidden)
        .background(PhoneProofTheme.canvas)
        .navigationTitle("Settings & About")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear {
            draft = viewModel.settings
        }
        .onChange(of: draft) { _, _ in
            savedBanner = false
        }
    }
}
