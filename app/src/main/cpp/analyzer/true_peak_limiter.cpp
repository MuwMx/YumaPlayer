/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

#include "true_peak_limiter.h"

#include <algorithm>
#include <cmath>

namespace yuma::dsp {

void TruePeakLimiter::Configure(int sampleRate, int channels) {
    sampleRate_ = std::max(sampleRate, 1);
    channels_ = std::max(channels, 0);
    if (channels_ <= 0) {
        Reset();
        return;
    }

    const float rate = static_cast<float>(sampleRate_);
    aheadFrames_ = std::max(1, static_cast<int>(rate * kAhead));
    holdFrames_ = static_cast<int>(rate * kHold);
    enterFrames_ = std::max(1, static_cast<int>(rate * kEnter));
    window_ = aheadFrames_ + holdFrames_ + 4;
    delayFrames_ = aheadFrames_;

    back_ = 1.0f - std::exp(-1.0f / (kRelease * static_cast<float>(std::max(sampleRate_, 1))));
    enterStep_ = 1.0f / static_cast<float>(enterFrames_);

    delay_.assign(static_cast<size_t>(delayFrames_) * static_cast<size_t>(channels_), 0.0f);
    history_.assign(static_cast<size_t>(3) * static_cast<size_t>(channels_), 0.0f);

    dequeCapacity_ = window_ + 2;
    dequeValue_.assign(static_cast<size_t>(dequeCapacity_), 1.0f);
    dequeIndex_.assign(static_cast<size_t>(dequeCapacity_), 0);

    average_.assign(static_cast<size_t>(aheadFrames_), 1.0f);
    Reset();
}

void TruePeakLimiter::Reset() {
    std::fill(delay_.begin(), delay_.end(), 0.0f);
    std::fill(history_.begin(), history_.end(), 0.0f);
    std::fill(dequeValue_.begin(), dequeValue_.end(), 1.0f);
    std::fill(dequeIndex_.begin(), dequeIndex_.end(), 0);
    std::fill(average_.begin(), average_.end(), 1.0f);

    delayPos_ = 0;
    waiting_ = 0;
    ClearDeque();
    averagePos_ = 0;
    averageSum_ = static_cast<double>(average_.size());
    frame_ = 0;
    since_ = 0;
    gain_ = 1.0f;
    part_ = 0.0f;
}

void TruePeakLimiter::ClearDeque() {
    dequeHead_ = 0;
    dequeCount_ = 0;
}

void TruePeakLimiter::DequePush(float value, long long index) {
    if (dequeCapacity_ <= 0) return;
    while (dequeCount_ > 0) {
        const int back = (dequeHead_ + dequeCount_ - 1) % dequeCapacity_;
        if (dequeValue_[static_cast<size_t>(back)] >= value) {
            --dequeCount_;
        } else {
            break;
        }
    }
    if (dequeCount_ >= dequeCapacity_) {
        dequeHead_ = (dequeHead_ + 1) % dequeCapacity_;
        --dequeCount_;
    }
    const int tail = (dequeHead_ + dequeCount_) % dequeCapacity_;
    dequeValue_[static_cast<size_t>(tail)] = value;
    dequeIndex_[static_cast<size_t>(tail)] = index;
    ++dequeCount_;
}

void TruePeakLimiter::DequeExpire(long long minIndex) {
    while (dequeCount_ > 0
            && dequeIndex_[static_cast<size_t>(dequeHead_)] < minIndex) {
        dequeHead_ = (dequeHead_ + 1) % dequeCapacity_;
        --dequeCount_;
    }
}

float TruePeakLimiter::NextGain(float least) {
    if (least < gain_) {
        gain_ = least;
    } else {
        float next = gain_ + (least - gain_) * back_;
        if (std::abs(next - least) < 1e-6f) next = least;
        gain_ = next;
    }
    return gain_;
}

float TruePeakLimiter::NextSmooth(float gain) {
    if (average_.empty()) return gain;
    averageSum_ += static_cast<double>(gain) - static_cast<double>(average_[static_cast<size_t>(averagePos_)]);
    average_[static_cast<size_t>(averagePos_)] = gain;
    ++averagePos_;
    if (averagePos_ >= static_cast<int>(average_.size())) averagePos_ = 0;
    return static_cast<float>(averageSum_ / static_cast<double>(average_.size()));
}

void TruePeakLimiter::Process(float* buffer, int frames, float volume) {
    if (buffer == nullptr || frames <= 0 || channels_ <= 0) return;

    const float most = kCeiling / std::max(volume, 1e-3f);
    const float inv16 = 1.0f / 16.0f;

    for (int frame = 0; frame < frames; ++frame) {
        float* sample = buffer + static_cast<size_t>(frame) * static_cast<size_t>(channels_);

        float peak = 0.0f;
        for (int ch = 0; ch < channels_; ++ch) {
            const float x = sample[ch];
            float* hist = &history_[static_cast<size_t>(ch) * 3];
            const float a = hist[0];
            const float b = hist[1];
            const float c = hist[2];
            const float between = (9.0f * (b + c) - a - x) * inv16;
            peak = std::max(peak, std::max(std::abs(x), std::abs(between)));
            hist[0] = b;
            hist[1] = c;
            hist[2] = x;
        }

        const float needed = peak > most ? most / peak : 1.0f;
        DequePush(needed, frame_);
        DequeExpire(frame_ - window_ + 1);
        const float least = dequeCount_ > 0
                ? dequeValue_[static_cast<size_t>(dequeHead_)]
                : 1.0f;

        const float gain = NextGain(least);
        const float smooth = NextSmooth(gain);

        if (since_ > aheadFrames_ && part_ < 1.0f) {
            part_ += enterStep_;
            if (part_ > 1.0f) part_ = 1.0f;
        }

        for (int ch = 0; ch < channels_; ++ch) {
            const size_t index = static_cast<size_t>(delayPos_) * static_cast<size_t>(channels_)
                    + static_cast<size_t>(ch);
            const float delayed = delay_[index];
            const float x = sample[ch];
            delay_[index] = x;

            const float dry = x * volume;
            const float late = delayed * smooth * volume;
            sample[ch] = (part_ >= 1.0f) ? late : dry + (late - dry) * part_;
        }

        ++delayPos_;
        if (delayPos_ >= delayFrames_) delayPos_ = 0;
        if (waiting_ < delayFrames_) ++waiting_;

        ++frame_;
        ++since_;
    }
}

int TruePeakLimiter::Drain(float* out, int maxFrames, float volume) {
    if (out == nullptr || maxFrames <= 0 || channels_ <= 0 || waiting_ <= 0) return 0;

    const int count = std::min(maxFrames, waiting_);
    for (int frame = 0; frame < count; ++frame) {
        DequePush(1.0f, frame_);
        DequeExpire(frame_ - window_ + 1);
        const float least = dequeCount_ > 0
                ? dequeValue_[static_cast<size_t>(dequeHead_)]
                : 1.0f;

        const float gain = NextGain(least);
        const float smooth = NextSmooth(gain);

        if (since_ > aheadFrames_ && part_ < 1.0f) {
            part_ += enterStep_;
            if (part_ > 1.0f) part_ = 1.0f;
        }

        float* sample = out + static_cast<size_t>(frame) * static_cast<size_t>(channels_);
        for (int ch = 0; ch < channels_; ++ch) {
            const size_t index = static_cast<size_t>(delayPos_) * static_cast<size_t>(channels_)
                    + static_cast<size_t>(ch);
            const float delayed = delay_[index];
            delay_[index] = 0.0f;
            const float late = delayed * smooth * volume;
            sample[ch] = (part_ >= 1.0f) ? late : late * part_;
        }

        ++delayPos_;
        if (delayPos_ >= delayFrames_) delayPos_ = 0;
        --waiting_;
        ++frame_;
        ++since_;
    }

    if (waiting_ <= 0) {
        waiting_ = 0;
        since_ = 0;
        frame_ = 0;
        gain_ = 1.0f;
        part_ = 0.0f;
        ClearDeque();
        std::fill(average_.begin(), average_.end(), 1.0f);
        averagePos_ = 0;
        averageSum_ = static_cast<double>(average_.size());
    }
    return count;
}

}  // namespace yuma::dsp
