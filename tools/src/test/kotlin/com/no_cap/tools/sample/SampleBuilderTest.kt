package com.no_cap.tools.sample

import com.no_cap.tools.pickSeeded
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SampleBuilderTest {
    private fun found(i: Int, at: Long = 1_000L + i) = Found(Candidate("mint$i", "pool$i", 0), at)

    @Test
    fun pickingIsDeterministicWhateverTheInputOrder() {
        val items = (1..100).map { found(it) }
        val a = SampleBuilder.pick(items, 0, 10_000, seed = 7, max = 40)
        val b = SampleBuilder.pick(items.reversed(), 0, 10_000, seed = 7, max = 40)
        assertEquals(a.map { it.candidate.mint }, b.map { it.candidate.mint })
        assertEquals(40, a.size)
        assertNotEquals(a.map { it.candidate.mint }, SampleBuilder.pick(items, 0, 10_000, seed = 8, max = 40).map { it.candidate.mint })
    }

    @Test
    fun pickKeepsPostsInTheWindowWithOneCallPerMintAscending() {
        val items = listOf(found(1, 50), found(2, 10), found(3, 99), found(4, 200), found(2, 30))
        val picked = SampleBuilder.pick(items, from = 20, to = 100, seed = 1, max = 40)
        assertEquals(listOf("mint2", "mint1", "mint3"), picked.map { it.candidate.mint })
        assertEquals(listOf(30L, 50L, 99L), picked.map { it.postedAt })
    }

    @Test
    fun pickSeededTakesAtMostMaxAndSortsByKey() {
        val picked = pickSeeded(listOf("d", "a", "c", "b"), seed = 3, max = 2) { it }
        assertEquals(2, picked.size)
        assertEquals(picked.sorted(), picked)
    }

    @Test
    fun scanStopsAtTheTargetAndCountsMisses() {
        val candidates = (1..48).map { Candidate("m$it", "p$it", 0) }
        val result = SampleBuilder.scan(candidates, { c -> if (c.mint.removePrefix("m").toInt() % 2 == 0) 5L else null }, stopAt = 6, maxScans = 100) {}
        assertTrue(result.found.size >= 6)
        assertEquals(12, result.scanned)
    }

    @Test
    fun sampleFileHasTheDocumentedShape() {
        val file = SampleFile(
            generatedAt = 10, seed = 3, windowFrom = 1, windowTo = 9,
            groups = listOf(SampleGroup(-9001, "Early Birds (sample)", "rule", listOf(SamplePost(1, 5, "text", listOf("https://x"), emptyList())))),
        )
        val json = Json.parseToJsonElement(file.toJson()).jsonObject
        assertEquals(
            listOf("version", "generatedAt", "seed", "windowFrom", "windowTo", "note", "groups"),
            json.keys.toList(),
        )
        assertEquals(1, json.getValue("version").jsonPrimitive.int)
        val group = json.getValue("groups").jsonArray.single().jsonObject
        assertEquals(listOf("id", "title", "rule", "posts"), group.keys.toList())
        val post = group.getValue("posts").jsonArray.single().jsonObject
        assertEquals(listOf("messageId", "postedAt", "text", "links", "codeSpans"), post.keys.toList())
        assertTrue(post.getValue("codeSpans") is JsonArray && post.getValue("text") is JsonPrimitive)
        assertTrue(json.getValue("note").jsonPrimitive.content.startsWith("Sample groups made by No Cap."))
    }

    @Test
    fun cashtagKeepsLettersAndDigitsOnly() {
        assertEquals("PEPE2", cashtag("\$PEPE-2!"))
        assertEquals("TOKEN", cashtag(null))
        assertEquals("TOKEN", cashtag("🐱"))
    }
}
