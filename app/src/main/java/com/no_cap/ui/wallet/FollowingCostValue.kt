package com.no_cap.ui.wallet

/**
 * What [tokens] of a mint are worth now: paper = tokens × [priceUsd], then the pool haircut when
 * liquidity is known (paper × q ÷ (q + paper), q = liquidity ÷ 2). Unknown liquidity keeps paper.
 */
object FollowingCostValue {
    fun holdingUsd(tokens: Double, priceUsd: Double?, liquidityUsd: Double?): Double? {
        if (priceUsd == null) return null
        val paper = tokens * priceUsd
        val q = liquidityUsd?.div(2.0)
        return if (q != null) sellable(paper, q) else paper
    }

    private fun sellable(paper: Double, q: Double): Double = if (q <= 0.0) 0.0 else paper * q / (q + paper)
}