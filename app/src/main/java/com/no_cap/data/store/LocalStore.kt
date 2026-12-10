package com.no_cap.data.store

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Comparator
import java.util.concurrent.ConcurrentHashMap

/**
 * JSON files under [root]. Each file has its own mutex, so different entries can be written at once.
 * A write lands in a temp file in the same directory, then replaces the target with an atomic rename.
 * A missing file is empty. A corrupt or unreadable file is empty and the error is returned to the caller.
 */
class LocalStore(private val root: File) : StoreFiles {
    private val gate = StoreGate()
    private val locks = ConcurrentHashMap<String, Mutex>()

    override suspend fun <T> read(path: String, serializer: KSerializer<T>): Stored<T> =
        withFile(path) { file -> decode(file, serializer) }

    override suspend fun <T> write(path: String, value: T, serializer: KSerializer<T>) {
        val text = StoreJson.encodeToString(serializer, value)
        withFile(path) { file -> writeAtomically(file, text) }
    }

    override suspend fun <T> update(path: String, serializer: KSerializer<T>, default: T, block: (T) -> T) {
        withFile(path) { file ->
            val current = decode(file, serializer).value ?: default
            writeAtomically(file, StoreJson.encodeToString(serializer, block(current)))
        }
    }

    override suspend fun deleteEverything() {
        gate.exclusive {
            withContext(Dispatchers.IO) { deleteChildren() }
            locks.clear()
        }
    }

    private suspend fun <T> withFile(path: String, block: (File) -> T): T {
        val clean = checkedStorePath(path)
        return gate.shared {
            val mutex = locks.computeIfAbsent(clean) { Mutex() }
            mutex.withLock { withContext(Dispatchers.IO) { block(File(root, clean)) } }
        }
    }

    private fun <T> decode(file: File, serializer: KSerializer<T>): Stored<T> {
        if (!file.exists()) return Stored(null, null)
        val text = try {
            file.readText(Charsets.UTF_8)
        } catch (e: IOException) {
            return Stored(null, e)
        }
        return try {
            Stored(StoreJson.decodeFromString(serializer, text), null)
        } catch (e: SerializationException) {
            Stored(null, e)
        } catch (e: IllegalArgumentException) {
            Stored(null, e)
        }
    }

    private fun writeAtomically(dest: File, text: String) {
        val dir = dest.parentFile ?: throw IOException("Missing parent")
        if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) throw IOException("Couldn't create directory")
        val tmp = File(dir, dest.name + ".tmp")
        try {
            FileOutputStream(tmp).use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            moveIntoPlace(tmp, dest)
        } catch (e: IOException) {
            tmp.delete()
            throw e
        }
    }

    private fun moveIntoPlace(tmp: File, dest: File) {
        try {
            Files.move(
                tmp.toPath(),
                dest.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (e: AtomicMoveNotSupportedException) {
            if (!tmp.renameTo(dest)) throw IOException("Couldn't rename ${dest.name}", e)
        }
    }

    private fun deleteChildren() {
        if (!root.exists()) return
        Files.walk(root.toPath()).use { paths ->
            val ordered = paths.sorted(Comparator.reverseOrder()).toList()
            for (path in ordered) {
                if (path == root.toPath()) continue
                Files.delete(path)
            }
        }
    }

    companion object {
        fun open(context: Context): LocalStore = LocalStore(File(context.noBackupFilesDir, "store"))
    }
}

/**
 * File operations share the store. [LocalStore.deleteEverything] takes it alone, so a write cannot
 * recreate a file while the wipe is running. The write lock is the gate, not a file lock.
 */
private class StoreGate {
    private val turn = Mutex()
    private val write = Mutex()
    private val readers = Mutex()
    private var active = 0

    suspend fun <T> shared(block: suspend () -> T): T {
        turn.withLock {
            readers.withLock {
                if (active == 0) write.lock()
                active += 1
            }
        }
        try {
            return block()
        } finally {
            readers.withLock {
                active -= 1
                if (active == 0) write.unlock()
            }
        }
    }

    suspend fun <T> exclusive(block: suspend () -> T): T {
        turn.withLock { write.lock() }
        try {
            return block()
        } finally {
            write.unlock()
        }
    }
}
