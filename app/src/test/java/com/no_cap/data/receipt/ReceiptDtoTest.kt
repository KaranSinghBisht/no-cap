package com.no_cap.data.receipt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ReceiptDtoTest {
    @Test fun prepareSubmitAndStatus() {
        val prepared = ReceiptJson.decodeFromString<PrepareResponse>(
            """{ "transaction": "AQID", "memo": "No Cap", "cluster": "devnet", "ticket": "tkt",
                "expiresAt": "2026-12-10T12:02:00Z", "warning": "devnet" }""",
        ).toPrepared()
        assertTrue(prepared.transaction.contentEquals(byteArrayOf(1, 2, 3)))
        assertEquals("No Cap", prepared.memo)
        assertEquals("devnet", prepared.cluster)
        assertEquals("tkt", prepared.ticket)

        val submitted = ReceiptJson.decodeFromString<SubmitResponse>(
            """{ "signature": "5RuqMIDDLEZsxr", "cluster": "mainnet", "explorerUrl": "https://explorer.solana.com/tx/5RuqMIDDLEZsxr" }""",
        ).toSubmitted()
        assertEquals("5RuqMIDDLEZsxr", submitted.signature)
        assertEquals("mainnet", submitted.cluster)

        assertEquals(ReceiptChainStatus.CONFIRMED, ReceiptJson.decodeFromString<StatusResponse>("""{ "status": "confirmed" }""").toStatus())
        assertEquals(ReceiptChainStatus.PENDING, ReceiptJson.decodeFromString<StatusResponse>("""{ "status": "pending" }""").toStatus())
        assertEquals(ReceiptChainStatus.FAILED, ReceiptJson.decodeFromString<StatusResponse>("""{ "status": "failed" }""").toStatus())
    }

    @Test fun aMissingWarningStillParses() {
        val prepared = ReceiptJson.decodeFromString<PrepareResponse>(
            """{ "transaction": "AQID", "memo": "No Cap", "cluster": "mainnet", "ticket": "tkt", "expiresAt": "2026-12-10T12:02:00Z" }""",
        ).toPrepared()
        assertEquals("mainnet", prepared.cluster)
    }

    @Test fun errorCodesAndABlankTransaction() {
        val limit = """{ "error": { "code": "receipt_limit", "message": "hidden" } }"""
        assertEquals("receipt_limit", (receiptFailure(429, limit) as ReceiptCallError.Coded).code)
        assertTrue(receiptFailure(401, """{ "error": { "code": "unauthorized", "message": "no" } }""") is ReceiptCallError.Unauthorized)
        assertEquals("receipts_paused", (receiptFailure(503, """{ "error": { "code": "receipts_paused", "message": "no" } }""") as ReceiptCallError.Coded).code)
        assertEquals("not_configured", (receiptFailure(503, """{ "error": { "code": "not_configured", "message": "no" } }""") as ReceiptCallError.Coded).code)
        assertEquals("bad_receipt", (receiptFailure(400, """{ "error": { "code": "bad_receipt", "message": "no" } }""") as ReceiptCallError.Coded).code)
        assertEquals("upstream", (receiptFailure(502, """{ "error": { "code": "upstream", "message": "no" } }""") as ReceiptCallError.Coded).code)
        try {
            ReceiptJson.decodeFromString<PrepareResponse>(
                """{ "transaction": "", "memo": "m", "cluster": "devnet", "ticket": "t", "expiresAt": "2026-12-10T12:02:00Z" }""",
            ).toPrepared()
            fail("blank transaction")
        } catch (e: ReceiptCallError.Coded) {
            assertEquals("bad_response", e.code)
        }
    }

    @Test fun wireRoundTripAndUnknownStatus() {
        assertTrue(decodeWire("AQID").contentEquals(byteArrayOf(1, 2, 3)))
        assertEquals("AQID", encodeWire(byteArrayOf(1, 2, 3)))
        try {
            ReceiptJson.decodeFromString<StatusResponse>("""{ "status": "later" }""").toStatus()
            fail("unknown status")
        } catch (e: ReceiptCallError.Coded) {
            assertEquals("bad_response", e.code)
        }
    }

    @Test fun prepareBodyUsesWholeDollars() {
        val body = ReceiptJson.encodeToString(
            ReceiptRequest.serializer(),
            ReceiptRequest("group", "Alpha", 12, 1380, 1266, "1d", "cap", "ab".repeat(32)),
        )
        assertTrue(body.contains("\"calls\":12"))
        assertTrue(body.contains("\"inUsd\":1380"))
        assertTrue(body.contains("\"outUsd\":1266"))
        assertFalse(body.contains("1380.0"))
        assertFalse(body.contains("1266.0"))
    }
}
