/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

#pragma once

#include <vector>

namespace yuma::dsp {

class TruePeakLimiter {
public:
    static constexpr float kAhead = 0.005f;
    static constexpr float kHold = 0.030f;
    static constexpr float kRelease = 0.160f;
    static constexpr float kEnter = 0.010f;
    static constexpr float kCeiling = 0.977f;

    void Configure(int sampleRate, int channels);
    void Reset();

    void Process(float* buffer, int frames, float volume);

    // Emits the frames still held in the lookahead delay line without new input.
    int Drain(float* out, int maxFrames, float volume);

    int Waiting() const { return waiting_; }
    bool IsActive() const { return part_ > 0.0f || since_ > 0; }

private:
    void DequePush(float value, long long index);
    void DequeExpire(long long minIndex);
    float NextGain(float least);
    float NextSmooth(float gain);
    void ClearDeque();

    int sampleRate_ = 0;
    int channels_ = 0;

    int aheadFrames_ = 0;
    int holdFrames_ = 0;
    int enterFrames_ = 0;
    int window_ = 0;
    int delayFrames_ = 0;

    float back_ = 0.0f;
    float enterStep_ = 0.0f;

    std::vector<float> delay_;
    int delayPos_ = 0;
    int waiting_ = 0;

    std::vector<float> history_;
    std::vector<float> dequeValue_;
    std::vector<long long> dequeIndex_;
    int dequeHead_ = 0;
    int dequeCount_ = 0;
    int dequeCapacity_ = 0;

    std::vector<float> average_;
    int averagePos_ = 0;
    double averageSum_ = 1.0;

    long long frame_ = 0;
    long long since_ = 0;

    float gain_ = 1.0f;
    float part_ = 0.0f;
};

}  // namespace yuma::dsp
