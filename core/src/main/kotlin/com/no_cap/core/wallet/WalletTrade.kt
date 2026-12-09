package com.no_cap.core.wallet

import java.time.Instant

enum class Side { BUY, SELL }

/**
 * One trade, mirroring the server's `/v1/wallet/trades`. [usd] is the fiat value of the swap
 * (the price the user paid or received), and [tokenAmount] is how many tokens moved.
 */
data class WalletTrade(
    val tx: String,
    val at: Instant,
    val side: Side,
    val mint: String,
    val tokenAmount: Double,
    val usd: Double,
)
