/*
 * Copyright (C) 2026 MuwMix <https://github.com/MuwMx> (YumaPlayer)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

//
// Created by muwmix on 11/10/26.
//
#include "dj_filter.h"

#include <jni.h>
#include <cstdint>
#include <cmath>
#include <algorithm>
#include <cstring>

namespace yuma::dsp {

    constexpr double kPi = 3.14159265358979323846;
    constexpr double kButterworthQ = 0.70710678;
    constexpr double kSweepMinHz = 30.0;
    constexpr double kSweepMaxLpHz = 20000.0;
    constexpr double kSweepMaxHpHz = 18000.0;
    constexpr double kCutoffMinHz = 20.0;
    constexpr int kMaxInlineChannels = 64;

    static_assert(sizeof(BiquadState) == 4 * sizeof(double), "BiquadState layout must be 4 doubles");

    struct SvfCoeffs {
        double a1 = 0.0;
        double a2 = 0.0;
        double a3 = 0.0;
        double k = 0.0;
    };

    inline double FlushDenormal(double v) {
        return std::abs(v) < 1e-18 ? 0.0 : v;
    }

    inline double Sanitize(double v) {
        return std::isfinite(v) ? v : 0.0;
    }

    inline double Smoothstep(double t) {
        double x = std::clamp(t, 0.0, 1.0);
        return x * x * (3.0 - 2.0 * x);
    }

    inline void ComputeLowShelf(double* c, double db, int sample_rate) {
        double amplitude = std::clamp(std::pow(10.0, db / 20.0), 0.001, 4.0);
        double shelf_a = std::sqrt(amplitude);
        double w0 = 2.0 * kPi * 200.0 / sample_rate;
        double cos_w0 = std::cos(w0);
        double alpha = std::sin(w0) / 2.0 * std::sqrt((shelf_a + 1.0 / shelf_a) * 0.0 + 2.0);
        double blend = 2.0 * std::sqrt(shelf_a) * alpha;
        double a0 = (shelf_a + 1.0) + (shelf_a - 1.0) * cos_w0 + blend;
        c[0] = (shelf_a * ((shelf_a + 1.0) - (shelf_a - 1.0) * cos_w0 + blend)) / a0;
        c[1] = (2.0 * shelf_a * ((shelf_a - 1.0) - (shelf_a + 1.0) * cos_w0)) / a0;
        c[2] = (shelf_a * ((shelf_a + 1.0) - (shelf_a - 1.0) * cos_w0 - blend)) / a0;
        c[3] = (-2.0 * ((shelf_a - 1.0) + (shelf_a + 1.0) * cos_w0)) / a0;
        c[4] = ((shelf_a + 1.0) + (shelf_a - 1.0) * cos_w0 - blend) / a0;
    }

    inline void ComputeSvf(SvfCoeffs& c, double hz, double q, double sr) {
        double g = std::tan(kPi * hz / sr);
        c.k = 1.0 / q;
        c.a1 = 1.0 / (1.0 + g * (g + c.k));
        c.a2 = g * c.a1;
        c.a3 = g * c.a2;
    }

    inline double ComputeQSweep(double fc, bool highpass) {
        double t;
        if (highpass) {
            t = std::log(std::max(fc, kSweepMinHz) / kSweepMinHz) /
                std::log(kSweepMaxHpHz / kSweepMinHz);
        } else {
            t = std::log(kSweepMaxLpHz / std::max(fc, 1.0)) /
                std::log(kSweepMaxLpHz / kSweepMinHz);
        }
        t = std::clamp(t, 0.0, 1.0);
        return kButterworthQ + (2.0 - kButterworthQ) * 0.5 * (1.0 - std::cos(2.0 * kPi * t));
    }

    struct SvfOutputs {
        double v1;
        double v2;
    };

    inline SvfOutputs ProcessSvfCore(const SvfCoeffs& c, double in, double& ic1eq, double& ic2eq) {
        double v3 = in - ic2eq;
        double v1 = c.a1 * ic1eq + c.a2 * v3;
        double v2 = ic2eq + c.a2 * ic1eq + c.a3 * v3;
        ic1eq = FlushDenormal(2.0 * v1 - ic1eq);
        ic2eq = FlushDenormal(2.0 * v2 - ic2eq);
        return {v1, v2};
    }

    inline double ProcessSvfLow(const SvfCoeffs& c, double in, double& ic1eq, double& ic2eq) {
        return ProcessSvfCore(c, in, ic1eq, ic2eq).v2;
    }

    inline double ProcessSvfHigh(const SvfCoeffs& c, double in, double& ic1eq, double& ic2eq) {
        SvfOutputs o = ProcessSvfCore(c, in, ic1eq, ic2eq);
        return in - c.k * o.v1 - o.v2;
    }

    inline double ProcessShelf(BiquadState* sh, const double* coeff, double in) {
        double out = sh->Process(coeff, in);
        sh->x1 = FlushDenormal(sh->x1);
        sh->x2 = FlushDenormal(sh->x2);
        sh->y1 = FlushDenormal(sh->y1);
        sh->y2 = FlushDenormal(sh->y2);
        return out;
    }

    inline double SmoothLogHertz(double current, double target, double alpha,
                                 double min_hz, double max_hz) {
        double tgt = std::clamp(target, min_hz, max_hz);
        double cur = current > 0.0 ? std::clamp(current, min_hz, max_hz) : tgt;
        double log_cur = std::log(cur);
        double log_tgt = std::log(tgt);
        double next = std::exp(log_cur + (log_tgt - log_cur) * alpha);
        return std::clamp(next, min_hz, max_hz);
    }

    template <int Encoding>
    inline double ReadSample(const uint8_t* base, int idx) {
        if constexpr (Encoding == 2) {
            return static_cast<double>(reinterpret_cast<const int16_t*>(base)[idx]) / 32768.0;
        } else {
            return static_cast<double>(reinterpret_cast<const float*>(base)[idx]);
        }
    }

    template <int Encoding>
    inline void WriteSample(uint8_t* base, int idx, double s) {
        if constexpr (Encoding == 2) {
            long v = std::clamp(std::lrint(s * 32767.0), -32768L, 32767L);
            reinterpret_cast<int16_t*>(base)[idx] = static_cast<int16_t>(v);
        } else {
            reinterpret_cast<float*>(base)[idx] = static_cast<float>(s);
        }
    }

    template <int Encoding>
    void ProcessBufferImpl(
            const uint8_t* in_bytes,
            uint8_t* out_bytes,
            int frames,
            int channels,
            int sample_rate,
            double cutoff_hz,
            double high_pass_hz,
            double bass_db,
            double gain,
            double* state_ptr
    ) {
        constexpr int kBytesPerSample = (Encoding == 2) ? 2 : 4;
        auto copy_raw = [&]() {
            std::memcpy(out_bytes, in_bytes,
                        static_cast<size_t>(frames) * static_cast<size_t>(channels) *
                        kBytesPerSample);
        };

        const bool lp_active = cutoff_hz < 20000.0;
        const bool hp_active = high_pass_hz > 30.0;
        const bool shelf_active = std::abs(bass_db) >= 0.01;
        const bool gain_active = std::abs(gain - 1.0) >= 1e-4;
        const bool target_active = lp_active || hp_active || shelf_active || gain_active;
        const int target_mode = (lp_active ? 1 : 0) | (hp_active ? 2 : 0);

        const int sr_int = sample_rate > 0 ? sample_rate : 48000;
        const double sr = static_cast<double>(sr_int);
        const double min_hz = kCutoffMinHz;
        const double max_hz = sr * 0.45;
        const double target_lp_hz = std::clamp(cutoff_hz, min_hz, max_hz);
        const double target_hp_hz = std::clamp(high_pass_hz, min_hz, max_hz);
        const double target_bypass = target_active ? 0.0 : 1.0;

        auto reset_svf_states = [&]() {
            for (int ch = 0; ch < channels; ++ch) {
                double* ch_state = state_ptr + kFilterHeaderDoubles + ch * kFilterChannelDoubles;
                for (int i = 0; i < 8; ++i) ch_state[i] = 0.0;
            }
        };

        auto reset_all_channel_states = [&]() {
            for (int ch = 0; ch < channels; ++ch) {
                double* ch_state = state_ptr + kFilterHeaderDoubles + ch * kFilterChannelDoubles;
                for (int i = 0; i < kFilterChannelDoubles; ++i) ch_state[i] = 0.0;
            }
        };

        double initialized = state_ptr[0];
        double smoothed_lp_hz = state_ptr[1];
        double smoothed_hp_hz = state_ptr[2];
        double smoothed_bass_db = state_ptr[3];
        double smoothed_gain = state_ptr[4];
        double bypass_mix = state_ptr[5];
        int active_mode = static_cast<int>(state_ptr[6]);
        double limiter_env = state_ptr[7];

        if (initialized == 0.0) {
            reset_all_channel_states();
            smoothed_lp_hz = target_lp_hz;
            smoothed_hp_hz = target_hp_hz;
            smoothed_bass_db = bass_db;
            smoothed_gain = gain;
            bypass_mix = target_bypass;
            active_mode = target_mode;
            limiter_env = 0.0;
            initialized = 1.0;
        }

        if (!target_active && bypass_mix >= 1.0 - 1e-6) {
            reset_all_channel_states();
            limiter_env = 0.0;
            bypass_mix = 1.0;
            active_mode = 0;

            state_ptr[0] = 1.0;
            state_ptr[1] = smoothed_lp_hz;
            state_ptr[2] = smoothed_hp_hz;
            state_ptr[3] = smoothed_bass_db;
            state_ptr[4] = smoothed_gain;
            state_ptr[5] = bypass_mix;
            state_ptr[6] = static_cast<double>(active_mode);
            state_ptr[7] = limiter_env;
            copy_raw();
            return;
        }

        if (target_active && active_mode != target_mode) {
            reset_svf_states();
            active_mode = target_mode;
        }

        if (bypass_mix >= 1.0 - 1e-6 && target_active) {
            reset_all_channel_states();
            limiter_env = 0.0;
            smoothed_lp_hz = target_lp_hz;
            smoothed_hp_hz = target_hp_hz;
        }

        double prev_gain = smoothed_gain;
        double prev_wet_w = 1.0 - Smoothstep(bypass_mix);
        const double release_coeff = 1.0 - std::exp(-1.0 / (0.080 * sr));
        const bool run_lp = (active_mode & 1) != 0;
        const bool run_hp = (active_mode & 2) != 0;

        int frame = 0;
        while (frame < frames) {
            const int n = std::min(kControlBlockFrames, frames - frame);
            const double alpha = 1.0 - std::exp(-static_cast<double>(n) / (0.004 * sr));
            const double alpha_bypass = 1.0 - std::exp(-static_cast<double>(n) / (0.005 * sr));

            smoothed_lp_hz = SmoothLogHertz(smoothed_lp_hz, target_lp_hz, alpha, min_hz, max_hz);
            smoothed_hp_hz = SmoothLogHertz(smoothed_hp_hz, target_hp_hz, alpha, min_hz, max_hz);
            smoothed_bass_db += (bass_db - smoothed_bass_db) * alpha;
            smoothed_gain += (gain - smoothed_gain) * alpha;
            bypass_mix += (target_bypass - bypass_mix) * alpha_bypass;
            bypass_mix = std::clamp(bypass_mix, 0.0, 1.0);

            const double lp_hz = std::clamp(smoothed_lp_hz, min_hz, max_hz);
            const double hp_hz = std::clamp(smoothed_hp_hz, min_hz, max_hz);

            SvfCoeffs lp_c1, lp_c2, hp_c1, hp_c2;
            if (run_lp) {
                ComputeSvf(lp_c1, lp_hz, kButterworthQ, sr);
                ComputeSvf(lp_c2, lp_hz, ComputeQSweep(lp_hz, false), sr);
            }
            if (run_hp) {
                ComputeSvf(hp_c1, hp_hz, kButterworthQ, sr);
                ComputeSvf(hp_c2, hp_hz, ComputeQSweep(hp_hz, true), sr);
            }

            const bool apply_shelf = std::abs(smoothed_bass_db) >= 0.001;
            double shelf_coeff[5];
            if (apply_shelf) {
                ComputeLowShelf(shelf_coeff, smoothed_bass_db, sr_int);
            } else {
                for (int ch = 0; ch < channels; ++ch) {
                    double* ch_state = state_ptr + kFilterHeaderDoubles + ch * kFilterChannelDoubles;
                    for (int i = 8; i < 12; ++i) ch_state[i] = 0.0;
                }
            }

            const double new_wet_w = 1.0 - Smoothstep(bypass_mix);
            const double g_start = prev_gain;
            const double g_delta = (smoothed_gain - prev_gain) / static_cast<double>(n);
            const double w_start = prev_wet_w;
            const double w_delta = (new_wet_w - prev_wet_w) / static_cast<double>(n);

            for (int i = 0; i < n; ++i) {
                const double g = g_start + g_delta * static_cast<double>(i + 1);
                const double wet_w = w_start + w_delta * static_cast<double>(i + 1);
                const int frame_idx = frame + i;

                double frame_out[kMaxInlineChannels];
                double frame_peak = 0.0;

                for (int ch = 0; ch < channels; ++ch) {
                    const int sample_idx = frame_idx * channels + ch;
                    const double dry = Sanitize(ReadSample<Encoding>(in_bytes, sample_idx));
                    double sample = dry;
                    double* ch_state = state_ptr + kFilterHeaderDoubles + ch * kFilterChannelDoubles;

                    if (run_lp) {
                        sample = ProcessSvfLow(lp_c1, sample, ch_state[0], ch_state[1]);
                        sample = ProcessSvfLow(lp_c2, sample, ch_state[2], ch_state[3]);
                    }
                    if (run_hp) {
                        sample = ProcessSvfHigh(hp_c1, sample, ch_state[4], ch_state[5]);
                        sample = ProcessSvfHigh(hp_c2, sample, ch_state[6], ch_state[7]);
                    }
                    if (apply_shelf) {
                        auto* sh = reinterpret_cast<BiquadState*>(&ch_state[8]);
                        sample = ProcessShelf(sh, shelf_coeff, sample);
                    }
                    sample *= g;

                    double mixed = Sanitize(dry * (1.0 - wet_w) + sample * wet_w);
                    frame_out[ch] = mixed;
                    frame_peak = std::max(frame_peak, std::abs(mixed));
                }

                if (frame_peak > limiter_env) {
                    limiter_env = frame_peak;
                } else {
                    limiter_env += (frame_peak - limiter_env) * release_coeff;
                }
                limiter_env = FlushDenormal(Sanitize(limiter_env));

                const double lim_gain =
                        limiter_env > kLimiterCeiling ? (kLimiterCeiling / limiter_env) : 1.0;

                for (int ch = 0; ch < channels; ++ch) {
                    const int sample_idx = frame_idx * channels + ch;
                    WriteSample<Encoding>(out_bytes, sample_idx, Sanitize(frame_out[ch] * lim_gain));
                }
            }

            prev_gain = smoothed_gain;
            prev_wet_w = new_wet_w;
            frame += n;
        }

        if (!target_active && bypass_mix >= 1.0 - 1e-6) {
            reset_all_channel_states();
            limiter_env = 0.0;
            bypass_mix = 1.0;
            active_mode = 0;
        }

        state_ptr[0] = 1.0;
        state_ptr[1] = smoothed_lp_hz;
        state_ptr[2] = smoothed_hp_hz;
        state_ptr[3] = smoothed_bass_db;
        state_ptr[4] = smoothed_gain;
        state_ptr[5] = bypass_mix;
        state_ptr[6] = static_cast<double>(active_mode);
        state_ptr[7] = limiter_env;
    }

} // namespace yuma::dsp

extern "C" {

JNIEXPORT void JNICALL
Java_re_muwmix_yuma_audiodsp_DjFilterAudioProcessor_processDirectBufferNative(
        JNIEnv* env,
        jobject /* clazz */,
        jobject input_buf,
        jint input_pos,
        jobject output_buf,
        jint output_pos,
        jint frames,
        jint channels,
        jint encoding,
        jint sample_rate,
        jdouble cutoff_hz,
        jdouble high_pass_hz,
        jdouble bass_db,
        jdouble gain,
        jdoubleArray filter_state_array
) {
    if (frames <= 0 || channels <= 0) return;
    if (input_buf == nullptr || output_buf == nullptr || filter_state_array == nullptr) return;

    auto* in_raw = static_cast<const uint8_t*>(env->GetDirectBufferAddress(input_buf));
    auto* out_raw = static_cast<uint8_t*>(env->GetDirectBufferAddress(output_buf));
    if (in_raw == nullptr || out_raw == nullptr) return;

    auto* in_bytes = in_raw + input_pos;
    auto* out_bytes = out_raw + output_pos;

    const int bytes_per_sample = encoding == 2 ? 2 : (encoding == 4 ? 4 : 0);
    if (bytes_per_sample == 0) return;

    auto copy_raw = [&]() {
        std::memcpy(out_bytes, in_bytes,
                    static_cast<size_t>(frames) * static_cast<size_t>(channels) *
                    static_cast<size_t>(bytes_per_sample));
    };

    const jsize required_state =
            yuma::dsp::kFilterHeaderDoubles + channels * yuma::dsp::kFilterChannelDoubles;
    if (env->GetArrayLength(filter_state_array) < required_state) {
        copy_raw();
        return;
    }
    if (channels > yuma::dsp::kMaxInlineChannels) {
        copy_raw();
        return;
    }

    jdouble* state_ptr = env->GetDoubleArrayElements(filter_state_array, nullptr);
    if (state_ptr == nullptr) {
        copy_raw();
        return;
    }

    if (encoding == 2) {
        yuma::dsp::ProcessBufferImpl<2>(
                in_bytes, out_bytes, frames, channels, sample_rate,
                cutoff_hz, high_pass_hz, bass_db, gain, state_ptr);
    } else {
        yuma::dsp::ProcessBufferImpl<4>(
                in_bytes, out_bytes, frames, channels, sample_rate,
                cutoff_hz, high_pass_hz, bass_db, gain, state_ptr);
    }

    env->ReleaseDoubleArrayElements(filter_state_array, state_ptr, 0);
}

} // extern "C"
