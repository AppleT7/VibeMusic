import AVFoundation
import AudioToolbox
import MediaToolbox

enum VMEQPreset: String, CaseIterable, Identifiable {
    case flat
    case bass
    case bassCut
    case vocal
    case rock
    case treble

    var id: String { rawValue }

    var title: String {
        switch self {
        case .flat: return "Ровный"
        case .bass: return "Бас"
        case .bassCut: return "Меньше баса"
        case .vocal: return "Вокал"
        case .rock: return "Рок"
        case .treble: return "Высокие"
        }
    }

    var gains: [Float] {
        switch self {
        case .flat: return Array(repeating: 0, count: 10)
        case .bass: return [5, 4, 3, 1, 0, 0, 0, 0, 1, 1]
        case .bassCut: return [-5, -4, -3, -1, 0, 0, 0, 0, 0, 0]
        case .vocal: return [-2, -1, 0, 2, 4, 4, 2, 0, -1, -2]
        case .rock: return [4, 3, -1, -3, -1, 2, 4, 4, 2, 2]
        case .treble: return [-1, -1, -1, 0, 0, 1, 2, 3, 4, 5]
        }
    }
}

private struct VMBiquad {
    var b0: Float = 1
    var b1: Float = 0
    var b2: Float = 0
    var a1: Float = 0
    var a2: Float = 0
    var z1: Float = 0
    var z2: Float = 0

    mutating func configure(frequency: Double, sampleRate: Double, q: Double, gainDB: Float) {
        guard sampleRate > 0, frequency > 0, frequency < sampleRate * 0.49 else {
            b0 = 1; b1 = 0; b2 = 0; a1 = 0; a2 = 0
            return
        }
        let amplitude = pow(10.0, Double(gainDB) / 40.0)
        let omega = 2.0 * Double.pi * frequency / sampleRate
        let cosine = cos(omega)
        let alpha = sin(omega) / (2.0 * q)
        let a0 = 1.0 + alpha / amplitude

        b0 = Float((1.0 + alpha * amplitude) / a0)
        b1 = Float((-2.0 * cosine) / a0)
        b2 = Float((1.0 - alpha * amplitude) / a0)
        a1 = Float((-2.0 * cosine) / a0)
        a2 = Float((1.0 - alpha / amplitude) / a0)
    }

    @inline(__always)
    mutating func process(_ input: Float) -> Float {
        let output = b0 * input + z1
        z1 = b1 * input - a1 * output + z2
        z2 = b2 * input - a2 * output
        return output
    }
}

/// State shared by the UI and one AVPlayer audio tap. The render callback takes
/// a short snapshot lock once per audio buffer, then performs all DSP lock-free.
final class VMAudioEQTapState {
    private static let frequencies: [Double] = [31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000]

    private let lock = NSLock()
    private var storedGains: [Float]
    private var storedEnabled: Bool
    private var generation: UInt64 = 1

    private var sampleRate = 44100.0
    private var channelCount = 2
    private var isInterleaved = true
    private var isFloat32 = false
    private var filters: [[VMBiquad]] = []
    private var appliedGeneration: UInt64 = 0

    init(gains: [Float], enabled: Bool) {
        storedGains = Self.normalized(gains)
        storedEnabled = enabled
    }

    static func normalized(_ values: [Float]) -> [Float] {
        (0..<10).map { index in
            let value = index < values.count ? values[index] : 0
            return min(12, max(-12, value.isFinite ? value : 0))
        }
    }

    func update(gains: [Float], enabled: Bool) {
        lock.lock()
        storedGains = Self.normalized(gains)
        storedEnabled = enabled
        generation &+= 1
        lock.unlock()
    }

    private func snapshot() -> (gains: [Float], enabled: Bool, generation: UInt64) {
        lock.lock()
        let result = (storedGains, storedEnabled, generation)
        lock.unlock()
        return result
    }

    func prepare(_ format: AudioStreamBasicDescription) {
        sampleRate = format.mSampleRate
        channelCount = max(1, Int(format.mChannelsPerFrame))
        isInterleaved = (format.mFormatFlags & kAudioFormatFlagIsNonInterleaved) == 0
        isFloat32 = (format.mFormatFlags & kAudioFormatFlagIsFloat) != 0 && format.mBitsPerChannel == 32
        filters = Array(
            repeating: Array(repeating: VMBiquad(), count: Self.frequencies.count),
            count: channelCount
        )
        appliedGeneration = 0
    }

    func unprepare() {
        filters.removeAll(keepingCapacity: false)
        channelCount = 0
    }

