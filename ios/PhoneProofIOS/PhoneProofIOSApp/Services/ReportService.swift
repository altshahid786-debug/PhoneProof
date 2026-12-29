import Foundation
import UIKit
import CoreImage
import CoreImage.CIFilterBuiltins
import CryptoKit
import Security
import PhoneProofCore

/// Offline PDF generation, ISO/IEC 18004 QR verification code rendering, and Keychain-backed
/// ECDSA P-256 report signing using 100% native Apple frameworks (zero third-party dependencies).
enum ReportService {
    struct GeneratedReport {
        let metadata: ReportMetadata
        let pdfURL: URL
        let qrPayload: String
        let keyFingerprint: String
    }

    private static let keychainService = "com.phoneproof.ios.report-signer"
    private static let keychainAccount = "ecdsa-p256-v1"
    private static let pageWidth: CGFloat = 595   // A4 width at 72 dpi
    private static let pageHeight: CGFloat = 842  // A4 height at 72 dpi
    private static let margin: CGFloat = 36

    static func reportsDirectory() -> URL {
        let fm = FileManager.default
        let appSupport = fm.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
            ?? fm.temporaryDirectory
        let dir = appSupport
            .appendingPathComponent("PhoneProofIOS", isDirectory: true)
            .appendingPathComponent("reports", isDirectory: true)
        try? fm.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    static func exportsDirectory() -> URL {
        let fm = FileManager.default
        let appSupport = fm.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
            ?? fm.temporaryDirectory
        let dir = appSupport
            .appendingPathComponent("PhoneProofIOS", isDirectory: true)
            .appendingPathComponent("exports", isDirectory: true)
        try? fm.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    static func buildVerificationPayload(verificationId: String, sha256Hex: String) -> String {
        let shortHash = sha256Hex.count >= 16 ? String(sha256Hex.prefix(16)) : sha256Hex
        return "PHONEPROOF:V1:\(verificationId):\(shortHash)"
    }

    static func generateSignedReport(bundle: InspectionBundle, settings: ShopSettings) throws -> GeneratedReport {
        let now = Date.epochMillisecondsNow
        let reportId = UUID().uuidString.lowercased()
        let prefix = String(bundle.inspection.id.prefix(8)).uppercased()
        let suffix = String(now % 1_000_000, radix: 36, uppercase: true)
        let verificationId = "PP-\(prefix)-\(suffix)"

        let canonicalString = canonicalDigestSource(bundle: bundle, verificationId: verificationId, createdAtEpochMs: now)
        let canonicalData = Data(canonicalString.utf8)
        let canonicalSha256 = sha256Hex(canonicalData)

        var signedLocally = false
        var signatureAlgorithm = "NONE"
        var signatureBase64: String? = nil
        var keyFingerprint = "Unavailable"

        if let signingKey = loadOrCreateSigningKey(),
           let signature = try? signingKey.signature(for: canonicalData) {
            signedLocally = true
            signatureAlgorithm = "ECDSA_P256_SHA256"
            signatureBase64 = signature.derRepresentation.base64EncodedString()
            let pubHash = sha256Hex(signingKey.publicKey.derRepresentation)
            keyFingerprint = String(pubHash.prefix(24)).uppercased()
        }

        let qrPayload = buildVerificationPayload(verificationId: verificationId, sha256Hex: canonicalSha256)
        let qrImage = renderQRCode(payload: qrPayload, targetSize: 132)

        let metadata = ReportMetadata(
            reportId: reportId,
            verificationId: verificationId,
            payloadSha256: canonicalSha256,
            signatureAlgorithm: signatureAlgorithm,
            signatureBase64: signatureBase64,
            signedLocally: signedLocally,
            limitationsDisclaimer: settings.reportDisclaimer,
            createdAtEpochMs: now
        )

        let pdfData = renderPDF(
            bundle: bundle,
            settings: settings,
            metadata: metadata,
            qrPayload: qrPayload,
            qrImage: qrImage,
            keyFingerprint: keyFingerprint
        )

        let fileURL = reportsDirectory().appendingPathComponent("PhoneProof-\(verificationId).pdf")
        try pdfData.write(to: fileURL, options: [.atomic])

        return GeneratedReport(
            metadata: metadata,
            pdfURL: fileURL,
            qrPayload: qrPayload,
            keyFingerprint: keyFingerprint
        )
    }

    static func sha256Hex(_ data: Data) -> String {
        SHA256.hash(data: data).map { String(format: "%02x", $0) }.joined()
    }

    private static func canonicalDigestSource(
        bundle: InspectionBundle,
        verificationId: String,
        createdAtEpochMs: Int64
    ) -> String {
        var lines: [String] = [
            "PHONEPROOF_REPORT_V1",
            "VERIFICATION_ID=\(verificationId)",
            "SESSION_ID=\(bundle.inspection.id)",
            "CREATED_AT=\(createdAtEpochMs)",
            "CONTROLLER=IOS",
            "TARGET=\(bundle.target.platform.rawValue)",
            "TRANSPORT=\(bundle.target.transportMode.rawValue)",
            "CONSENT=\(bundle.inspection.consentGranted)"
        ]
        for r in bundle.results.sorted(by: { $0.testId < $1.testId }) {
            lines.append("\(r.testId)|\(r.status.rawValue)|\(r.testMethod.rawValue)|\(r.actualValue)")
        }
        return lines.joined(separator: "\n")
    }

    private static func renderQRCode(payload: String, targetSize: CGFloat) -> UIImage? {
        let filter = CIFilter.qrCodeGenerator()
        filter.message = Data(payload.utf8)
        filter.correctionLevel = "M"
        guard let outputImage = filter.outputImage else { return nil }
        let scaleX = targetSize / outputImage.extent.size.width
        let scaleY = targetSize / outputImage.extent.size.height
        let scaled = outputImage.transformed(by: CGAffineTransform(scaleX: scaleX, y: scaleY))
        let context = CIContext()
        guard let cgImage = context.createCGImage(scaled, from: scaled.extent) else { return nil }
        return UIImage(cgImage: cgImage)
    }

    private static func loadOrCreateSigningKey() -> P256.Signing.PrivateKey? {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: keychainService,
            kSecAttrAccount as String: keychainAccount,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne
        ]
        var result: AnyObject?
        let status = SecItemCopyMatching(query as CFDictionary, &result)
        if status == errSecSuccess,
           let raw = result as? Data,
           let existing = try? P256.Signing.PrivateKey(rawRepresentation: raw) {
            return existing
        }

        let newKey = P256.Signing.PrivateKey()
        let addQuery: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: keychainService,
            kSecAttrAccount as String: keychainAccount,
            kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
            kSecValueData as String: newKey.rawRepresentation
        ]
        SecItemDelete(query as CFDictionary)
        let addStatus = SecItemAdd(addQuery as CFDictionary, nil)
        return addStatus == errSecSuccess ? newKey : nil
    }

