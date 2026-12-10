package com.no_cap.core.extract

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Every post below was written for this test. The addresses are random 32-byte values. */
class ExtractorTest {
    private val a0 = "6ehtMhqDCnzFoC4G6G4VotG2yG6STng7aA9jXqE2su2R"
    private val a1 = "Bsn97M6FLESp8CjEb5q1S2vKTk14vKyKo6M91VwMfPPN"
    private val a2 = "AYCPkMsLx9L4YwPsWd5kGxMe8NZMMF4gMvs71nkrCbjd"
    private val leadingOnes = "11JkhTa4DjBFAdMjd8NjdBsMMS56WDdFee72tonL3sS" // 32 bytes with two leading zero bytes
    private val short31 = "2QyRsAmTCDV8Su3bHEnvoMWyKzU56cx8LMuL1oKS4Xr" // decodes to 31 bytes
    private val long33 = "JuXDdKW3GgzFXYbyTJU9ka4iPdAx1Ua54oc8U6oDjfqa" // 44 chars, decodes to 33 bytes

    private fun post(text: String, links: List<String> = emptyList(), code: List<String> = emptyList()) =
        Post(1, 1, Instant.EPOCH, null, text, links, code)

    private fun candidates(text: String, links: List<String> = emptyList(), code: List<String> = emptyList()) =
        Extractor.extract(post(text, links, code)).candidates

    @Test
    fun `every link type gives its address and hint`() {
        val cases = listOf(
            "pump.fun/coin/$a0" to Hint.TOKEN,
            "https://birdeye.so/token/$a0?chain=solana" to Hint.TOKEN,
            "https://gmgn.ai/sol/token/$a0" to Hint.TOKEN,
            "https://solscan.io/token/$a0" to Hint.TOKEN,
            "https://jup.ag/tokens/$a0" to Hint.TOKEN,
            "https://www.dexscreener.com/solana/$a0" to Hint.POOL,
            "http://geckoterminal.com/solana/pools/$a0" to Hint.POOL,
            "https://axiom.trade/meme/$a0?chain=sol" to Hint.POOL,
            "https://photon-sol.tinyastro.io/en/lp/$a0" to Hint.POOL,
        )
        for ((url, hint) in cases) {
            assertEquals(listOf(Candidate(a0, hint)), candidates("", links = listOf(url)), "as link: $url")
            assertEquals(listOf(Candidate(a0, hint)), candidates("new gem $url."), "in text: $url")
        }
    }

    @Test
    fun `trailing punctuation and parentheses are dropped`() {
        assertEquals(listOf(Candidate(a0, Hint.TOKEN)), candidates("(see https://pump.fun/coin/$a0)!"))
    }

    @Test
    fun `transaction and account links give nothing even when they hold an address`() {
        val ignored = listOf(
            "https://solscan.io/tx/$a0",
            "https://solscan.io/account/$a0",
            "https://explorer.solana.com/tx/$a0",
            "https://explorer.solana.com/address/$a0",
            "https://solana.fm/tx/$a0",
        )
        for (url in ignored) {
            assertTrue(candidates("look $url now").isEmpty(), "text: $url")
            assertTrue(candidates("", links = listOf(url)).isEmpty(), "link: $url")
            assertTrue(candidates("x", code = listOf(url)).isEmpty(), "code: $url")
        }
        assertEquals(listOf(Candidate(a1, Hint.UNKNOWN)), candidates("buy $a1 see https://solscan.io/tx/$a0"))
        assertEquals(listOf(Candidate(a1, Hint.UNKNOWN)), candidates("https://solscan.io/tx/$a0 then $a1"))
        assertEquals(listOf(Candidate(a0, Hint.UNKNOWN)), candidates("https://solana.fm/address/$a0"))
    }

    @Test
    fun `addresses inside t me and x links are taken`() {
        assertEquals(listOf(Candidate(a0, Hint.UNKNOWN)), candidates("https://t.me/$a0"))
        assertEquals(listOf(Candidate(a0, Hint.UNKNOWN)), candidates("", links = listOf("https://t.me/$a0")))
        assertEquals(listOf(Candidate(a0, Hint.UNKNOWN)), candidates("https://x.com/someone/status/1?ref=$a0"))
        assertEquals(listOf(Candidate(a0, Hint.UNKNOWN)), candidates("https://twitter.com/$a0"))
    }

    @Test
    fun `bot referral links and other trading urls yield the mint`() {
        val cases = listOf(
            "https://t.me/SomeBot?start=ref_abc_ca_$a0",
            "https://t.me/SomeBot?start=r-user-$a0",
            "https://gmgn.ai/sol/token/ref123_$a0",
            "https://axiom.trade/t/$a0/@ref",
            "https://bullx.io/terminal?chainId=1399811149&address=$a0",
            "https://pump.fun/$a0",
        )
        for (url in cases) {
            assertEquals(listOf(Candidate(a0, Hint.UNKNOWN)), candidates(url), "text: $url")
            assertEquals(listOf(Candidate(a0, Hint.UNKNOWN)), candidates("", links = listOf(url)), "link: $url")
        }
    }

    @Test
    fun `a bot link with a referral prefix and suffix still yields the mint`() {
        val url = "https://t.me/SomeBot?start=r-user-${a0}-promo"
        assertEquals(listOf(Candidate(a0, Hint.UNKNOWN)), candidates(url))
        assertEquals(listOf(Candidate(a0, Hint.UNKNOWN)), candidates("", links = listOf(url)))
        assertEquals(listOf(Candidate(a0, Hint.UNKNOWN)), candidates("code", code = listOf(url)))
    }

