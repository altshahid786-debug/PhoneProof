import SwiftUI
import AVFoundation
import os

struct AudioReferenceView: View {
    @StateObject private var player = AudioReferencePlayer()

    private let frequencies: [Double] = [250, 1000, 4000]

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                CardContainer {
                    HStack(alignment: .top, spacing: 10) {
                        Image(systemName: "info.circle.fill")
                            .foregroundStyle(PhoneProofTheme.warning)
                        VStack(alignment: .leading, spacing: 4) {
                            Text("Controller Audio Reference Only")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(PhoneProofTheme.textPrimary)
                            Text("Tones play from THIS controller iPhone, not from the inspected phone's speakers. Use this as a comparison reference while playing audio directly on the inspected device.")
                                .font(.caption)
                                .foregroundStyle(PhoneProofTheme.textSecondary)
                        }
                    }
                }

                CardContainer {
                    VStack(alignment: .leading, spacing: 12) {
                        Text("Frequency")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(PhoneProofTheme.textPrimary)
                        Picker("Frequency", selection: $player.frequencyHz) {
                            ForEach(frequencies, id: \.self) { hz in
                                Text("\(Int(hz)) Hz").tag(hz)
                            }
                        }
                        .pickerStyle(.segmented)

                        Text("Channel Routing")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(PhoneProofTheme.textPrimary)
                        Picker("Channel", selection: $player.channelMode) {
                            ForEach(AudioReferencePlayer.ChannelMode.allCases) { mode in
                                Text(mode.rawValue).tag(mode)
                            }
                        }
                        .pickerStyle(.segmented)
                    }
                }

                Button {
                    player.toggle()
                } label: {
                    HStack {
                        Image(systemName: player.isPlaying ? "stop.fill" : "play.fill")
                        Text(player.isPlaying ? "Stop Reference Tone" : "Play Reference Tone")
                            .fontWeight(.semibold)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(14)
                    .foregroundStyle(player.isPlaying ? .white : PhoneProofTheme.onPrimary)
                    .background(
                        player.isPlaying ? PhoneProofTheme.fail : PhoneProofTheme.primary,
                        in: RoundedRectangle(cornerRadius: 14, style: .continuous)
                    )
                }

                if let errorText = player.errorMessage {
                    Text(errorText)
                        .font(.caption)
                        .foregroundStyle(PhoneProofTheme.fail)
                }
            }
            .padding(16)
        }
        .background(PhoneProofTheme.canvas)
        .navigationTitle("Audio Reference")
        .navigationBarTitleDisplayMode(.inline)
        .onDisappear {
            player.stop()
        }
    }
}

@MainActor
final class AudioReferencePlayer: ObservableObject {
    enum ChannelMode: String, CaseIterable, Identifiable {
        case stereo = "Stereo"
        case left = "Left"
        case right = "Right"

        var id: String { rawValue }
    }

    private struct RenderState {
        var phase: Double = 0
        var frequencyHz: Double = 1000
        var channelMode: ChannelMode = .stereo
    }

    @Published var frequencyHz: Double = 1000 {
        didSet { syncState() }
    }
    @Published var channelMode: ChannelMode = .stereo {
        didSet { syncState() }
    }
    @Published private(set) var isPlaying = false
    @Published private(set) var errorMessage: String?

    private let stateLock = OSAllocatedUnfairLock(initialState: RenderState())
    private var engine: AVAudioEngine?
    private var sourceNode: AVAudioSourceNode?

    func toggle() {
        isPlaying ? stop() : start()
    }

    func start() {
        stop()
        errorMessage = nil
        syncState()

        do {
            try AVAudioSession.sharedInstance().setCategory(.playback, mode: .default)
            try AVAudioSession.sharedInstance().setActive(true)
        } catch {
            errorMessage = "Audio session warning: \(error.localizedDescription)"
        }

        let audioEngine = AVAudioEngine()
        let rawRate = audioEngine.outputNode.inputFormat(forBus: 0).sampleRate
        let sampleRate = rawRate > 0 ? rawRate : 44_100.0
        guard let format = AVAudioFormat(standardFormatWithSampleRate: sampleRate, channels: 2) else {
            errorMessage = "Unable to create stereo PCM audio format."
            return
        }

        let lock = stateLock
        let node = AVAudioSourceNode(format: format) { _, _, frameCount, audioBufferList -> OSStatus in
            let ablPointer = UnsafeMutableAudioBufferListPointer(audioBufferList)
            let deltaMultiplier = (2.0 * Double.pi) / sampleRate
            lock.withLock { state in
                let phaseIncrement = state.frequencyHz * deltaMultiplier
                let leftGain: Float = (state.channelMode == .right) ? 0.0 : 0.25
                let rightGain: Float = (state.channelMode == .left) ? 0.0 : 0.25
                for frame in 0..<Int(frameCount) {
                    let sample = Float(sin(state.phase))
                    state.phase += phaseIncrement
                    if state.phase >= 2.0 * Double.pi {
                        state.phase -= 2.0 * Double.pi
                    }
                    if ablPointer.count >= 2 {
                        let leftBuf = ablPointer[0].mData?.assumingMemoryBound(to: Float.self)
                        let rightBuf = ablPointer[1].mData?.assumingMemoryBound(to: Float.self)
                        leftBuf?[frame] = sample * leftGain
                        rightBuf?[frame] = sample * rightGain
                    } else if let buf = ablPointer.first?.mData?.assumingMemoryBound(to: Float.self) {
                        buf[frame] = sample * 0.25
                    }
                }
            }
            return noErr
        }

        audioEngine.attach(node)
        audioEngine.connect(node, to: audioEngine.mainMixerNode, format: format)

        do {
            try audioEngine.start()
            engine = audioEngine
            sourceNode = node
            isPlaying = true
        } catch {
            errorMessage = "Failed to start audio engine: \(error.localizedDescription)"
            isPlaying = false
        }
    }

    func stop() {
        engine?.stop()
        if let node = sourceNode {
            engine?.detach(node)
        }
        sourceNode = nil
        engine = nil
        isPlaying = false
        try? AVAudioSession.sharedInstance().setActive(false, options: [.notifyOthersOnDeactivation])
    }

    private func syncState() {
        let freq = frequencyHz
        let mode = channelMode
        stateLock.withLock { state in
            state.frequencyHz = freq
            state.channelMode = mode
        }
    }
}