    func process(_ audioBuffers: UnsafeMutablePointer<AudioBufferList>, frameCount: Int) {
        guard frameCount > 0, isFloat32, sampleRate > 0, channelCount > 0 else { return }
        let controls = snapshot()
        guard controls.enabled else { return }

        if controls.generation != appliedGeneration {
            for channel in 0..<channelCount {
                for band in 0..<Self.frequencies.count {
                    filters[channel][band].configure(
                        frequency: Self.frequencies[band],
                        sampleRate: sampleRate,
                        q: 1.0,
                        gainDB: controls.gains[band]
                    )
                }
            }
            appliedGeneration = controls.generation
        }

        let buffers = UnsafeMutableAudioBufferListPointer(audioBuffers)
        if isInterleaved {
            guard let first = buffers.first, let rawData = first.mData else { return }
            let sampleCapacity = Int(first.mDataByteSize) / MemoryLayout<Float>.size
            let availableFrames = min(frameCount, sampleCapacity / channelCount)
            guard availableFrames > 0 else { return }
            let samples = rawData.bindMemory(to: Float.self, capacity: sampleCapacity)
            for frame in 0..<availableFrames {
                let frameOffset = frame * channelCount
                for channel in 0..<channelCount {
                    var value = samples[frameOffset + channel]
                    for band in 0..<Self.frequencies.count {
                        value = filters[channel][band].process(value)
                    }
                    samples[frameOffset + channel] = value
                }
            }
        } else {
            let channelLimit = min(channelCount, buffers.count)
            for channel in 0..<channelLimit {
                guard let rawData = buffers[channel].mData else { continue }
                let sampleCapacity = Int(buffers[channel].mDataByteSize) / MemoryLayout<Float>.size
                let availableFrames = min(frameCount, sampleCapacity)
                guard availableFrames > 0 else { continue }
                let samples = rawData.bindMemory(to: Float.self, capacity: sampleCapacity)
                for frame in 0..<availableFrames {
                    var value = samples[frame]
                    for band in 0..<Self.frequencies.count {
                        value = filters[channel][band].process(value)
                    }
                    samples[frame] = value
                }
            }
        }
    }
}

enum VMAudioEqualizerError: Error {
    case tapCreationFailed(OSStatus)
    case noAudioTracks
}

enum VMAudioEqualizer {
    /// AVAudioMixInputParameters supports ordinary file-based audio on older
    /// iOS releases. iOS 27 adds the special track-mix tap for HLS playback.
    static func makeAudioMix(
        for asset: AVAsset,
        url: URL,
        state: VMAudioEQTapState
    ) async throws -> (mix: AVAudioMix?, message: String?) {
        if url.pathExtension.lowercased() == "m3u8" {
            guard #available(iOS 27.0, *) else {
                return (nil, "Для HLS-потоков эквалайзер требует iOS 27 или новее.")
            }
            let parameters = AVMutableAudioMixInputParameters()
            // Route the tap over the complete AVPlayerItem mix, not one track.
            parameters.trackID = AVAudioMixInputParametersTrackID.mixID.rawValue
            guard let tap = createTap(for: state, preferredFormat: true) else {
                throw VMAudioEqualizerError.tapCreationFailed(-1)
            }
            parameters.audioTapProcessor = tap
            let mix = AVMutableAudioMix()
            mix.inputParameters = [parameters]
            return (mix, nil)
        }

        let tracks = try await asset.loadTracks(withMediaType: .audio)
        guard !tracks.isEmpty else { throw VMAudioEqualizerError.noAudioTracks }

        var parameters: [AVAudioMixInputParameters] = []
        parameters.reserveCapacity(tracks.count)
        for track in tracks {
            guard let tap = createTap(for: state, preferredFormat: false) else {
                throw VMAudioEqualizerError.tapCreationFailed(-1)
            }
            let input = AVMutableAudioMixInputParameters(track: track)
            input.audioTapProcessor = tap
            parameters.append(input)
        }

        let mix = AVMutableAudioMix()
        mix.inputParameters = parameters
        return (mix, nil)
    }

    private static func createTap(
        for state: VMAudioEQTapState,
        preferredFormat: Bool
    ) -> MTAudioProcessingTap? {
        let retainedState = Unmanaged.passRetained(state)
        var callbacks = MTAudioProcessingTapCallbacks(
            version: kMTAudioProcessingTapCallbacksVersion_0,
            clientInfo: retainedState.toOpaque(),
            init: { _, clientInfo, storageOut in
                storageOut.pointee = clientInfo
            },
            finalize: { tap in
                Unmanaged<VMAudioEQTapState>
                    .fromOpaque(MTAudioProcessingTapGetStorage(tap))
                    .release()
            },
            prepare: { tap, _, processingFormat in
                let state = Unmanaged<VMAudioEQTapState>
                    .fromOpaque(MTAudioProcessingTapGetStorage(tap))
                    .takeUnretainedValue()
                state.prepare(processingFormat.pointee)
            },
            unprepare: { tap in
                let state = Unmanaged<VMAudioEQTapState>
                    .fromOpaque(MTAudioProcessingTapGetStorage(tap))
                    .takeUnretainedValue()
                state.unprepare()
            },
            process: { tap, numberFrames, _, bufferList, numberFramesOut, flagsOut in
                guard MTAudioProcessingTapGetSourceAudio(
                    tap,
                    numberFrames,
                    bufferList,
                    flagsOut,
                    nil,
                    numberFramesOut
                ) == noErr else { return }

                let state = Unmanaged<VMAudioEQTapState>
                    .fromOpaque(MTAudioProcessingTapGetStorage(tap))
                    .takeUnretainedValue()
                state.process(bufferList, frameCount: Int(numberFramesOut.pointee))
            }
        )

        var tap: Unmanaged<MTAudioProcessingTap>?
        let status: OSStatus
        if preferredFormat {
            status = MTAudioProcessingTapCreateWithPreferredFormat(
                kCFAllocatorDefault,
                &callbacks,
                kMTAudioProcessingTapCreationFlag_PreEffects,
                nil,
                &tap
            )
        } else {
            status = MTAudioProcessingTapCreate(
                kCFAllocatorDefault,
                &callbacks,
                kMTAudioProcessingTapCreationFlag_PreEffects,
                &tap
            )
        }

        guard status == noErr, let createdTap = tap?.takeRetainedValue() else {
            retainedState.release()
            return nil
        }
        return createdTap
    }
}
