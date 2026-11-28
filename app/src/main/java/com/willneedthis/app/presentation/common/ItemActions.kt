package com.willneedthis.app.presentation.common

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.willneedthis.app.core.database.entities.SavedItemEntity
import com.willneedthis.app.presentation.components.ItemText
import java.io.File

/** Hand-offs to other apps: open the original, share it, copy its link. */
object ItemActions {

    /** True when there is something to open outside the app. */
    fun canOpen(item: SavedItemEntity): Boolean = item.url != null || item.mediaPath != null

    fun open(context: Context, item: SavedItemEntity) {
        val intent = when {
            item.url != null -> Intent(Intent.ACTION_VIEW, Uri.parse(item.url))
            item.mediaPath != null -> Intent(Intent.ACTION_VIEW)
                .setDataAndType(fileUri(context, item.mediaPath), item.mediaMime ?: "*/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            else -> return
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "No app on this phone can open this", Toast.LENGTH_SHORT).show()
        }
    }

    fun share(context: Context, item: SavedItemEntity) {
        val intent = Intent(Intent.ACTION_SEND)
        when {
            item.mediaPath != null -> {
                val uri = fileUri(context, item.mediaPath)
                intent.type = item.mediaMime ?: "*/*"
                intent.putExtra(Intent.EXTRA_STREAM, uri)
                intent.clipData = ClipData.newRawUri(item.fileName ?: "file", uri)
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            else -> {
                intent.type = "text/plain"
                val text = listOfNotNull(item.title, item.url ?: item.sharedText ?: item.userNote).distinct().joinToString("\n")
                intent.putExtra(Intent.EXTRA_TEXT, text)
            }
        }
        intent.putExtra(Intent.EXTRA_SUBJECT, ItemText.title(item))
        context.startActivity(Intent.createChooser(intent, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun copyLink(context: Context, item: SavedItemEntity) {
        val text = item.url ?: item.sharedText ?: return
        copyText(context, "Link", text)
    }

    fun copyText(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    private fun fileUri(context: Context, path: String): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.files", File(path))
}
