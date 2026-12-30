package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.data.apinex.AttachmentPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * Zero-permission attachment reader via ContentResolver for all file types
 * (images compressed to JPEG data URLs for vision models, text/code/json extracted cleanly).
 */
object AttachmentProcessor {
    suspend fun readUri(context: Context, uri: Uri): AttachmentPayload? = withContext(Dispatchers.IO) {
        runCatching {
            val cr = context.contentResolver
            val mime = cr.getType(uri) ?: "application/octet-stream"
            var displayName = "attachment"
            var sizeBytes = 0L

            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
                }
            }

            if (mime.startsWith("image/")) {
                val dataUrl = encodeImageDataUrl(context, uri)
                return@runCatching AttachmentPayload(
                    displayName = displayName,
                    mimeType = mime,
                    sizeBytes = sizeBytes,
                    imageDataUrl = dataUrl
                )
            }

            val isTextLike = mime.startsWith("text/") ||
                mime.contains("json") ||
                mime.contains("xml") ||
                mime.contains("csv") ||
                mime.contains("javascript") ||
                mime.contains("markdown") ||
                displayName.endsWith(".txt", true) ||
                displayName.endsWith(".kt", true) ||
                displayName.endsWith(".py", true) ||
                displayName.endsWith(".md", true) ||
                displayName.endsWith(".json", true) ||
                displayName.endsWith(".csv", true) ||
                displayName.endsWith(".xml", true) ||
                displayName.endsWith(".html", true) ||
                displayName.endsWith(".log", true)

            val extractedText = if (isTextLike) {
                cr.openInputStream(uri)?.bufferedReader()?.use { it.readText().take(8000) }
            } else {
                "Binary file attached ($displayName, $mime, $sizeBytes bytes). Summarize or advise based on filename and type."
            }

            AttachmentPayload(
                displayName = displayName,
                mimeType = mime,
                sizeBytes = sizeBytes,
                extractedText = extractedText
            )
        }.getOrNull()
    }

    fun bitmapToDataUrl(bitmap: Bitmap): String {
        val scaled = scaleDown(bitmap, 1024)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        return "data:image/jpeg;base64,$b64"
    }

    private fun encodeImageDataUrl(context: Context, uri: Uri): String? {
        val stream = context.contentResolver.openInputStream(uri) ?: return null
        val bmp = stream.use { BitmapFactory.decodeStream(it) } ?: return null
        return bitmapToDataUrl(bmp)
    }

    private fun scaleDown(src: Bitmap, maxDim: Int): Bitmap {
        val largest = max(src.width, src.height)
        if (largest <= maxDim) return src
        val ratio = maxDim.toFloat() / largest.toFloat()
        return Bitmap.createScaledBitmap(
            src,
            (src.width * ratio).toInt().coerceAtLeast(1),
            (src.height * ratio).toInt().coerceAtLeast(1),
            true
        )
    }
}