    private static func renderPDF(
        bundle: InspectionBundle,
        settings: ShopSettings,
        metadata: ReportMetadata,
        qrPayload: String,
        qrImage: UIImage?,
        keyFingerprint: String
    ) -> Data {
        let pageRect = CGRect(x: 0, y: 0, width: pageWidth, height: pageHeight)
        let contentWidth = pageWidth - (margin * 2)
        let renderer = UIGraphicsPDFRenderer(bounds: pageRect)

        return renderer.pdfData { ctx in
            var pageNumber = 1
            ctx.beginPage()
            let cg = ctx.cgContext

            // Header banner
            cg.setFillColor(UIColor(red: 15/255, green: 23/255, blue: 42/255, alpha: 1).cgColor)
            cg.fill(CGRect(x: 0, y: 0, width: pageWidth, height: 88))

            drawText("PhoneProof", at: CGPoint(x: margin, y: 22), font: .boldSystemFont(ofSize: 20),
                     color: UIColor(red: 45/255, green: 212/255, blue: 191/255, alpha: 1))
            drawText(settings.shopName, at: CGPoint(x: margin, y: 48), font: .systemFont(ofSize: 11), color: .white)
            let contact = [settings.shopAddress, settings.shopPhone].filter { !$0.isEmpty }.joined(separator: "  ")
            if !contact.isEmpty {
                drawText(String(contact.prefix(75)), at: CGPoint(x: margin, y: 64), font: .systemFont(ofSize: 9),
                         color: UIColor(white: 0.85, alpha: 1))
            }

            let rightStyle = NSMutableParagraphStyle()
            rightStyle.alignment = .right
            let rightRect = CGRect(x: pageWidth - margin - 220, y: 24, width: 220, height: 50)
            let rightText = "INSPECTION REPORT (iOS)\nID: \(metadata.verificationId)\n\(DateDisplay.string(fromEpochMs: metadata.createdAtEpochMs))"
            rightText.draw(in: rightRect, withAttributes: [
                .font: UIFont.systemFont(ofSize: 9),
                .foregroundColor: UIColor(red: 148/255, green: 163/255, blue: 184/255, alpha: 1),
                .paragraphStyle: rightStyle
            ])

            var y: CGFloat = 108

            // Session summary box
            let summaryRect = CGRect(x: margin, y: y, width: contentWidth, height: 82)
            let summaryPath = UIBezierPath(roundedRect: summaryRect, cornerRadius: 8)
            UIColor(red: 241/255, green: 245/255, blue: 249/255, alpha: 1).setFill()
            summaryPath.fill()

            let darkText = UIColor(red: 15/255, green: 23/255, blue: 42/255, alpha: 1)
            let slateText = UIColor(red: 51/255, green: 65/255, blue: 85/255, alpha: 1)
            drawText("Device: \(String(bundle.inspection.deviceLabel.prefix(56)))",
                     at: CGPoint(x: margin + 12, y: y + 10), font: .boldSystemFont(ofSize: 13), color: darkText)
            drawText("Session UUID: \(bundle.inspection.id)",
                     at: CGPoint(x: margin + 12, y: y + 29), font: .systemFont(ofSize: 9), color: slateText)
            drawText("Target: \(bundle.target.platform.displayName)  •  Mode: Guided Manual  •  Consent: \(bundle.inspection.consentGranted ? "Recorded" : "Not Recorded")",
                     at: CGPoint(x: margin + 12, y: y + 45), font: .systemFont(ofSize: 9), color: slateText)
            drawText("Technician: \(bundle.inspection.technicianName)  •  Status: \(bundle.inspection.status.displayLabel)",
                     at: CGPoint(x: margin + 12, y: y + 61), font: .systemFont(ofSize: 9), color: slateText)
            y += 98

            // Count badges
            let pass = bundle.results.filter { $0.status == .pass }.count
            let warn = bundle.results.filter { $0.status == .warning }.count
            let fail = bundle.results.filter { $0.status == .fail }.count
            let unavail = bundle.results.filter { $0.status == .unavailable }.count
            let pending = bundle.results.filter { $0.status == .notTested }.count
            drawText("Summary:  PASS \(pass)   •   WARNING \(warn)   •   FAIL \(fail)   •   UNAVAILABLE \(unavail)   •   NOT TESTED \(pending)",
                     at: CGPoint(x: margin, y: y), font: .boldSystemFont(ofSize: 10), color: darkText)
            y += 22

            // Explicit iOS limitation callout
            let noteRect = CGRect(x: margin, y: y, width: contentWidth, height: 40)
            UIColor(red: 254/255, green: 243/255, blue: 199/255, alpha: 1).setFill()
            UIBezierPath(roundedRect: noteRect, cornerRadius: 6).fill()
            let noteText = "Platform Notice: iOS (iPhone) provides no generic USB Host API to third-party apps. Automated USB/ADB diagnostics and target battery health queries are marked UNAVAILABLE without undocumented protocols."
            noteText.draw(in: noteRect.insetBy(dx: 10, dy: 6), withAttributes: [
                .font: UIFont.systemFont(ofSize: 8.5),
                .foregroundColor: UIColor(red: 120/255, green: 53/255, blue: 15/255, alpha: 1)
            ])
            y += 54

            // Diagnostic results table header
            drawText("Diagnostic Checklist (\(bundle.results.count) canonical v1.0.0 tests)",
                     at: CGPoint(x: margin, y: y), font: .boldSystemFont(ofSize: 11), color: darkText)
            y += 18

            func drawFooter() {
                let footer = "PhoneProof v\(PhoneProofSchema.appVersion)  •  Contract v\(PhoneProofSchema.version)  •  Page \(pageNumber)"
                drawText(footer, at: CGPoint(x: margin, y: pageHeight - 26),
                         font: .systemFont(ofSize: 8), color: .gray)
            }

            func ensureSpace(_ needed: CGFloat) {
                if y + needed > pageHeight - 44 {
                    drawFooter()
                    ctx.beginPage()
                    pageNumber += 1
                    y = margin
                }
            }

            for result in bundle.results {
                let detail = [result.actualValue, result.technicianNotes, result.errorInfo]
                    .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
                    .first { !$0.isEmpty } ?? ""
                let rowHeight: CGFloat = detail.isEmpty ? 22 : 34
                ensureSpace(rowHeight + 4)

                cg.setStrokeColor(UIColor(white: 0.88, alpha: 1).cgColor)
                cg.setLineWidth(0.5)
                cg.move(to: CGPoint(x: margin, y: y + rowHeight))
                cg.addLine(to: CGPoint(x: pageWidth - margin, y: y + rowHeight))
                cg.strokePath()

                drawText(result.category.rawValue, at: CGPoint(x: margin, y: y + 4),
                         font: .boldSystemFont(ofSize: 7.5), color: .gray)
                drawText(String(result.testName.prefix(46)), at: CGPoint(x: margin + 72, y: y + 3),
                         font: .systemFont(ofSize: 9), color: darkText)

                let statusColor: UIColor = {
                    switch result.status {
                    case .pass: return UIColor(red: 22/255, green: 163/255, blue: 74/255, alpha: 1)
                    case .fail: return UIColor(red: 220/255, green: 38/255, blue: 38/255, alpha: 1)
                    case .warning: return UIColor(red: 217/255, green: 119/255, blue: 6/255, alpha: 1)
                    case .notTested: return UIColor(red: 2/255, green: 132/255, blue: 199/255, alpha: 1)
                    case .unavailable: return UIColor(red: 100/255, green: 116/255, blue: 139/255, alpha: 1)
                    }
                }()
                let statusRect = CGRect(x: pageWidth - margin - 102, y: y + 3, width: 102, height: 14)
                result.status.rawValue.draw(in: statusRect, withAttributes: [
                    .font: UIFont.boldSystemFont(ofSize: 8.5),
                    .foregroundColor: statusColor,
                    .paragraphStyle: rightStyle
                ])

                if !detail.isEmpty {
                    drawText(String(detail.prefix(88)), at: CGPoint(x: margin + 72, y: y + 17),
                             font: .systemFont(ofSize: 7.5), color: slateText)
                }
                y += rowHeight + 2
            }

            // Verification & Disclaimer block
            ensureSpace(130)
            y += 14
            let verifyRect = CGRect(x: margin, y: y, width: contentWidth, height: 106)
            UIColor(red: 241/255, green: 245/255, blue: 249/255, alpha: 1).setFill()
            UIBezierPath(roundedRect: verifyRect, cornerRadius: 8).fill()

            if let qrImage {
                qrImage.draw(in: CGRect(x: margin + 10, y: y + 11, width: 84, height: 84))
            }
            let tx = margin + 108
            let tw = contentWidth - 118
            drawText("Offline Integrity Verification", at: CGPoint(x: tx, y: y + 10),
                     font: .boldSystemFont(ofSize: 10), color: darkText)
            drawText("QR Payload: \(qrPayload)", at: CGPoint(x: tx, y: y + 26),
                     font: .monospacedSystemFont(ofSize: 7.5, weight: .regular), color: slateText)
            drawText("SHA-256: \(String(metadata.payloadSha256.prefix(32)))…", at: CGPoint(x: tx, y: y + 39),
                     font: .monospacedSystemFont(ofSize: 7.5, weight: .regular), color: slateText)
            drawText("Signature: \(metadata.signatureAlgorithm)  •  Key FP: \(keyFingerprint)",
                     at: CGPoint(x: tx, y: y + 52), font: .systemFont(ofSize: 8), color: slateText)
            settings.reportDisclaimer.draw(in: CGRect(x: tx, y: y + 66, width: tw, height: 34), withAttributes: [
                .font: UIFont.systemFont(ofSize: 7.2),
                .foregroundColor: UIColor(white: 0.35, alpha: 1)
            ])

            drawFooter()
        }
    }

    private static func drawText(_ text: String, at point: CGPoint, font: UIFont, color: UIColor) {
        text.draw(at: point, withAttributes: [.font: font, .foregroundColor: color])
    }
}
