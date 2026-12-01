package com.jeetan.malara

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.time.OffsetDateTime

fun openUrl(ctx: Context, url: String) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) { }
}

fun copyText(ctx: Context, text: String): Boolean = try {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("jm", text))
    true
} catch (e: Exception) { false }

fun saveDownload(ctx: Context, name: String, mime: String, bytes: ByteArray): Boolean = try {
    val safe = name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
    val v = ContentValues()
    v.put(MediaStore.Downloads.DISPLAY_NAME, safe)
    v.put(MediaStore.Downloads.MIME_TYPE, mime)
    v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
    val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)!!
    ctx.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
    true
} catch (e: Exception) { false }

fun parseTime(s: String): Long = try {
    OffsetDateTime.parse(s).toInstant().toEpochMilli()
} catch (e: Exception) { 0L }

fun chatTitle(c: Chat): String {
    val t = c.title
    if (!t.isNullOrEmpty()) return t
    val first = c.msgs.firstOrNull()?.text?.take(40)
    return if (first.isNullOrEmpty()) "Nayi chat" else first
}
