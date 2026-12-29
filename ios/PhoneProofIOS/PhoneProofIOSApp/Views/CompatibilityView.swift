import SwiftUI

struct CompatibilityView: View {
    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                CardContainer {
                    VStack(alignment: .leading, spacing: 6) {
                        Text("2×2 Controller / Target Matrix")
                            .font(.headline)
                            .foregroundStyle(PhoneProofTheme.textPrimary)
                        Text("Direct USB diagnostics are only enabled where the controller OS exposes a documented, supported API without undocumented protocols or companion apps.")
                            .font(.caption)
                            .foregroundStyle(PhoneProofTheme.textSecondary)
                    }
                }

                matrixRow(
                    pair: "Android → Android",
                    badge: "USB + ADB + MANUAL",
                    tint: PhoneProofTheme.pass,
                    detail: "USB Host descriptor read, owner-authorized read-only ADB shell (allowlisted), battery health parsing, sensors, connectivity, and guided manual checks."
                )

                matrixRow(
                    pair: "Android → iPhone",
                    badge: "USB DESC + MANUAL",
                    tint: PhoneProofTheme.warning,
                    detail: "USB descriptor detection (Apple VID 0x05AC) works over USB Host. Automated iOS telemetry/battery health requires undocumented lockdownd/usbmuxd and is intentionally NOT implemented."
                )

                matrixRow(
                    pair: "iPhone → Android (This App)",
                    badge: "MANUAL ONLY",
                    tint: PhoneProofTheme.info,
                    detail: "No generic USB Host API on iPhone. All USB/ADB checks start as UNAVAILABLE. Full 29-test catalog, visual/audio references, signed PDF, and v1.0.0 JSON export work offline."
                )

                matrixRow(
                    pair: "iPhone → iPhone (This App)",
                    badge: "MANUAL ONLY",
                    tint: PhoneProofTheme.info,
                    detail: "No generic USB Host API on iPhone and no undocumented Apple protocols. Guided manual checks, physical/functional checklist, signed PDF, and v1.0.0 JSON export work offline."
                )

                CardContainer {
                    VStack(alignment: .leading, spacing: 6) {
                        Text("Why Apple Frameworks Exclude Generic USB/ADB")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(PhoneProofTheme.textPrimary)
                        Text("• ExternalAccessory requires MFi-certified hardware with an Apple authentication chip.\n• USBDriverKit is restricted to M-series USB-C iPadOS/macOS with Apple-approved VID entitlements (not iPhone).\n• Undocumented protocols (lockdownd, usbmuxd, libimobiledevice), private APIs, and jailbreaks are forbidden by PhoneProof.")
                            .font(.caption)
                            .foregroundStyle(PhoneProofTheme.textSecondary)
                    }
                }

                CardContainer {
                    VStack(alignment: .leading, spacing: 6) {
                        Text("Battery Health Honesty")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(PhoneProofTheme.textPrimary)
                        Text("PhoneProof iOS never fabricates battery health percentages or cycle counts. Automated target battery health is UNAVAILABLE from an iPhone controller; technicians may record visual observations only if the owner opens Settings > Battery > Battery Health on the inspected device.")
                            .font(.caption)
                            .foregroundStyle(PhoneProofTheme.textSecondary)
                    }
                }
            }
            .padding(16)
        }
        .background(PhoneProofTheme.canvas)
        .navigationTitle("Compatibility Matrix")
        .navigationBarTitleDisplayMode(.inline)
    }

    private func matrixRow(pair: String, badge: String, tint: Color, detail: String) -> some View {
        CardContainer {
            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Text(pair)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(PhoneProofTheme.textPrimary)
                    Spacer()
                    Text(badge)
                        .font(.caption2.weight(.bold))
                        .foregroundStyle(tint)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 3)
                        .background(tint.opacity(0.15), in: Capsule())
                }
                Text(detail)
                    .font(.caption)
                    .foregroundStyle(PhoneProofTheme.textSecondary)
            }
        }
    }
}