    @Test
    fun `an address in a query parameter is unknown`() {
        val url = "https://example.com/watch?ref=$a1"
        assertEquals(listOf(Candidate(a1, Hint.UNKNOWN)), candidates("open $url please"))
        assertEquals(listOf(Candidate(a1, Hint.UNKNOWN)), candidates("", links = listOf(url)))
    }

    @Test
    fun `two links to the same mint collapse and the known hint wins`() {
        val text = "ape https://t.me/SomeBot?start=ref_abc_ca_$a0 and https://pump.fun/coin/$a0 now"
        assertEquals(listOf(Candidate(a0, Hint.TOKEN)), candidates(text))
        val fromButton = candidates("https://pump.fun/coin/$a0", links = listOf("https://t.me/SomeBot?start=ref_$a0"))
        assertEquals(listOf(Candidate(a0, Hint.TOKEN)), fromButton)
    }

    @Test
    fun `a known shape later in the text replaces an unknown hint`() {
        assertEquals(listOf(Candidate(a0, Hint.POOL)), candidates("$a0 https://dexscreener.com/solana/$a0"))
        assertEquals(
            listOf(Candidate(a0, Hint.POOL)),
            candidates("ca $a0", code = listOf("https://dexscreener.com/solana/$a0")),
        )
    }

    @Test
    fun `a 43 character base58 string that is not 32 bytes is ignored`() {
        assertEquals(43, short31.length)
        assertTrue(candidates(short31).isEmpty())
        assertTrue(candidates("https://t.me/SomeBot?start=$short31").isEmpty())
    }

    @Test
    fun `link hosts are names and a repeated url counts once`() {
        val post = post(
            "see https://t.me/SomeBot?start=ref_abc_ca_$a0 and https://x.com/a",
            links = listOf("https://t.me/SomeBot?start=ref_abc_ca_$a0", "https://www.dexscreener.com/solana/$a1"),
        )
        assertEquals(listOf("t.me", "dexscreener.com", "x.com"), Extractor.linkHosts(post))
        assertTrue(Extractor.linkHosts(post).all { '/' !in it && '?' !in it })
        assertEquals(listOf("bullx.io"), Extractor.linkHosts(post("no link", code = listOf("https://bullx.io/terminal?address=$a0"))))
    }

    @Test
    fun `bare addresses in text and code spans are unknown`() {
        assertEquals(listOf(Candidate(a0, Hint.UNKNOWN)), candidates("CA: $a0"))
        assertEquals(listOf(Candidate(a1, Hint.UNKNOWN)), candidates("ca below", code = listOf(a1)))
        assertEquals(listOf(Candidate(leadingOnes, Hint.UNKNOWN)), candidates(leadingOnes))
    }

    @Test
    fun `strings that are not 32 bytes are not addresses`() {
        assertEquals(43, short31.length)
        assertTrue(candidates(short31).isEmpty(), "31 bytes")
        assertTrue(candidates(long33).isEmpty(), "33 bytes")
        assertTrue(candidates(a0.take(20) + "0" + a0.drop(21)).isEmpty(), "invalid base58 character")
        assertTrue(candidates(a0 + a1).isEmpty(), "88 characters run together")
        assertTrue(candidates("a".repeat(45)).isEmpty(), "45 characters")
    }

    @Test
    fun `duplicates collapse in first-seen order`() {
        val got = candidates("$a1 then $a0 then $a1", links = listOf("https://pump.fun/coin/$a2", "pump.fun/coin/$a2"))
        assertEquals(listOf(a2, a1, a0), got.map { it.address })
    }

    @Test
    fun `a link hint wins over the bare repeat of the same address`() {
        val got = candidates("https://dexscreener.com/solana/$a0 ca $a0")
        assertEquals(listOf(Candidate(a0, Hint.POOL)), got)
    }

    @Test
    fun `cashtag without an address is ticker only`() {
        val ex = Extractor.extract(post("buy \$GOAT now, \$SOL too"))
        assertTrue(ex.tickerOnly && ex.candidates.isEmpty() && !ex.warning)
        assertEquals(false, Extractor.extract(post("buy \$GOAT $a0")).tickerOnly)
        assertEquals(false, Extractor.extract(post("worth \$100 and \$x")).tickerOnly)
        assertEquals(true, Extractor.extract(post("\$abcdefghij")).tickerOnly)
        assertEquals(false, Extractor.extract(post("\$abcdefghijk")).tickerOnly)
    }

    @Test
    fun `warning words give no candidates`() {
        val words = listOf("RUG", "it rugged", "total scam", "Avoid this", "honeypot!", "don't buy", "dont buy",
            "Do Not Buy", "stay away", "don’t buy")
        for (w in words) {
            val ex = Extractor.extract(post("$w $a0 https://pump.fun/coin/$a1"))
            assertTrue(ex.warning && ex.candidates.isEmpty(), w)
        }
    }

    @Test
    fun `warning words need word boundaries`() {
        for (w in listOf("rugby", "scamper", "avoided", "stay awayfrom")) {
            assertEquals(false, Extractor.extract(post("$w $a0")).warning, w)
        }
    }
}
