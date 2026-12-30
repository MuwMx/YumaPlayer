/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

#include "fdn_reverb.h"

#include <algorithm>
#include <cmath>

namespace yuma::dsp {

namespace {
constexpr float kTwoPi = 6.28318530718f;
constexpr float kInvSqrt2 = 0.70710678f;
}  // namespace

void DelayLine::Configure(int sampleRate, float seconds) {
    const int rate = std::max(sampleRate, 1);
    const int frames = static_cast<int>(std::ceil(static_cast<double>(seconds) * rate)) + 4;
    size_ = std::max(frames, 8);
    buffer_.assign(static_cast<size_t>(size_), 0.0f);
    write_ = 0;
}

void DelayLine::Reset() {
    std::fill(buffer_.begin(), buffer_.end(), 0.0f);
    write_ = 0;
}

void DelayLine::Write(float value) {
    if (size_ <= 0) return;
    buffer_[static_cast<size_t>(write_)] = value;
    ++write_;
    if (write_ >= size_) write_ = 0;
}

float DelayLine::ReadInt(int delay) const {
    if (size_ <= 0) return 0.0f;
    int index = write_ - 1 - delay;
    index %= size_;
    if (index < 0) index += size_;
    return buffer_[static_cast<size_t>(index)];
}

float DelayLine::Between(float delay) const {
    if (size_ <= 0) return 0.0f;
    const float size = static_cast<float>(size_);
    float position = std::fmod(static_cast<float>(write_) - 1.0f - delay, size);
    if (position < 0.0f) position += size;
    const int i0 = static_cast<int>(position);
    const float frac = position - static_cast<float>(i0);
    int i1 = i0 + 1;
    if (i1 >= size_) i1 -= size_;
    const float a = buffer_[static_cast<size_t>(i0)];
    const float b = buffer_[static_cast<size_t>(i1)];
    return a + (b - a) * frac;
}

void FdnReverb::Configure(int sampleRate, int channels) {
    sampleRate_ = std::max(sampleRate, 1);
    channels_ = std::max(channels, 0);

    before_.Configure(sampleRate_, kBefore);
    for (int i = 0; i < 4; ++i) {
        scatterDelay_[i] = std::max(1, static_cast<int>(std::ceil(static_cast<double>(kScatter[i]) * sampleRate_)));
        scatter_[i].Configure(sampleRate_, kScatter[i]);
    }
    for (int i = 0; i < kLines; ++i) {
        lines_[i].Configure(sampleRate_, kDelays[i] + kDrift * 2.0f);
    }
    Reset();
}

void FdnReverb::Reset() {
    before_.Reset();
    for (auto& line : scatter_) line.Reset();
    for (auto& line : lines_) line.Reset();

    const float rate = static_cast<float>(std::max(sampleRate_, 1));
    for (int i = 0; i < kLines; ++i) {
        length_[i] = kDelays[i] * rate;
        delta_[i] = 0.0f;
        phase_[i] = static_cast<float>(i) * 0.79f;
        lpState_[i] = 0.0f;
    }
    pace_ = 0;
    amount_ = 0.0f;
    tail_ = 0.0f;
    hpState_ = 0.0f;
}

void FdnReverb::Process(float* buffer, int frames, float asked) {
    if (buffer == nullptr || frames <= 0 || channels_ <= 0) return;

    asked = std::clamp(asked, 0.0f, 1.0f);
    const float rate = static_cast<float>(std::max(sampleRate_, 1));
    const float decay = 1.2f + 3.6f * std::max(asked, amount_);

    float gains[kLines];
    for (int i = 0; i < kLines; ++i) {
        gains[i] = std::pow(10.0f, -3.0f * kDelays[i] / decay);
    }

    const float soften = 1.0f - std::exp(-kTwoPi * 5200.0f / rate);
    const float deepen = 1.0f - std::exp(-kTwoPi * 140.0f / rate);
    const float approach = 1.0f - std::exp(-1.0f / (0.06f * rate));
    const float forget = std::exp(-1.0f / (0.2f * rate));
    const float beforeLen = kBefore * rate;

    for (int frame = 0; frame < frames; ++frame) {
        amount_ += (asked - amount_) * approach;
        if (asked <= 0.0f && amount_ < 1e-4f) amount_ = 0.0f;

        if (pace_ == 0) {
            for (int line = 0; line < kLines; ++line) {
                const float step = 0.31f + 0.083f * static_cast<float>(line);
                const float goal = (kDelays[line] + kDrift * std::sin(phase_[line])) * rate;
                delta_[line] = (goal - length_[line]) / static_cast<float>(kPace);
                phase_[line] += kTwoPi * step * static_cast<float>(kPace) / rate;
                if (phase_[line] > kTwoPi) phase_[line] = std::fmod(phase_[line], kTwoPi);
            }
        }
        for (int line = 0; line < kLines; ++line) {
            length_[line] += delta_[line];
        }
        ++pace_;
        if (pace_ >= kPace) pace_ = 0;

        float* sample = buffer + static_cast<size_t>(frame) * static_cast<size_t>(channels_);
        const float left = sample[0];
        const float right = channels_ >= 2 ? sample[1] : left;
        const float middle = (left + right) * 0.5f * std::sqrt(std::min(amount_, 1.0f));

        hpState_ += deepen * (middle - hpState_);
        const float wetInput = middle - hpState_;

        before_.Write(wetInput);
        float inside = before_.Between(beforeLen - 1.0f);

        for (int i = 0; i < 4; ++i) {
            const int delay = std::max(0, scatterDelay_[i] - 1);
            const float delayed = scatter_[i].ReadInt(delay);
            const float allpassOut = delayed - kScatterCoeff * inside;
            scatter_[i].Write(inside + kScatterCoeff * allpassOut);
            inside = allpassOut;
        }

        float echoes[kLines];
        for (int line = 0; line < kLines; ++line) {
            const float raw = lines_[line].Between(length_[line] - 1.0f) * gains[line];
            lpState_[line] += soften * (raw - lpState_[line]);
            echoes[line] = lpState_[line];
        }

        float spread[kLines];
        for (int line = 0; line < kLines; ++line) spread[line] = echoes[line];

        for (int half = 4; half >= 1; half >>= 1) {
            for (int i = 0; i < kLines; i += half * 2) {
                for (int j = 0; j < half; ++j) {
                    const float a = spread[i + j];
                    const float b = spread[i + j + half];
                    spread[i + j] = a + b;
                    spread[i + j + half] = a - b;
                }
            }
        }

        for (int line = 0; line < kLines; ++line) {
            const float side = (line % 2 == 0) ? inside : -inside;
            const float value = spread[line] * kInvSqrt2 * 0.5f + side * 0.35f + 1e-18f;
            lines_[line].Write(value);
        }

        const float wide0 = echoes[0] - echoes[2] + echoes[4] - echoes[6];
        const float wide1 = echoes[1] - echoes[3] + echoes[5] - echoes[7];
        const float near = 1.0f - 0.28f * amount_;

        if (channels_ >= 2) {
            sample[0] = left * near + wide0;
            sample[1] = right * near + wide1;
        } else {
            sample[0] = left * near + (wide0 + wide1) * 0.5f;
        }

        tail_ = std::max({std::abs(wide0), std::abs(wide1), tail_ * forget});
    }
}

bool FdnReverb::IsHeard() const {
    return amount_ > 0.0f || tail_ > kSilence;
}

}  // namespace yuma::dsp
