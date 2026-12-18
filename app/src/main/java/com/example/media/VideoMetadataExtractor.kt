package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.model.VideoMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "VideoMetadataExt"

object VideoMetadataExtractor {

    suspend fun extractMetadata(context: Context, uri: Uri): VideoMetadata = withContext(Dispatchers.IO) {
        var title = "فيديو مونتاج"
        var fileSize = 0L
        val mimeType = context.contentResolver.getType(uri) ?: "video/mp4"

        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIndex >= 0) {
                        title = cursor.getString(nameIndex).substringBeforeLast(".")
                    }
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                        fileSize = cursor.getLong(sizeIndex)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed querying OpenableColumns", e)
        }

        val retriever = MediaMetadataRetriever()
        var durationMs = 5000L
        var width = 1080
        var height = 1920
        try {
            retriever.setDataSource(context, uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(500L) ?: 5000L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 1080
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 1920
        } catch (e: Exception) {
            Log.e(TAG, "Failed retrieving video metadata", e)
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

        VideoMetadata(
            uriString = uri.toString(),
            title = title,
            durationMs = durationMs,
            width = width,
            height = height,
            fileSizeBytes = fileSize,
            mimeType = mimeType,
        )
    }

    suspend fun extractTimelineThumbnails(
        context: Context,
        uri: Uri,
        durationMs: Long,
        count: Int = 8,
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val thumbs = mutableListOf<Bitmap>()
        try {
            retriever.setDataSource(context, uri)
            val safeDuration = durationMs.coerceAtLeast(500L)
            for (i in 0 until count) {
                val timeUs = ((safeDuration * i) / count.coerceAtLeast(1)) * 1000L
                val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (raw != null) {
                    val targetH = 120
                    val ratio = raw.width.toFloat() / raw.height.toFloat().coerceAtLeast(1f)
                    val targetW = (targetH * ratio).toInt().coerceIn(60, 220)
                    thumbs.add(Bitmap.createScaledBitmap(raw, targetW, targetH, true))
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Thumbnail strip extraction failed", e)
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
        thumbs
    }
}
