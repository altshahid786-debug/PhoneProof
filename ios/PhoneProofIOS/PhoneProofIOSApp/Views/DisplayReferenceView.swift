import SwiftUI

struct DisplayReferenceView: View {
    @Environment(\.dismiss) private var dismiss
    @State private var patternIndex = 0
    @State private var showControls = true

    private enum Pattern: String, CaseIterable {
        case black = "Black (Backlight Bleed)"
        case white = "White (Dead Pixels / Tint)"
        case red = "Red Sub-Pixel"
        case green = "Green Sub-Pixel"
        case blue = "Blue Sub-Pixel"
        case grey50 = "50% Grey (Uniformity / Burn-In)"
        case gradient = "Greyscale Gradient (Banding)"
        case grid = "Alignment Grid"
    }

    private var currentPattern: Pattern {
        Pattern.allCases[patternIndex]
    }

    var body: some View {
        ZStack {
            patternCanvas(currentPattern)
                .ignoresSafeArea()
                .contentShape(Rectangle())
                .onTapGesture {
                    patternIndex = (patternIndex + 1) % Pattern.allCases.count
                }

            VStack {
                HStack(spacing: 8) {
                    Image(systemName: "info.circle.fill")
                    Text("Controller Visual Reference Only — does not draw on target device")
                        .font(.caption2.weight(.semibold))
                }
                .foregroundStyle(.white)
                .padding(.horizontal, 12)
                .padding(.vertical, 6)
                .background(.black.opacity(0.68), in: Capsule())
                .padding(.top, 12)

                Spacer()

                if showControls {
                    VStack(spacing: 10) {
                        Text("\(patternIndex + 1)/\(Pattern.allCases.count): \(currentPattern.rawValue)")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.white)

                        HStack(spacing: 12) {
                            Button {
                                patternIndex = (patternIndex - 1 + Pattern.allCases.count) % Pattern.allCases.count
                            } label: {
                                Label("Prev", systemImage: "chevron.left")
                                    .font(.caption.weight(.semibold))
                            }
                            .buttonStyle(.bordered)
                            .tint(.white)

                            Button {
                                patternIndex = (patternIndex + 1) % Pattern.allCases.count
                            } label: {
                                Label("Next", systemImage: "chevron.right")
                                    .font(.caption.weight(.semibold))
                            }
                            .buttonStyle(.borderedProminent)
                            .tint(PhoneProofTheme.primary)

                            Button {
                                dismiss()
                            } label: {
                                Text("Close")
                                    .font(.caption.weight(.semibold))
                            }
                            .buttonStyle(.bordered)
                            .tint(.white)
                        }

                        Text("Tap anywhere on the pattern to cycle")
                            .font(.caption2)
                            .foregroundStyle(.white.opacity(0.75))
                    }
                    .padding(14)
                    .background(.black.opacity(0.68), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                    .padding(.bottom, 24)
                }
            }
            .padding(.horizontal, 16)
        }
        .toolbar(.hidden, for: .navigationBar)
        .statusBarHidden(true)
        .onLongPressGesture {
            showControls.toggle()
        }
    }

    @ViewBuilder
    private func patternCanvas(_ pattern: Pattern) -> some View {
        switch pattern {
        case .black:
            Color.black
        case .white:
            Color.white
        case .red:
            Color(red: 1, green: 0, blue: 0)
        case .green:
            Color(red: 0, green: 1, blue: 0)
        case .blue:
            Color(red: 0, green: 0, blue: 1)
        case .grey50:
            Color(white: 0.5)
        case .gradient:
            LinearGradient(
                colors: [.black, .white],
                startPoint: .leading,
                endPoint: .trailing
            )
        case .grid:
            Canvas { context, size in
                context.fill(Path(CGRect(origin: .zero, size: size)), with: .color(.black))
                let step: CGFloat = 32
                var path = Path()
                var x: CGFloat = 0
                while x <= size.width {
                    path.move(to: CGPoint(x: x, y: 0))
                    path.addLine(to: CGPoint(x: x, y: size.height))
                    x += step
                }
                var y: CGFloat = 0
                while y <= size.height {
                    path.move(to: CGPoint(x: 0, y: y))
                    path.addLine(to: CGPoint(x: size.width, y: y))
                    y += step
                }
                context.stroke(path, with: .color(.white.opacity(0.4)), lineWidth: 1)
                let center = CGPoint(x: size.width / 2, y: size.height / 2)
                let radius = min(size.width, size.height) * 0.25
                context.stroke(
                    Path(ellipseIn: CGRect(x: center.x - radius, y: center.y - radius, width: radius * 2, height: radius * 2)),
                    with: .color(PhoneProofTheme.primary),
                    lineWidth: 2
                )
            }
        }
    }
}
