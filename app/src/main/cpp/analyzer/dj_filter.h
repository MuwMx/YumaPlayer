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

#pragma once

#include <cstdint>
#include <cmath>
#include <algorithm>

namespace yuma::dsp {

    constexpr int kFilterHeaderDoubles = 8;
    constexpr int kFilterChannelDoubles = 12;
    constexpr int kControlBlockFrames = 32;
    constexpr double kLimiterCeiling = 0.977;

    struct BiquadState {
        double x1 = 0.0, x2 = 0.0;
        double y1 = 0.0, y2 = 0.0;

        void Reset() { x1 = x2 = y1 = y2 = 0.0; }

        inline double Process(const double* c, double in) {
            double out = c[0] * in + c[1] * x1 + c[2] * x2 - c[3] * y1 - c[4] * y2;
            x2 = x1;
            x1 = in;
            y2 = y1;
            y1 = out;
            return out;
        }
    };

} // namespace yuma::dsp
