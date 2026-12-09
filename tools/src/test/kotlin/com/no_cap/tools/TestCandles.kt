package com.no_cap.tools

import com.no_cap.core.grade.Candle

/** Synthetic candle helpers shared by the tests. */
fun candle(t: Long, close: Double = 1.0, volume: Double = 0.0, open: Double = close) =
    Candle(t, open, maxOf(open, close), minOf(open, close), close, volume)
