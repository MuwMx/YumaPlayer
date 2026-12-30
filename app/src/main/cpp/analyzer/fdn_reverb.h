/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

#pragma once

#include <array>
#include <vector>

namespace yuma::dsp {

class DelayLine {
public:
    void Configure(int sampleRate, float seconds);
    void Reset();

    void Write(float value);
    float ReadInt(int delay) const;
    float Between(float delay) const;

    int Frames() const { return size_; }

private:
    std::vector<float> buffer_;
    int size_ = 0;
    int write_ = 0;
};

class FdnReverb {
public:
    static constexpr int kLines = 8;

    inline static constexpr float kDelays[kLines] = {
            0.0371f, 0.0413f, 0.0467f, 0.0539f,
            0.0593f, 0.0679f, 0.0743f, 0.0831f,
    };
    inline static constexpr float kScatter[4] = {
            0.0047f, 0.0036f, 0.0127f, 0.0093f,
    };
    static constexpr float kScatterCoeff = 0.62f;
    static constexpr float kBefore = 0.018f;
    static constexpr float kDrift = 0.00025f;
    static constexpr int kPace = 32;
    static constexpr float kSilence = 1e-5f;

    void Configure(int sampleRate, int channels);
    void Reset();

    void Process(float* buffer, int frames, float asked);
    bool IsHeard() const;

    float Amount() const { return amount_; }

private:
    DelayLine before_;
    std::array<DelayLine, 4> scatter_{};
    std::array<DelayLine, kLines> lines_{};
    std::array<int, 4> scatterDelay_{};

    std::array<float, kLines> length_{};
    std::array<float, kLines> delta_{};
    std::array<float, kLines> phase_{};
    std::array<float, kLines> lpState_{};

    int sampleRate_ = 0;
    int channels_ = 0;
    int pace_ = 0;
    float amount_ = 0.0f;
    float tail_ = 0.0f;
    float hpState_ = 0.0f;
};

}  // namespace yuma::dsp
