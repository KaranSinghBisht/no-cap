package com.no_cap.data.auth

import com.no_cap.core.wallet.Side
import com.no_cap.data.api.ApiError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.Instant

class AuthMappingTest {
    @Test fun startFieldsAndAddress() {
        val start = AuthJson.decodeFromString<StartResponse>(
            """{ "domain": "nocap.app", "statement": "Sign in to No Cap.", "uri": "https://nocap.app",
                "version": "1", "chainId": "mainnet", "nonce": "n", "issuedAt": "2026-12-10T00:00:00Z",
                "expirationTime": "2026-12-10T00:05:00Z", "message": "full text",
                "notBefore": "2026-12-10T00:00:00Z", "requestId": "r", "resources": ["https://nocap.app"] }""",
        ).toAuthStart()
        assertEquals("nocap.app", start.domain)
        assertEquals("Sign in to No Cap.", start.statement)
        assertEquals("https://nocap.app", start.uri)
        assertEquals("1", start.version)
        assertEquals("mainnet", start.chainId)
        assertEquals("n", start.nonce)
        assertEquals("2026-12-10T00:00:00Z", start.issuedAt)
        assertEquals("2026-12-10T00:05:00Z", start.expirationTime)
        assertEquals("2026-12-10T00:00:00Z", start.notBefore)
        assertEquals("r", start.requestId)
        assertEquals(listOf("https://nocap.app"), start.resources)
    }

    @Test fun verifySessionAndTrades() {
        val session = AuthJson.decodeFromString<VerifyResponse>("""{ "token": "v1.abc.def", "expiresAt": 1700000000 }""").toSession()
        assertEquals("v1.abc.def", session.token)
        assertEquals(1700000000L, session.expiresAt)

        val page = AuthJson.decodeFromString<TradesResponse>(
            """{ "address": "ADDR", "from": 1, "to": 2, "truncated": true, "skipped": 3, "trades": [
                { "tx": "buy1", "at": 1700000000, "side": "buy", "mint": "MINT", "tokenAmount": "1.5", "usd": 10.0 },
                { "tx": "sell1", "at": 1700000060, "side": "sell", "mint": "MINT", "tokenAmount": "2", "usd": 4.25 } ] }""",
        ).toTrades()
        assertTrue(page.truncated)
        assertEquals(3, page.skipped)
        assertEquals(Side.BUY, page.trades[0].side)
        assertEquals(1.5, page.trades[0].tokenAmount, 0.0)
        assertEquals(Instant.ofEpochSecond(1700000000), page.trades[0].at)
        assertEquals(Side.SELL, page.trades[1].side)
        assertEquals(4.25, page.trades[1].usd, 0.0)
    }

    @Test fun sampleWalletKeepsTheRuleAndTheTrades() {
        val page = AuthJson.decodeFromString<SampleWalletResponse>(
            """{ "sample": true, "rule": "Among Solana pools created in the last 48 hours, this wallet bought the most.",
                "pickedAt": 1700000000, "address": "7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU",
                "from": 1, "to": 2, "truncated": false, "skipped": 1, "trades": [
                { "tx": "buy1", "at": 1700000000, "side": "buy", "mint": "MINT", "tokenAmount": "1.5", "usd": 10.0 } ] }""",
        ).toSample()
        assertTrue(page.trades.address == page.address)
        assertEquals("Among Solana pools created in the last 48 hours, this wallet bought the most.", page.rule)
        assertEquals("7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU", page.address)
        assertEquals(1700000000L, page.pickedAt)
        assertEquals(1, page.trades.skipped)
        assertEquals(Side.BUY, page.trades.trades[0].side)
        assertEquals(1.5, page.trades.trades[0].tokenAmount, 0.0)
        assertEquals(Instant.ofEpochSecond(1700000000), page.trades.trades[0].at)
        assertBadSample(SampleWalletResponse(false, "r", 1, "a", 1, 2))
        assertBadSample(SampleWalletResponse(true, " ", 1, "a", 1, 2))
    }

    private fun assertBadSample(dto: SampleWalletResponse) {
        try {
            dto.toSample()
            fail()
        } catch (e: ApiError.BadResponse) {
            assertEquals("Unexpected answer from the server", e.message)
        }
    }

    @Test fun badTradeIsABadResponse() {
        val dto = AuthJson.decodeFromString<TradeDto>(
            """{ "tx": "t", "at": 1, "side": "hold", "mint": "M", "tokenAmount": "1", "usd": 1.0 }""",
        )
        try {
            dto.toTrade()
            fail()
        } catch (e: ApiError.BadResponse) {
            assertEquals("Unexpected answer from the server", e.message)
        }
        try {
            dto.copy(side = "buy", tokenAmount = "nope").toTrade()
            fail()
        } catch (e: ApiError.BadResponse) {
            assertEquals("Unexpected answer from the server", e.message)
        }
    }

    @Test fun base64OfTheSignedBytes() {
        assertEquals("aGk=", "hi".encodeToByteArray().toAuthBase64())
        assertEquals("+/8A", byteArrayOf(0xfb.toByte(), 0xff.toByte(), 0x00).toAuthBase64())
        val json = verifyJson("ADDR", "hi".encodeToByteArray(), byteArrayOf(0xfb.toByte(), 0xff.toByte(), 0x00))
        assertEquals("""{"address":"ADDR","signedMessage":"aGk=","signature":"+/8A"}""", json)
    }

    @Test fun unauthorizedStatusKeepsTheCodeOnly() {
        val body = """{ "error": { "code": "bad_signature", "message": "Invalid signature." } }"""
        val error = errorFor(401, body)
        assertTrue(error is ApiError.Unauthorized)
        assertEquals("bad_signature", (error as ApiError.Unauthorized).code)
        assertEquals("Signature rejected.", error.message)
        assertNull(unauthorizedCode("not json"))
        assertTrue(errorFor(401, "not json") is ApiError.Unauthorized)
        assertNull((errorFor(401, "not json") as ApiError.Unauthorized).code)
        assertEquals("Expired.", (errorFor(401, """{ "error": { "code": "expired" } }""") as ApiError).message)
        assertTrue(errorFor(500, "") is ApiError.Server)
        assertNull(errorFor(200, ""))
    }
}
