package com.example.media

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.util.Log
import com.example.model.VideoMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

private const val TAG = "SampleVideoGen"

object SampleVideoGenerator {

    suspend fun generateSampleReel(context: Context): VideoMetadata = withContext(Dispatchers.IO) {
        val outDir = File(context.filesDir, "videos").apply { mkdirs() }
        val outFile = File(outDir, "cutmind_sample_reel.mp4")
        if (outFile.exists()) {
            outFile.delete()
        }

        val width = 720
        val height = 1280
        val fps = 30
        val durationSec = 5
        val totalFrames = fps * durationSec
        val bitRate = 2_400_000

        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = encoder.createInputSurface()
        encoder.start()

        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 54f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(220, 0, 229, 255)
            textSize = 30f
            textAlign = Paint.Align.CENTER
        }

        fun drainEncoder(endOfStream: Boolean) {
            if (endOfStream) {
                encoder.signalEndOfInputStream()
            }
            while (true) {
                val outIndex = encoder.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!endOfStream) break
                    }
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (muxerStarted) throw IllegalStateException("Format changed twice")
                        trackIndex = muxer.addTrack(encoder.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                    outIndex >= 0 -> {
                        val encodedData = encoder.getOutputBuffer(outIndex)
                        if (encodedData != null) {
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                bufferInfo.size = 0
                            }
                            if (bufferInfo.size > 0 && muxerStarted) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                            }
                        }
                        encoder.releaseOutputBuffer(outIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            break
                        }
                    }
                }
            }
        }

        try {
            for (frameIdx in 0 until totalFrames) {
                val canvas: Canvas = inputSurface.lockCanvas(null)
                try {
                    val t = frameIdx.toFloat() / fps.toFloat()
                    val phase = (t * 1.4f)
                    val topColor = Color.rgb(
                        (18 + 20 * sin(phase)).toInt().coerceIn(0, 255),
                        (24 + 35 * cos(phase * 0.7f)).toInt().coerceIn(0, 255),
                        (58 + 50 * sin(phase * 0.9f)).toInt().coerceIn(0, 255),
                    )
                    val bottomColor = Color.rgb(
                        (45 + 65 * cos(phase * 0.6f)).toInt().coerceIn(0, 255),
                        16,
                        (70 + 60 * sin(phase)).toInt().coerceIn(0, 255),
                    )
                    bgPaint.shader = LinearGradient(
                        0f, 0f, width.toFloat(), height.toFloat(),
                        topColor, bottomColor, Shader.TileMode.CLAMP,
                    )
                    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

                    // Orbiting neon studio rings
                    val cx = width / 2f + sin(t * 2.2f) * 90f
                    val cy = height * 0.42f + cos(t * 1.7f) * 70f
                    accentPaint.style = Paint.Style.STROKE
                    accentPaint.strokeWidth = 8f
                    accentPaint.color = Color.argb(190, 0, 229, 255)
                    canvas.drawCircle(cx, cy, 170f + 22f * sin(t * 5f), accentPaint)

                    accentPaint.color = Color.argb(160, 139, 92, 246)
                    canvas.drawCircle(width - cx + width * 0.1f, cy + 40f, 120f + 18f * cos(t * 4f), accentPaint)

                    // Dynamic audio spectrum bars
                    barPaint.style = Paint.Style.FILL
                    val bars = 18
                    val startX = 90f
                    val barSpacing = (width - 180f) / bars
                    for (b in 0 until bars) {
                        val amp = 40f + 130f * kotlin.math.abs(sin(t * 6f + b * 0.45f))
                        barPaint.color = if (b % 2 == 0) {
                            Color.argb(210, 0, 229, 255)
                        } else {
                            Color.argb(200, 167, 139, 250)
                        }
                        val bx = startX + b * barSpacing
                        canvas.drawRoundRect(
                            bx,
                            height * 0.68f - amp / 2f,
                            bx + barSpacing * 0.6f,
                            height * 0.68f + amp / 2f,
                            10f,
                            10f,
                            barPaint,
                        )
                    }

                    val sceneLabel = when {
                        t < 1.7f -> "SCENE 01 • INTRO"
                        t < 3.4f -> "SCENE 02 • BEAT DROP"
                        else -> "SCENE 03 • FINALE"
                    }
                    canvas.drawText(sceneLabel, width / 2f, height * 0.24f, textPaint)
                    canvas.drawText("CUTMIND RAW FOOTAGE • ${String.format("%.1fs", t)}", width / 2f, height * 0.29f, subPaint)
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }
                drainEncoder(false)
            }
            drainEncoder(true)
        } catch (e: Exception) {
            Log.e(TAG, "Error generating sample MP4", e)
            throw e
        } finally {
            try {
                encoder.stop()
                encoder.release()
            } catch (_: Exception) {
            }
            try {
                inputSurface.release()
            } catch (_: Exception) {
            }
            try {
                if (muxerStarted) muxer.stop()
                muxer.release()
            } catch (_: Exception) {
            }
        }

        VideoMetadata(
            uriString = Uri.fromFile(outFile).toString(),
            title = "فيديو تجريبي • CutMind Reel",
            durationMs = (durationSec * 1000L),
            width = width,
            height = height,
            fileSizeBytes = outFile.length(),
            mimeType = "video/mp4",
        )
    }
}
