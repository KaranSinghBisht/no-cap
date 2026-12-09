package com.no_cap.tools.sample

import com.no_cap.tools.DAY
import com.no_cap.tools.HOUR
import com.no_cap.tools.Window
import com.no_cap.tools.coingecko.CoinGeckoClient
import com.no_cap.tools.coingecko.Frame
import com.no_cap.tools.coingecko.Ohlcv

/** Fetches the real candles each rule needs and runs its detector. */
class Finders(private val client: CoinGeckoClient, private val window: Window) {
    fun earlyBird(rule: EarlyBirdRule) = Finder { c ->
        val minute = Ohlcv.fetch(client, c.mint, Frame.MINUTE, c.createdAt + HOUR, 100)
        rule.detect(minute, c.createdAt)
    }

    fun pumpChaser(rule: PumpChaserRule) = Finder { c ->
        val h = Ohlcv.history(client, c.mint, Frame.MINUTE, c.createdAt + DAY, c.createdAt / 60 * 60, 2)
        rule.detect(h.candles, c.createdAt)
    }

    fun volumeWatch(rule: VolumeWatchRule) = Finder { c ->
        val want = maxOf(c.createdAt, window.from - rule.quietHours * HOUR)
        val h = Ohlcv.history(client, c.mint, Frame.HOUR, window.to, want, 3)
        rule.detect(h.candles, c.createdAt, h.coveredFrom)
    }
}
