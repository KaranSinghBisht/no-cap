package com.no_cap.telegram.tdlib

import android.content.Context
import android.os.Build
import java.io.File
import java.util.Locale

/**
 * Everything TDLib needs to start. The app ID and hash come from our server at login (release) or from
 * local build settings (debug, Telegram's test servers). They are never compiled into a release APK.
 */
class TdlibConfig internal constructor(
    val apiId: Int,
    val apiHash: String,
    val useTestDc: Boolean,
    val databaseDir: File,
    internal val databaseKey: ByteArray,
    val appVersion: String,
) {
    val languageCode: String = Locale.getDefault().language.ifEmpty { "en" }
    val deviceModel: String = "${Build.MANUFACTURER} ${Build.MODEL}"
    val systemVersion: String = "Android ${Build.VERSION.RELEASE}"

    companion object {
        /** The session lives in no-backup storage, separately for test and production servers. */
        fun create(context: Context, apiId: Int, apiHash: String, useTestDc: Boolean, appVersion: String): TdlibConfig {
            require(apiId > 0 && apiHash.isNotBlank()) { "Telegram app ID and hash are missing" }
            val dir = File(context.noBackupFilesDir, if (useTestDc) "tdlib-test" else "tdlib")
            val key = SessionKey.load(context)
            if (key.isNew) dir.deleteRecursively()
            dir.mkdirs()
            return TdlibConfig(apiId, apiHash, useTestDc, dir, key.key, appVersion)
        }
    }
}
