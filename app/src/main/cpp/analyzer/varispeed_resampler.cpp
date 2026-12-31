/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

#include "varispeed_resampler.h"

#include <algorithm>
#include <cmath>
#include <cstring>

namespace yuma::dsp {

namespace {
constexpr double kPi = 3.14159265358979323846;
}  // namespace

VarispeedResampler::VarispeedResampler() = default;

void VarispeedResampler::Configure(int sampleRate, int channels, int maxInputFrames) {
    sampleRate_ = std::max(sampleRate, 1);
    channels_ = std::max(channels, 0);
    if (channels_ <= 0) {
        capacityFrames_ = 0;
        history_.clear();
        Reset();
        return;
    }

    const int inputFrames = std::max(maxInputFrames, 0);
    capacityFrames_ = kInputLookahead + inputFrames + kTaps + 16;
    history_.assign(static_cast<size_t>(capacityFrames_) * channels_, 0.0f);
    Reset();
}

void VarispeedResampler::Reset() {
    if (!history_.empty()) {
        std::fill(history_.begin(), history_.end(), 0.0f);
    }
    headFrames_ = (channels_ > 0) ? std::min(kInputLookahead, capacityFrames_) : 0;
    pos_ = static_cast<double>(headFrames_);
    drainEnd_ = 0;
    drainSilenceRemaining_ = 0;
    draining_ = false;

    kernelBuilt_ = false;
    target_ = 1.0f;
    ratio_ = 1.0f;
    shaped_ = 1.0f;
}

void VarispeedResampler::SetSpeed(float speed) {
    if (!std::isfinite(speed)) speed = 1.0f;
    target_ = std::clamp(speed, kMinSpeed, kMaxSpeed);
}

void VarispeedResampler::RebuildKernel(float ratio) {
    const double scale = std::min(1.0 / std::max(static_cast<double>(ratio), 1e-6), 1.0);

    for (int phase = 0; phase <= kPhases; ++phase) {
        const double frac = static_cast<double>(phase) / static_cast<double>(kPhases);
        float* row = &kernel_[static_cast<size_t>(phase) * kTaps];
        double sum = 0.0;

        for (int tap = 0; tap < kTaps; ++tap) {
            const double z = (static_cast<double>(tap) - (kHalf - 1.0) - frac) * scale;
            const double sinc = std::abs(z) < 1e-9
                    ? 1.0
                    : std::sin(kPi * z) / (kPi * z);
            const double t = static_cast<double>(tap) / static_cast<double>(kTaps - 1);
            const double w = 0.42
                    - 0.5 * std::cos(2.0 * kPi * t)
                    + 0.08 * std::cos(4.0 * kPi * t);
            const float value = static_cast<float>(sinc * w);
            row[tap] = value;
            sum += value;
        }

        if (sum != 0.0) {
            const float inv = static_cast<float>(1.0 / sum);
            for (int tap = 0; tap < kTaps; ++tap) {
                row[tap] *= inv;
            }
        }
    }
}

void VarispeedResampler::AppendDrainSilence() {
    if (channels_ <= 0 || drainSilenceRemaining_ <= 0) return;
    const int available = capacityFrames_ - headFrames_;
    if (available <= 0) return;
    const int frames = std::min(drainSilenceRemaining_, available);
    if (frames <= 0) return;

    const size_t offset = static_cast<size_t>(headFrames_) * static_cast<size_t>(channels_);
    const size_t count = static_cast<size_t>(frames) * static_cast<size_t>(channels_);
    std::fill(history_.begin() + static_cast<std::ptrdiff_t>(offset),
              history_.begin() + static_cast<std::ptrdiff_t>(offset + count),
              0.0f);
    headFrames_ += frames;
    drainSilenceRemaining_ -= frames;
}

void VarispeedResampler::Compact() {
    if (channels_ <= 0 || history_.empty()) return;

    const int keep = static_cast<int>(std::floor(pos_)) - (kHalf - 1) - 1;
    if (keep <= 0) return;

    const int cut = std::min(keep, headFrames_);
    const int remaining = headFrames_ - cut;
    if (remaining > 0) {
        const size_t frames = static_cast<size_t>(remaining);
        const size_t channels = static_cast<size_t>(channels_);
        std::memmove(
                history_.data(),
                history_.data() + static_cast<size_t>(cut) * channels,
                frames * channels * sizeof(float));
    }
    headFrames_ = remaining;
    pos_ -= static_cast<double>(cut);
    if (pos_ < 0.0) pos_ = 0.0;
    if (draining_) {
        drainEnd_ -= cut;
        if (drainEnd_ < 0) drainEnd_ = 0;
    }
}

void VarispeedResampler::Push(const float* samples, int frames) {
    if (channels_ <= 0 || samples == nullptr || frames <= 0) return;

    if (headFrames_ + frames > capacityFrames_) {
        Compact();
    }
    if (headFrames_ >= capacityFrames_) return;
    const int accepted = std::min(frames, capacityFrames_ - headFrames_);
    if (accepted <= 0) return;

    const size_t channels = static_cast<size_t>(channels_);
    std::memcpy(
            history_.data() + static_cast<size_t>(headFrames_) * channels,
            samples,
            static_cast<size_t>(accepted) * channels * sizeof(float));
    headFrames_ += accepted;
}

int VarispeedResampler::Produce(float* out, int maxFrames) {
    if (channels_ <= 0 || out == nullptr || maxFrames <= 0) return 0;

    const float target = target_;
    if (std::abs(ratio_ - target) > 1e-7f) {
        ratio_ += (target - ratio_) * 0.3f;
        if (std::abs(ratio_ / target - 1.0f) < 1e-4f) {
            ratio_ = target;
        }
    } else {
        ratio_ = target;
    }

    const float cutRatio = std::max(ratio_, 1.0f);
    const float cutShaped = std::max(shaped_, 1.0f);
    const float apart = std::abs(cutRatio / cutShaped - 1.0f);
    if (!kernelBuilt_ || apart > 0.03f || (ratio_ == target && apart > 1e-6f)) {
        RebuildKernel(ratio_);
        shaped_ = ratio_;
        kernelBuilt_ = true;
    }

    const double step = static_cast<double>(ratio_);
    const size_t channels = static_cast<size_t>(channels_);
    int produced = 0;

    while (produced < maxFrames) {
        if (draining_ && pos_ >= static_cast<double>(drainEnd_)) break;

        int floorPos = static_cast<int>(std::floor(pos_));
        if (floorPos + kHalf >= headFrames_) {
            if (draining_ && drainSilenceRemaining_ > 0) {
                Compact();
                AppendDrainSilence();
                floorPos = static_cast<int>(std::floor(pos_));
            }
            if (floorPos + kHalf >= headFrames_) break;
        }

        const int base = floorPos - (kHalf - 1);
        const double frac = pos_ - static_cast<double>(floorPos);
        const double phasePos = frac * static_cast<double>(kPhases);
        int row = static_cast<int>(phasePos);
        row = std::clamp(row, 0, kPhases - 1);
        const float blend = static_cast<float>(phasePos - static_cast<double>(row));

        const float* row0 = &kernel_[static_cast<size_t>(row) * kTaps];
        const float* row1 = &kernel_[static_cast<size_t>(row + 1) * kTaps];
        float* frame = out + static_cast<size_t>(produced) * channels;

        for (int ch = 0; ch < channels_; ++ch) {
            float acc = 0.0f;
            for (int tap = 0; tap < kTaps; ++tap) {
                const float weight = row0[tap] + (row1[tap] - row0[tap]) * blend;
                acc += history_[static_cast<size_t>(base + tap) * channels + static_cast<size_t>(ch)] * weight;
            }
            frame[ch] = acc;
        }

        pos_ += step;
        ++produced;
    }

    Compact();
    if (draining_ && drainSilenceRemaining_ > 0) {
        AppendDrainSilence();
    }
    return produced;
}

void VarispeedResampler::Drain() {
    if (channels_ <= 0 || draining_) return;

    Compact();
    drainEnd_ = headFrames_;
    drainSilenceRemaining_ = kInputLookahead;
    draining_ = true;
    AppendDrainSilence();
}

bool VarispeedResampler::IsDrained() const {
    return !draining_
            || (pos_ >= static_cast<double>(drainEnd_) && drainSilenceRemaining_ == 0);
}

bool VarispeedResampler::IsIdentity() const {
    return !draining_
            && std::abs(target_ - 1.0f) < 1e-6f
            && std::abs(ratio_ - 1.0f) < 1e-6f
            && std::abs(shaped_ - 1.0f) < 1e-6f;
}

}  // namespace yuma::dsp
