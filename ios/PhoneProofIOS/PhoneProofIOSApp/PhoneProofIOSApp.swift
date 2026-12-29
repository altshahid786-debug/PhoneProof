import SwiftUI

@main
struct PhoneProofIOSApp: App {
    @StateObject private var viewModel = AppViewModel()

    var body: some Scene {
        WindowGroup {
            DashboardView()
                .environmentObject(viewModel)
                .preferredColorScheme(.dark)
                .tint(PhoneProofTheme.primary)
        }
    }
}
