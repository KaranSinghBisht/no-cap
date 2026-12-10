package com.no_cap.ui.receipt

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import java.util.Locale

/** Opens [url] in a browser. Returns false when the link is not http(s) or no browser is installed. */
internal fun openExplorer(context: Context, url: String): Boolean {
    val uri = Uri.parse(url)
    val scheme = uri.scheme?.lowercase(Locale.US)
    if (scheme != "http" && scheme != "https") return false
    return try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}

internal fun Context.findActivity(): ComponentActivity {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is ComponentActivity) return current
        current = current.baseContext
    }
    if (this is Activity) throw IllegalStateException("Host is not a ComponentActivity")
    throw IllegalStateException("No activity")
}
