package com.example.media

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.model.AiEditPlan
import com.example.model.VideoMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

private const val TAG = "VideoExportEngine"

@UnstableApi
class VideoExportEngine(private val context: Context) {

    private var activeTransformer: Transformer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var progressRunnable: Runnable? = null

    fun startExport(
        metadata: VideoMetadata,
        plan: AiEditPlan,
        onProgress: (Int) -> Unit,
        onCompleted: (File, Uri) -> Unit,
        onError: (String) -> Unit,
    ) {
        cancel()

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outputFile = File(exportDir, "cutmind_${System.currentTimeMillis()}.mp4")
        if (outputFile.exists()) outputFile.delete()

        val clippingConfig = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(plan.trimStartMs.coerceAtLeast(0L))
            .apply {
                if (plan.trimEndMs > plan.trimStartMs) {
                    setEndPositionMs(plan.trimEndMs)
                }
            }
            .build()

        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(metadata.uriString))
            .setClippingConfiguration(clippingConfig)
            .build()

        val videoEffects = VideoEffectsBuilder.buildVideoEffects(
            plan = plan,
            includeBurnedCaptions = true,
        )
        val audioProcessors = VideoEffectsBuilder.buildAudioProcessors(
            plan = plan,
            includeSpeedProcessor = true,
        )

        val editedMediaItem = EditedMediaItem.Builder(mediaItem)
            .setEffects(Effects(audioProcessors, videoEffects))
            .build()

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(
                object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        stopProgressPolling()
                        onProgress(100)
                        val shareUri = FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            outputFile,
                        )
                        onCompleted(outputFile, shareUri)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException,
                    ) {
                        stopProgressPolling()
                        Log.e(TAG, "Media3 Transformer export failed", exportException)
                        onError(exportException.localizedMessage ?: "تعذر تصدير الفيديو.")
                    }
                },
            )
            .build()

        activeTransformer = transformer
        transformer.start(editedMediaItem, outputFile.absolutePath)

        val progressHolder = ProgressHolder()
        val runnable = object : Runnable {
            override fun run() {
                val state = activeTransformer?.getProgress(progressHolder)
                    ?: Transformer.PROGRESS_STATE_NOT_STARTED
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    onProgress(progressHolder.progress.coerceIn(0, 99))
                }
                if (state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                    mainHandler.postDelayed(this, 250L)
                }
            }
        }
        progressRunnable = runnable
        mainHandler.post(runnable)
    }

    fun cancel() {
        stopProgressPolling()
        try {
            activeTransformer?.cancel()
        } catch (_: Exception) {
        }
        activeTransformer = null
    }

    private fun stopProgressPolling() {
        progressRunnable?.let { mainHandler.removeCallbacks(it) }
        progressRunnable = null
    }

    suspend fun saveToGallery(sourceFile: File, displayTitle: String): Uri = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val fileName = "${displayTitle.replace(Regex("[^\\p{L}\\p{N}_-]"), "_").ifBlank { "CutMind" }}_${System.currentTimeMillis()}.mp4"
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/CutMind")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val itemUri = resolver.insert(collection, values)
            ?: throw IllegalStateException("تعذر إنشاء ملف الفيديو في الاستوديو.")

        resolver.openOutputStream(itemUri)?.use { out ->
            FileInputStream(sourceFile).use { input ->
                input.copyTo(out)
            }
        } ?: throw IllegalStateException("تعذر كتابة الفيديو في الاستوديو.")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(itemUri, values, null, null)
        }
        itemUri
    }
}
