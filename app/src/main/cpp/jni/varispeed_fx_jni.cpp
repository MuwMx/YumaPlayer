/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

#include <jni.h>

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <vector>

#include "fdn_reverb.h"
#include "true_peak_limiter.h"
#include "varispeed_resampler.h"

namespace {

constexpr int kDefaultMaxInputFrames = 16384;
constexpr int kWorkMarginFrames = 4096;

struct VarispeedFxEngine {
    yuma::dsp::VarispeedResampler resampler;
    yuma::dsp::FdnReverb reverb;
    yuma::dsp::TruePeakLimiter limiter;

    int sampleRate = 0;
    int channels = 0;
    int maxInputFrames = 0;
    int workCapFrames = 0;
    bool configured = false;
    bool limiterBypass = false;
    bool eosStarted = false;
    bool eosDone = false;

    std::vector<float> inputFrames_;
    std::vector<float> workFrames_;

    void Configure(int rate, int channelCount, int maxIn) {
        sampleRate = std::max(rate, 1);
        channels = std::max(channelCount, 0);
        if (channels <= 0) {
            configured = false;
            return;
        }
        maxInputFrames = maxIn > 0 ? maxIn : kDefaultMaxInputFrames;
        workCapFrames = maxInputFrames * 2 + kWorkMarginFrames;
        inputFrames_.assign(static_cast<size_t>(maxInputFrames) * static_cast<size_t>(channels), 0.0f);
        workFrames_.assign(static_cast<size_t>(workCapFrames) * static_cast<size_t>(channels), 0.0f);

        resampler.Configure(sampleRate, channels, maxInputFrames);
        reverb.Configure(sampleRate, channels);
        limiter.Configure(sampleRate, channels);
        eosStarted = false;
        eosDone = false;
        configured = true;
    }

    void Reset() {
        resampler.Reset();
        reverb.Reset();
        limiter.Reset();
        eosStarted = false;
        eosDone = false;
    }

    void SetLimiterBypass(bool bypass) {
        limiterBypass = bypass;
    }

    void ApplyOutputGain(float* buffer, int frames, float volume) {
        if (!limiterBypass) {
            limiter.Process(buffer, frames, volume);
            return;
        }
        if (std::abs(volume - 1.0f) < 1e-6f) return;
        const int count = frames * channels;
        for (int i = 0; i < count; ++i) {
            buffer[i] *= volume;
        }
    }

    static void DecodeInput(
            const uint8_t* source,
            int encoding,
            float* destination,
            int frames,
            int channelCount) {
        const int count = frames * channelCount;
        if (encoding == 2) {
            const auto* input = reinterpret_cast<const int16_t*>(source);
            constexpr float scale = 1.0f / 32768.0f;
            for (int i = 0; i < count; ++i) {
                destination[i] = static_cast<float>(input[i]) * scale;
            }
        } else {
            std::memcpy(destination, source, static_cast<size_t>(count) * sizeof(float));
        }
    }

    void EncodeOutput(
            const float* source,
            uint8_t* destination,
            int frames,
            int encoding) const {
        const int count = frames * channels;
        if (encoding == 4) {
            std::memcpy(destination, source, static_cast<size_t>(count) * sizeof(float));
            return;
        }
        auto* output = reinterpret_cast<int16_t*>(destination);
        for (int i = 0; i < count; ++i) {
            const float value = source[i];
            const long rounded = std::isfinite(value)
                    ? std::lroundf(value * 32767.0f)
                    : 0L;
            output[i] = static_cast<int16_t>(std::clamp(rounded, -32768L, 32767L));
        }
    }

