import Foundation

/// Encodes and decodes cross-platform `InspectionBundle` JSON matching
/// `docs/contracts/v1.0.0/inspection-schema.json`.
public enum InspectionBundleCodec {
    public enum CodecError: Error, LocalizedError {
        case unsupportedSchemaVersion(String)

        public var errorDescription: String? {
            switch self {
            case .unsupportedSchemaVersion(let v):
                return "Unsupported PhoneProof contract schemaVersion: \(v). Expected \(PhoneProofSchema.version)."
            }
        }
    }

    public static func encode(_ bundle: InspectionBundle) throws -> Data {
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
        return try encoder.encode(bundle)
    }

    public static func decode(_ data: Data) throws -> InspectionBundle {
        let decoder = JSONDecoder()
        let bundle = try decoder.decode(InspectionBundle.self, from: data)
        guard bundle.schemaVersion.hasPrefix("1.") else {
            throw CodecError.unsupportedSchemaVersion(bundle.schemaVersion)
        }
        return bundle
    }
}
