package com.no_cap.core.extract

/** Minimal Base58 (Bitcoin alphabet) decoder. */
object Base58 {
    const val ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"
    private val index = IntArray(128) { -1 }.also { t -> ALPHABET.forEachIndexed { i, c -> t[c.code] = i } }

    /** Decoded bytes, or null when [s] holds a character outside the alphabet. */
    fun decode(s: String): ByteArray? {
        var bytes = ByteArray(0) // big-endian magnitude
        for (c in s) {
            val digit = if (c.code < 128) index[c.code] else -1
            if (digit < 0) return null
            var carry = digit
            for (i in bytes.indices.reversed()) {
                carry += (bytes[i].toInt() and 0xFF) * 58
                bytes[i] = carry.toByte()
                carry = carry shr 8
            }
            while (carry > 0) {
                bytes = byteArrayOf(carry.toByte()) + bytes
                carry = carry shr 8
            }
        }
        val zeros = s.takeWhile { it == '1' }.length
        return ByteArray(zeros) + bytes
    }

    /** True when [s] decodes to exactly 32 bytes (a Solana address). */
    fun isSolanaAddress(s: String): Boolean = decode(s)?.size == 32
}
