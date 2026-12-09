package com.no_cap.core.calls

import com.no_cap.core.extract.Post
import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Every post is written for this test; addresses are random 32-byte values. */
class CallBuilderTest {
    private val a0 = "6ehtMhqDCnzFoC4G6G4VotG2yG6STng7aA9jXqE2su2R"
    private val a1 = "Bsn97M6FLESp8CjEb5q1S2vKTk14vKyKo6M91VwMfPPN"
    private val a2 = "AYCPkMsLx9L4YwPsWd5kGxMe8NZMMF4gMvs71nkrCbjd"
    private val a3 = "DcjCpgu4B6NgrhtUWtaXcCPHvbwVAMioUMF1kLLR98jZ"
    private val a4 = "B5mTMojjkctngaXryzkzrCk7qzTNm9cavnd8b1iqw91k"
    private val t0 = Instant.parse("2026-11-01T12:00:00Z")
    private val resolver = mapOf(
        a0 to Resolved(ResolvedKind.TOKEN, "M0"),
        a1 to Resolved(ResolvedKind.POOL, "M1"),
        a2 to Resolved(ResolvedKind.TOKEN, "M2"),
        a3 to Resolved(ResolvedKind.TOKEN, "M3"),
        a4 to Resolved(ResolvedKind.QUOTE, "SOL"),
    )

    private var next = 0L
    private fun post(text: String, day: Long, edited: Boolean = false, hours: Long = 0): Post {
        val at = t0.plus(Duration.ofDays(day)).plus(Duration.ofHours(hours))
        return Post(7, ++next, at, if (edited) at.plusSeconds(60) else null, text, emptyList(), emptyList())
    }

    @Test
    fun `a post gives one call per resolved mint, pools map to their token`() {
        val r = CallBuilder.build(listOf(post("$a0 and $a1", 0)), resolver)
        assertEquals(listOf("M0", "M1"), r.calls.map { it.mint })
        assertEquals(7, r.calls[0].groupId)
    }

    @Test
    fun `a repeat inside 30 days is not a call, after 31 days it is`() {
        val r = CallBuilder.build(listOf(post("$a0", 0), post("5x already $a0", 10), post("again $a0", 41)), resolver)
        assertEquals(listOf(0L, 41L), r.calls.map { Duration.between(t0, it.postedAt).toDays() })
    }

    @Test
    fun `follow-ups extend the window`() {
        val posts = listOf(post("$a0", 0), post("$a0", 25), post("$a0", 50))
        assertEquals(1, CallBuilder.build(posts, resolver).calls.size)
    }

    @Test
    fun `exactly 30 days is still a repeat`() {
        assertEquals(1, CallBuilder.build(listOf(post("$a0", 0), post("$a0", 30)), resolver).calls.size)
        assertEquals(2, CallBuilder.build(listOf(post("$a0", 0), post("$a0", 30, hours = 1)), resolver).calls.size)
    }

    @Test
    fun `posts are processed in time order whatever the input order`() {
        val late = post("$a0", 40)
        val early = post("$a0", 0)
        val r = CallBuilder.build(listOf(late, early), resolver)
        assertEquals(listOf(early.messageId, late.messageId), r.calls.map { it.messageId })
    }

    @Test
    fun `edited posts keep their time and carry the mark`() {
        val r = CallBuilder.build(listOf(post("$a0", 0, edited = true), post("$a2", 1)), resolver)
        assertEquals(listOf(true, false), r.calls.map { it.edited })
        assertEquals(t0, r.calls[0].postedAt)
    }

    @Test
    fun `more than 3 distinct mints is a list, exactly 3 is not`() {
        val r = CallBuilder.build(listOf(post("$a0 $a1 $a2 $a3", 0), post("$a0 $a1 $a2", 1)), resolver)
        assertEquals(1, r.stats.lists)
        assertEquals(3, r.calls.size)
        assertTrue(r.calls.all { Duration.between(t0, it.postedAt).toDays() == 1L })
    }

    @Test
    fun `a pool and its token count as one mint`() {
        val r = CallBuilder.build(listOf(post("$a0 $a1 $a2 https://dexscreener.com/solana/$a0", 0)), resolver)
        assertEquals(0, r.stats.lists)
        assertEquals(3, r.calls.size)
    }

    @Test
    fun `a list does not start the repeat window`() {
        val r = CallBuilder.build(listOf(post("$a0 $a1 $a2 $a3", 0), post("$a0", 1)), resolver)
        assertEquals(1, r.calls.size)
    }

    @Test
    fun `warnings, quotes, unknowns and tickers never become calls`() {
        val unresolved = "419twyiDfT1vxBRrhLzMoEpb1TnBndyP5Cg7UEeU6Efv"
        val posts = listOf(
            post("this is a rug $a0", 0),
            post("swap into $a4", 1),
            post("what is $unresolved", 2),
            post("buy \$GOAT", 3),
            post("please avoid $a2", 4),
        )
        val r = CallBuilder.build(posts, resolver + (unresolved to Resolved(ResolvedKind.UNKNOWN, null)))
        assertTrue(r.calls.isEmpty())
        assertEquals(CallStats(lists = 0, warnings = 2, tickerOnly = 1, unknown = 1), r.stats)
    }

    @Test
    fun `an address missing from the resolver counts as unknown`() {
        val r = CallBuilder.build(listOf(post("$a3", 0)), emptyMap())
        assertEquals(1, r.stats.unknown)
    }

    @Test
    fun `150 calls or fewer are kept whole`() {
        val r = CallBuilder.build(manyPosts(150).first, manyPosts(150).second)
        assertEquals(150, r.calls.size)
        assertFalse(r.capped)
    }

    @Test
    fun `more than 150 calls are spread evenly over time`() {
        val (posts, map) = manyPosts(400)
        val r = CallBuilder.build(posts, map)
        assertTrue(r.capped)
        assertEquals(400, r.totalBeforeCap, r.stats.toString())
        assertEquals(150, r.calls.size)
        assertEquals("C0", r.calls.first().mint)
        assertEquals("C399", r.calls.last().mint)
        val times = r.calls.map { it.postedAt }
        assertEquals(times.sorted(), times)
        assertEquals(150, times.toSet().size)
        // Index i*399/149: evenly spread, so gaps are 2 or 3 apart.
        val idx = r.calls.map { it.mint.drop(1).toInt() }
        assertTrue(idx.zipWithNext { x, y -> y - x }.all { it in 2..3 })
        assertEquals(r.calls, CallBuilder.build(posts, map).calls, "deterministic")
    }

    /** n posts, each naming its own token; addresses are made from a counter. */
    private fun manyPosts(n: Int): Pair<List<Post>, Map<String, Resolved>> {
        val map = HashMap<String, Resolved>()
        val posts = (0 until n).map { i ->
            val addr = address(i)
            map[addr] = Resolved(ResolvedKind.TOKEN, "C$i")
            Post(7, i.toLong(), t0.plusSeconds(i * 3_600L), null, "gem $addr", emptyList(), emptyList())
        }
        return posts to map
    }

    private fun address(i: Int): String {
        val alphabet = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"
        var n = java.math.BigInteger(ByteArray(32) { when (it) { 0 -> 0x7F; 30 -> (i / 256).toByte(); 31 -> (i % 256).toByte(); else -> (it * 7 + 1).toByte() } })
        val sb = StringBuilder()
        val base = java.math.BigInteger.valueOf(58)
        while (n.signum() > 0) { val (q, r) = n.divideAndRemainder(base); sb.append(alphabet[r.toInt()]); n = q }
        return sb.reverse().toString()
    }
}
