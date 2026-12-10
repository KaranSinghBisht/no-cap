package com.no_cap.ui.receipt

import com.no_cap.ui.wallet.WalletFault
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class ReceiptCopyTest {
    @Test fun aShortSignatureAndAStaleLine() {
        assertEquals("5Ruq…Zsxr", ReceiptCopy.shortSignature("5RuqMIDDLEZsxr"))
        assertEquals(
            "stamped Dec 10: $1,380 → $1,267",
            ReceiptCopy.stampedLine(Instant.parse("2026-12-10T12:00:00Z"), 1380, 1267, ZoneOffset.UTC),
        )
    }

    @Test fun aDeclineUsesTheWalletSentence() {
        assertEquals(WalletFault.Declined().message, ReceiptCopy.DECLINED)
        assertEquals(ReceiptCopy.DECLINED, ReceiptCopy.message(WalletFault.Declined(), ReceiptStage.PREPARE))
    }
}