    uint64_t Process(
            const uint8_t* inputBytes,
            int inputPos,
            int inputFrames,
            uint8_t* outputBytes,
            int outputPos,
            int maxOutputFrames,
            int encoding,
            float speed,
            float reverbAmount,
            float volume,
            bool isEndOfStream) {
        if (!configured || channels <= 0 || outputBytes == nullptr || maxOutputFrames <= 0) {
            return 0;
        }

        const size_t bytesPerSample = encoding == 4 ? 4 : 2;
        const size_t frameBytes = bytesPerSample * static_cast<size_t>(channels);
        const uint8_t* inputPtr = inputFrames > 0 ? inputBytes + inputPos : nullptr;
        uint8_t* outputPtr = outputBytes + outputPos;

        resampler.SetSpeed(speed);

        const bool bypass = std::abs(speed - 1.0f) < 1e-6f
                && reverbAmount <= 0.0f
                && !reverb.IsHeard()
                && (limiterBypass || !limiter.IsActive())
                && std::abs(volume - 1.0f) < 1e-6f
                && !isEndOfStream
                && resampler.IsIdentity();
        if (bypass) {
            const int frames = std::min(inputFrames, maxOutputFrames);
            if (frames > 0 && inputPtr != nullptr) {
                std::memcpy(outputPtr, inputPtr, static_cast<size_t>(frames) * frameBytes);
            }
            return (static_cast<uint64_t>(static_cast<uint32_t>(frames)) << 32)
                    | static_cast<uint32_t>(frames);
        }

        if (isEndOfStream) {
            if (!eosStarted) {
                resampler.Drain();
                eosStarted = true;
            }

            int produced = 0;
            while (produced < maxOutputFrames && !eosDone) {
                const int remainingOutput = maxOutputFrames - produced;
                const int workCap = std::min(workCapFrames, remainingOutput);
                if (workCap <= 0) break;

                if (!resampler.IsDrained()) {
                    const int frames = resampler.Produce(workFrames_.data(), workCap);
                    if (frames > 0) {
                        reverb.Process(workFrames_.data(), frames, 0.0f);
                        ApplyOutputGain(workFrames_.data(), frames, volume);
                        EncodeOutput(workFrames_.data(), outputPtr + static_cast<size_t>(produced) * frameBytes, frames, encoding);
                        produced += frames;
                        continue;
                    }
                }

                if (reverb.IsHeard()) {
                    const int frames = workCap;
                    std::fill(
                            workFrames_.begin(),
                            workFrames_.begin() + static_cast<std::ptrdiff_t>(frames * channels),
                            0.0f);
                    reverb.Process(workFrames_.data(), frames, 0.0f);
                    ApplyOutputGain(workFrames_.data(), frames, volume);
                    EncodeOutput(workFrames_.data(), outputPtr + static_cast<size_t>(produced) * frameBytes, frames, encoding);
                    produced += frames;
                    continue;
                }

                if (!limiterBypass && limiter.Waiting() > 0) {
                    const int frames = limiter.Drain(workFrames_.data(), workCap, volume);
                    if (frames > 0) {
                        EncodeOutput(workFrames_.data(), outputPtr + static_cast<size_t>(produced) * frameBytes, frames, encoding);
                        produced += frames;
                        continue;
                    }
                }

                eosDone = true;
            }
            return static_cast<uint64_t>(static_cast<uint32_t>(produced));
        }

        int consumed = 0;
        int produced = 0;
        while (consumed < inputFrames && produced < maxOutputFrames) {
            const int remainingOutput = maxOutputFrames - produced;
            const int usableOutput = std::min(workCapFrames, remainingOutput);
            const int maxChunkByOutput = std::max(0, (usableOutput - 4) / 2);
            const int chunk = std::min({
                    inputFrames - consumed,
                    maxInputFrames,
                    maxChunkByOutput,
            });
            if (chunk <= 0) break;

            const uint8_t* chunkSource = inputPtr + static_cast<size_t>(consumed) * frameBytes;
            DecodeInput(chunkSource, encoding, inputFrames_.data(), chunk, channels);
            resampler.Push(inputFrames_.data(), chunk);

            const int frames = resampler.Produce(workFrames_.data(), usableOutput);
            if (frames > 0) {
                reverb.Process(workFrames_.data(), frames, reverbAmount);
                ApplyOutputGain(workFrames_.data(), frames, volume);
                EncodeOutput(workFrames_.data(), outputPtr + static_cast<size_t>(produced) * frameBytes, frames, encoding);
                produced += frames;
            }
            consumed += chunk;
        }

        return (static_cast<uint64_t>(static_cast<uint32_t>(consumed)) << 32)
                | static_cast<uint32_t>(produced);
    }
};

VarispeedFxEngine* EngineOf(jlong handle) {
    return reinterpret_cast<VarispeedFxEngine*>(handle);
}

}  // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_re_muwmix_yuma_audiodsp_VarispeedEffectsAudioProcessor_nativeCreate(
        JNIEnv*,
        jobject) {
    return reinterpret_cast<jlong>(new VarispeedFxEngine());
}

JNIEXPORT void JNICALL
Java_re_muwmix_yuma_audiodsp_VarispeedEffectsAudioProcessor_nativeDestroy(
        JNIEnv*,
        jobject,
        jlong handle) {
    delete EngineOf(handle);
}

JNIEXPORT void JNICALL
Java_re_muwmix_yuma_audiodsp_VarispeedEffectsAudioProcessor_nativeConfigure(
        JNIEnv*,
        jobject,
        jlong handle,
        jint sampleRate,
        jint channels,
        jint maxInputFrames) {
    auto* engine = EngineOf(handle);
    if (engine == nullptr) return;
    engine->Configure(sampleRate, channels, maxInputFrames);
}

JNIEXPORT void JNICALL
Java_re_muwmix_yuma_audiodsp_VarispeedEffectsAudioProcessor_nativeReset(
        JNIEnv*,
        jobject,
        jlong handle) {
    auto* engine = EngineOf(handle);
    if (engine == nullptr) return;
    engine->Reset();
}

JNIEXPORT void JNICALL
Java_re_muwmix_yuma_audiodsp_VarispeedEffectsAudioProcessor_nativeSetLimiterBypass(
        JNIEnv*,
        jobject,
        jlong handle,
        jboolean bypass) {
    auto* engine = EngineOf(handle);
    if (engine == nullptr) return;
    engine->SetLimiterBypass(bypass == JNI_TRUE);
}

JNIEXPORT jlong JNICALL
Java_re_muwmix_yuma_audiodsp_VarispeedEffectsAudioProcessor_nativeProcess(
        JNIEnv* env,
        jobject,
        jlong handle,
        jobject inputBuf,
        jint inputPos,
        jint inputFrames,
        jobject outputBuf,
        jint outputPos,
        jint maxOutputFrames,
        jint encoding,
        jfloat speed,
        jfloat reverb,
        jfloat volume,
        jboolean isEndOfStream) {
    auto* engine = EngineOf(handle);
    if (engine == nullptr) return 0;

    const uint8_t* inputAddress = nullptr;
    if (inputFrames > 0) {
        inputAddress = static_cast<const uint8_t*>(env->GetDirectBufferAddress(inputBuf));
        if (inputAddress == nullptr) return 0;
    }
    auto* outputAddress = static_cast<uint8_t*>(env->GetDirectBufferAddress(outputBuf));
    if (outputAddress == nullptr) return 0;

    const uint64_t packed = engine->Process(
            inputAddress,
            inputPos,
            inputFrames,
            outputAddress,
            outputPos,
            maxOutputFrames,
            encoding,
            speed,
            reverb,
            volume,
            isEndOfStream == JNI_TRUE);
    return static_cast<jlong>(packed);
}

}  // extern "C"
