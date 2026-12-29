import SwiftUI
import PhoneProofCore

/// Dark-first PhoneProof design tokens matching Android `app/src/main/res/values/colors.xml`.
enum PhoneProofTheme {
    static let canvas = Color(hex: 0x0B0F17)
    static let surface = Color(hex: 0x121826)
    static let surfaceElevated = Color(hex: 0x192234)
    static let borderSubtle = Color(hex: 0x25324A)
    static let borderStrong = Color(hex: 0x344666)

    static let primary = Color(hex: 0x2DD4BF)
    static let onPrimary = Color(hex: 0x042F2E)
    static let primaryContainer = Color(hex: 0x113C3B)

    static let secondary = Color(hex: 0x60A5FA)
    static let secondaryContainer = Color(hex: 0x172B47)

    static let textPrimary = Color(hex: 0xF1F5F9)
    static let textSecondary = Color(hex: 0xA3B1C6)
    static let textMuted = Color(hex: 0x74849C)

    static let pass = Color(hex: 0x22C55E)
    static let passBg = Color(hex: 0x0F2D1D)
    static let fail = Color(hex: 0xEF4444)
    static let failBg = Color(hex: 0x36161B)
    static let warning = Color(hex: 0xF59E0B)
    static let warningBg = Color(hex: 0x33240C)
    static let info = Color(hex: 0x38BDF8)
    static let infoBg = Color(hex: 0x11273A)
    static let muted = Color(hex: 0x94A3B8)
    static let mutedBg = Color(hex: 0x1E293B)

    static func color(for status: TestStatus) -> Color {
        switch status {
        case .pass: return pass
        case .fail: return fail
        case .warning: return warning
        case .notTested: return info
        case .unavailable: return muted
        }
    }

    static func backgroundColor(for status: TestStatus) -> Color {
        switch status {
        case .pass: return passBg
        case .fail: return failBg
        case .warning: return warningBg
        case .notTested: return infoBg
        case .unavailable: return mutedBg
        }
    }
}

extension Color {
    init(hex: UInt, opacity: Double = 1.0) {
        let r = Double((hex >> 16) & 0xFF) / 255.0
        let g = Double((hex >> 8) & 0xFF) / 255.0
        let b = Double(hex & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: opacity)
    }
}

struct StatusPill: View {
    let status: TestStatus

    var body: some View {
        Text(status.displayLabel.uppercased())
            .font(.caption2.weight(.semibold))
            .foregroundStyle(PhoneProofTheme.color(for: status))
            .padding(.horizontal, 8)
            .padding(.vertical, 4)
            .background(PhoneProofTheme.backgroundColor(for: status), in: Capsule())
            .overlay(
                Capsule()
                    .stroke(PhoneProofTheme.color(for: status).opacity(0.35), lineWidth: 1)
            )
    }
}

struct CardContainer<Content: View>: View {
    let content: Content

    init(@ViewBuilder content: () -> Content) {
        self.content = content()
    }

    var body: some View {
        content
            .padding(14)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(PhoneProofTheme.surface, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .stroke(PhoneProofTheme.borderSubtle, lineWidth: 1)
            )
    }
}

enum DateDisplay {
    private static let formatter: DateFormatter = {
        let df = DateFormatter()
        df.dateStyle = .medium
        df.timeStyle = .short
        return df
    }()

    static func string(fromEpochMs epochMs: Int64) -> String {
        formatter.string(from: Date(timeIntervalSince1970: Double(epochMs) / 1000.0))
    }
}
