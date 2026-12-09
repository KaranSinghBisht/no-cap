package com.no_cap.tools

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlin.random.Random

/** `--name value` pairs from the command line. A name given twice keeps the last value. */
class Args(args: Array<String>) {
    private val values: Map<String, String>

    init {
        require(args.size % 2 == 0) { "Arguments come as '--name value' pairs" }
        values = args.toList().chunked(2).associate { (k, v) ->
            require(k.startsWith("--")) { "Expected an argument name starting with --, got '$k'" }
            k.removePrefix("--") to v
        }
    }

    fun string(name: String, default: String): String = values[name] ?: default
    fun long(name: String, default: Long): Long = values[name]?.toLongOrNull() ?: if (name in values) fail(name) else default
    fun int(name: String, default: Int): Int = long(name, default.toLong()).toInt()
    fun double(name: String, default: Double): Double =
        values[name]?.toDoubleOrNull() ?: if (name in values) fail(name) else default

    private fun fail(name: String): Nothing = throw IllegalArgumentException("--$name needs a number, got '${values[name]}'")
}

/** Runs [f] on every item with at most [parallelism] running at once; results keep the input order. */
fun <T, R> List<T>.parallelMap(parallelism: Int, f: (T) -> R): List<R> = runBlocking {
    val gate = Semaphore(parallelism)
    map { x -> async(Dispatchers.IO) { gate.withPermit { f(x) } } }.awaitAll()
}

/** The same [seed] and the same items (in any order) always give the same picks, ascending by [key]. */
fun <T> pickSeeded(items: List<T>, seed: Long, max: Int, key: (T) -> String): List<T> =
    items.sortedBy(key).shuffled(Random(seed)).take(max).sortedBy(key)

fun median(xs: List<Double>): Double {
    if (xs.isEmpty()) return 0.0
    val s = xs.sorted()
    val mid = s.size / 2
    return if (s.size % 2 == 1) s[mid] else (s[mid - 1] + s[mid]) / 2
}

const val DAY = 86_400L
const val HOUR = 3_600L
const val MINUTE = 60L

/** The 90-day span posts fall in, ending 8 days before generation so every post has its 7-day grade. */
data class Window(val generatedAt: Long) {
    val from = generatedAt - 90 * DAY
    val to = generatedAt - 8 * DAY
}
