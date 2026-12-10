package com.no_cap.ui.wallet

import java.util.Locale

/** "1,234 SKR". Whole tokens, with a thousands separator and no decimals. */
fun formatSkr(skr: Long): String = String.format(Locale.US, "%,d SKR", skr.coerceAtLeast(0))
