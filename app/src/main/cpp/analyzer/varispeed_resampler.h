/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

#pragma once

#include <array>
#include <cstddef>
#include <vector>

namespace yuma::dsp {

class VarispeedResampler {
public:
    static constexpr int kHalf = 24;
    static constexpr int kTaps = 48;
    static constexpr int kPhases = 1024;
    static constexpr int kInputLookahead = 64;

    static constexpr float kMinSpeed = 0.5f;
    static constexpr float kMaxSpeed = 1.5f;

    VarispeedResampler();

    void Configure(int sampleRate, int channels, int maxInputFrames);
    void Reset();

    void SetSpeed(float speed);

    void Push(const float* samples, int frames);
    int Produce(float* out, int maxFrames);

    // Appends enough silence to flush the remaining input through the sinc window.
    void Drain();

    bool IsDrained() const;
    bool IsIdentity() const;

    int Channels() const { return channels_; }
    int SampleRate() const { return sampleRate_; }

private:
    static constexpr size_t kKernelSize = static_cast<size_t>(kPhases + 1) * kTaps;

    void RebuildKernel(float ratio);
    void Compact();
    void AppendDrainSilence();

    std::array<float, kKernelSize> kernel_{};
    std::vector<float> history_;

    int sampleRate_ = 48000;
    int channels_ = 0;
    int capacityFrames_ = 0;
    int headFrames_ = 0;

    double pos_ = 0.0;
    int drainEnd_ = 0;
    int drainSilenceRemaining_ = 0;
    bool draining_ = false;

    bool kernelBuilt_ = false;
    float target_ = 1.0f;
    float ratio_ = 1.0f;
    float shaped_ = 1.0f;
};

}  // namespace yuma::dsp
