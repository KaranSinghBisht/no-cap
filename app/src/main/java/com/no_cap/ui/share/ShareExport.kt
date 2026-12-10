package com.no_cap.ui.share

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException

fun writeSharePng(context: Context, bitmap: ImageBitmap): Result<File> = runCatching {
    val dir = File(context.cacheDir, "share").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val out = File(dir, "receipt.png")
    val android = bitmap.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        ?: throw IOException("Could not copy bitmap")
    out.outputStream().use { stream ->
        if (!android.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
            throw IOException("PNG encode failed")
        }
    }
    out
}

fun launchShare(context: Context, file: File, caption: String): String? {
    return try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, null))
        null
    } catch (_: ActivityNotFoundException) {
        "No app can share this picture"
    } catch (_: Exception) {
        "Could not share the picture"
    }
}