package com.simohypers.limusic.expect

import android.os.PersistableBundle
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import org.koin.mp.KoinPlatform.getKoin

actual fun copyToClipboard(
    label: String,
    text: String,
    secret: Boolean,
) {
    val context: Context = getKoin().get()
    val clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText(label, text)
    if (secret) clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    clipboardManager.setPrimaryClip(clip)
}