package com.no_cap.data.store

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException

/** In-memory [StoreFiles] for tests. Values go through the same JSON as the files on disk. */
internal class MemoryFiles : StoreFiles {
    private val lock = Mutex()
    private val files = HashMap<String, String>()

    override suspend fun <T> read(path: String, serializer: KSerializer<T>): Stored<T> {
        val text = lock.withLock { files[checkedStorePath(path)] } ?: return Stored(null, null)
        return try {
            Stored(StoreJson.decodeFromString(serializer, text), null)
        } catch (e: SerializationException) {
            Stored(null, e)
        } catch (e: IllegalArgumentException) {
            Stored(null, e)
        }
    }

    override suspend fun <T> write(path: String, value: T, serializer: KSerializer<T>) {
        val text = StoreJson.encodeToString(serializer, value)
        lock.withLock { files[checkedStorePath(path)] = text }
    }

    override suspend fun <T> update(path: String, serializer: KSerializer<T>, default: T, block: (T) -> T) {
        lock.withLock {
            val key = checkedStorePath(path)
            val current = files[key]?.let { text -> decodeOr(text, serializer, default) } ?: default
            files[key] = StoreJson.encodeToString(serializer, block(current))
        }
    }

    private fun <T> decodeOr(text: String, serializer: KSerializer<T>, default: T): T = try {
        StoreJson.decodeFromString(serializer, text)
    } catch (e: SerializationException) {
        default
    } catch (e: IllegalArgumentException) {
        default
    }

    override suspend fun deleteEverything() {
        lock.withLock { files.clear() }
    }
}

/** Reads as empty and keeps nothing. The pipeline default, so a missing store still hits the network. */
internal object NoCacheFiles : StoreFiles {
    override suspend fun <T> read(path: String, serializer: KSerializer<T>): Stored<T> = Stored(null, null)

    override suspend fun <T> write(path: String, value: T, serializer: KSerializer<T>) = Unit

    override suspend fun <T> update(path: String, serializer: KSerializer<T>, default: T, block: (T) -> T) {
        block(default)
    }

    override suspend fun deleteEverything() = Unit
}
