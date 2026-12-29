// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "PhoneProofCore",
    platforms: [
        .iOS(.v17),
        .macOS(.v14)
    ],
    products: [
        .library(name: "PhoneProofCore", targets: ["PhoneProofCore"])
    ],
    targets: [
        .target(
            name: "PhoneProofCore",
            dependencies: []
        ),
        .testTarget(
            name: "PhoneProofCoreTests",
            dependencies: ["PhoneProofCore"]
        )
    ]
)
