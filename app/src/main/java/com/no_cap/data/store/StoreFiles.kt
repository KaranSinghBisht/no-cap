package com.no_cap.data.store

import kotlinx.serialization.KSerializer

/** A missing file has no [error]. A corrupt or unreadable file is empty and [error] is set. */
data class Stored<T>(val value: T?, val error: Throwable?)

/** A cache file that could not be read or written. [error] is for the caller, never dropped. */
data class StoreProblem(val path: String, val error: Throwable)

/** JSON that is not a value this app wrote. */
internal class StoreFormatException(cause: Throwable) : Exception("Bad stored value", cause)

/** Where [NoCapStore] keeps one JSON document per cache entry. */
interface StoreFiles {
    suspend fun <T> read(path: String, serializer: KSerializer<T>): Stored<T>

    suspend fun <T> write(path: String, value: T, serializer: KSerializer<T>)

    /** Reads [path], or [default] when it is missing or unreadable, then writes [block]'s result. Holds the file lock for the whole read and write. */
    suspend fun <T> update(path: String, serializer: KSerializer<T>, default: T, block: (T) -> T)

    suspend fun deleteEverything()
}
