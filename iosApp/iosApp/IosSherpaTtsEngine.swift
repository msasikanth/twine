/*
 * Copyright 2026 Sasikanth Miriyampalli
 *
 * Licensed under the GPL, Version 3.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.gnu.org/licenses/gpl-3.0.en.html
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

import Foundation
import SherpaOnnx
import shared

private final class ShouldContinueBox {
    let check: () -> Bool

    init(_ check: @escaping () -> Bool) {
        self.check = check
    }
}

final class IosSherpaTtsEngine: NSObject, IosSherpaTtsNativeEngine {

    private let lock = NSLock()
    private var tts: SherpaOnnxOfflineTtsWrapper?
    private var loadedModelDirPath: String?

    func synthesize(
        modelDirPath: String,
        text: String,
        voiceId: Int32,
        speed: Float,
        shouldContinue: @escaping () -> KotlinBoolean
    ) -> SynthesizedSpeech? {
        if text.isEmpty || !shouldContinue().boolValue {
            return nil
        }

        lock.lock()
        defer { lock.unlock() }

        guard shouldContinue().boolValue else { return nil }
        guard let engine = getOrCreateEngineLocked(modelDirPath: modelDirPath) else { return nil }
        guard shouldContinue().boolValue else { return nil }

        let maxSpeakerId = max(0, Int(engine.numSpeakers) - 1)
        let clampedSid = min(max(0, Int(voiceId)), maxSpeakerId)
        let clampedSpeed = min(max(0.5, speed), 2.0)

        let genConfig = SherpaOnnxGenerationConfigSwift(
            speed: clampedSpeed,
            sid: clampedSid,
            numSteps: 8,
            extra: ["lang": "na", "silence_duration": "0.2"]
        )

        let continueBox = ShouldContinueBox { shouldContinue().boolValue }
        let unmanaged = Unmanaged.passRetained(continueBox)
        defer { unmanaged.release() }

        let callback: TtsProgressCallbackWithArg = { _, _, _, rawArg in
            guard let rawArg else { return 1 }
            let box = Unmanaged<ShouldContinueBox>.fromOpaque(rawArg).takeUnretainedValue()
            return box.check() ? 1 : 0
        }

        let audio = engine.generateWithConfig(
            text: text,
            config: genConfig,
            callback: callback,
            arg: unmanaged.toOpaque()
        )

        guard shouldContinue().boolValue else { return nil }
        let samples = audio.samples
        guard !samples.isEmpty else { return nil }

        let pcmBytes = floatsToPcm16Le(samples)
        return SynthesizedSpeech(pcm16Le: pcmBytes, sampleRate: audio.sampleRate)
    }

    func releaseEngine() {
        lock.lock()
        defer { lock.unlock() }
        tts = nil
        loadedModelDirPath = nil
    }

    private func getOrCreateEngineLocked(modelDirPath: String) -> SherpaOnnxOfflineTtsWrapper? {
        if let existing = tts, loadedModelDirPath == modelDirPath {
            return existing
        }

        tts = nil
        loadedModelDirPath = nil

        return autoreleasepool {
            let supertonic = sherpaOnnxOfflineTtsSupertonicModelConfig(
                durationPredictor: "\(modelDirPath)/duration_predictor.int8.onnx",
                textEncoder: "\(modelDirPath)/text_encoder.int8.onnx",
                vectorEstimator: "\(modelDirPath)/vector_estimator.int8.onnx",
                vocoder: "\(modelDirPath)/vocoder.int8.onnx",
                ttsJson: "\(modelDirPath)/tts.json",
                unicodeIndexer: "\(modelDirPath)/unicode_indexer.bin",
                voiceStyle: "\(modelDirPath)/voice.bin"
            )
            let threadCount = min(4, max(2, ProcessInfo.processInfo.activeProcessorCount))
            let modelConfig = sherpaOnnxOfflineTtsModelConfig(
                numThreads: threadCount,
                debug: 0,
                provider: "cpu",
                supertonic: supertonic
            )
            var ttsConfig = sherpaOnnxOfflineTtsConfig(model: modelConfig)
            let wrapper = SherpaOnnxOfflineTtsWrapper(config: &ttsConfig)
            guard wrapper.tts != nil else { return nil }
            tts = wrapper
            loadedModelDirPath = modelDirPath
            return wrapper
        }
    }

    private func floatsToPcm16Le(_ samples: [Float]) -> KotlinByteArray {
        let output = KotlinByteArray(size: Int32(samples.count * 2))
        var outIndex: Int32 = 0
        for sample in samples {
            let clamped = min(max(sample, -1.0), 1.0)
            let scaled = Int(clamped * 32767.0)
            let pcm = min(max(scaled, Int(Int16.min)), Int(Int16.max))
            output.set(index: outIndex, value: Int8(bitPattern: UInt8(pcm & 0xFF)))
            output.set(index: outIndex + 1, value: Int8(bitPattern: UInt8((pcm >> 8) & 0xFF)))
            outIndex += 2
        }
        return output
    }
}
