package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import com.example.model.AiEditPlan
import com.example.model.AspectRatioPreset
import com.example.model.AudioEnhancePreset
import com.example.model.CaptionCue
import com.example.model.CaptionStyle
import com.example.model.MotionEffectPreset
import com.example.model.SoundEffectCue
import com.example.model.SoundEffectType
import com.example.model.TransitionStyle
import com.example.model.VideoMetadata
import com.example.model.VisualFilterPreset
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID

private const val TAG = "GeminiVideoEditor"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_INLINE_VIDEO_BYTES = 14 * 1024 * 1024L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class GeminiVideoEditorService {

    private val editPlanSchema = Schema.obj(
        properties = mapOf(
            "projectTitle" to Schema.string("Short catchy Arabic title for the edited video"),
            "aiDirectorSummary" to Schema.string("Clear Arabic summary explaining the exact edits, visual effects, and audio effects applied"),
            "trimStartMs" to Schema.integer("Start trim timestamp in milliseconds (>= 0)"),
            "trimEndMs" to Schema.integer("End trim timestamp in milliseconds (<= video duration)"),
            "speedMultiplier" to Schema.double("Playback speed multiplier between 0.5 and 2.5"),
            "visualFilter" to Schema.enumeration(
                values = VisualFilterPreset.entries.map { it.name },
                description = "Visual color grading preset",
            ),
            "brightness" to Schema.double("Brightness adjustment from -0.35 to 0.35"),
            "contrast" to Schema.double("Contrast adjustment from -0.35 to 0.35"),
            "saturation" to Schema.double("Saturation adjustment from -0.8 to 0.8"),
            "motionEffect" to Schema.enumeration(
                values = MotionEffectPreset.entries.map { it.name },
                description = "Camera motion/zoom/pulse VFX",
            ),
            "transitionStyle" to Schema.enumeration(
                values = TransitionStyle.entries.map { it.name },
                description = "Transition style at cuts and highlights",
            ),
            "audioPreset" to Schema.enumeration(
                values = AudioEnhancePreset.entries.map { it.name },
                description = "Audio enhancement/voice/SFX preset",
            ),
            "volumeBoost" to Schema.double("Audio gain multiplier from 0.0 to 1.8"),
            "musicMood" to Schema.string("Short Arabic/English label for recommended background music mood"),
            "aspectRatio" to Schema.enumeration(
                values = AspectRatioPreset.entries.map { it.name },
                description = "Target framing aspect ratio",
            ),
            "soundEffects" to Schema.array(
                description = "Synchronized CapCut-style sound effects placed on key video moments",
                items = Schema.obj(
                    properties = mapOf(
                        "type" to Schema.enumeration(SoundEffectType.entries.map { it.name }),
                        "timestampMs" to Schema.integer("Exact timestamp in ms within trimmed range"),
                        "intensity" to Schema.double("Gain intensity between 0.3 and 1.0"),
                        "reason" to Schema.string("Brief Arabic note for why this SFX fits this moment"),
                    ),
                ),
            ),
            "captions" to Schema.array(
                description = "Dynamic synchronized Arabic or bilingual captions/subtitles for the video",
                items = Schema.obj(
                    properties = mapOf(
                        "startMs" to Schema.integer("Caption start time in ms"),
                        "endMs" to Schema.integer("Caption end time in ms"),
                        "text" to Schema.string("Punchy subtitle or hook text"),
                        "style" to Schema.enumeration(CaptionStyle.entries.map { it.name }),
                    ),
                ),
            ),
            "beatMarkersMs" to Schema.array(
                items = Schema.integer(),
                description = "List of beat/cut sync timestamps in ms",
            ),
        ),
    )

    private val directorSystemInstruction = content {
        text(
            """
            You are CutMind AI, a world-class professional mobile video editor & creative director (CapCut-level mastery).
            Your job is to inspect the provided video (either full video bytes or sampled timeline keyframes) plus the user's Arabic or English editing prompt, and produce a complete, frame-accurate JSON editing blueprint.
            Rules:
            1. Always respect the actual video durationMs. Never set trimEndMs > durationMs or trimStartMs >= trimEndMs. If durationMs > 2000, keep at least 1500ms of footage.
            2. Place soundEffects and captions at meaningful timestamps that actually fall between trimStartMs and trimEndMs.
            3. Use vivid, punchy Arabic for projectTitle, aiDirectorSummary, soundEffect reasons, and captions (unless the user explicitly asks for English captions).
            4. If the user asks to modify an existing edit plan, preserve fields they didn't ask to change while applying their requested changes cleanly.
            5. Output valid JSON strictly matching the schema.
            """.trimIndent(),
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = editPlanSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = directorSystemInstruction,
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = directorSystemInstruction,
        )
    }

    suspend fun generateEditPlan(
        context: Context,
        metadata: VideoMetadata,
        userPrompt: String,
        currentPlan: AiEditPlan?,
    ): AiEditPlan {
        val multimodalPrompt = buildVideoPromptContent(
            context = context,
            metadata = metadata,
            userPrompt = userPrompt,
            currentPlan = currentPlan,
        )

        val rawJson = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(multimodalPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("أعاد نموذج الذكاء الاصطناعي استجابة فارغة. حاول مرة أخرى.")
        }

        return parseAiEditPlan(rawJson, metadata)
    }

    private suspend fun buildVideoPromptContent(
        context: Context,
        metadata: VideoMetadata,
        userPrompt: String,
        currentPlan: AiEditPlan?,
    ): Content = withContext(Dispatchers.IO) {
        val uri = Uri.parse(metadata.uriString)
        val durationMs = metadata.durationMs.coerceAtLeast(1000L)
        val planContext = currentPlan?.let {
            """
            Current Active Edit Plan:
            - visualFilter=${it.visualFilter.name}, motionEffect=${it.motionEffect.name}, transitionStyle=${it.transitionStyle.name}
            - audioPreset=${it.audioPreset.name}, speed=${it.speedMultiplier}, trim=[${it.trimStartMs}..${it.trimEndMs}]
            - aspectRatio=${it.aspectRatio.name}, captionsCount=${it.captions.size}, sfxCount=${it.soundEffects.size}
            """.trimIndent()
        } ?: "No prior edit plan yet. Create a fresh pro edit."

        val promptHeader = """
            Video Metadata:
            - Title: ${metadata.title}
            - DurationMs: $durationMs
            - Resolution: ${metadata.width}x${metadata.height}
            - FileSizeBytes: ${metadata.fileSizeBytes}

            $planContext

            User Request:
            $userPrompt
        """.trimIndent()

        // Prefer sending full video bytes when <= 14MB so Gemini sees both motion & audio natively;
        // otherwise extract 6 representative timeline frames cleanly under the 20MB cap.
        val inlineBytes = if (metadata.fileSizeBytes in 1L..MAX_INLINE_VIDEO_BYTES) {
            readBytesBounded(context, uri, MAX_INLINE_VIDEO_BYTES)
        } else {
            null
        }

        if (inlineBytes != null && inlineBytes.isNotEmpty()) {
            val mime = metadata.mimeType.ifBlank { "video/mp4" }
            content {
                inlineData(inlineBytes, mime)
                text(promptHeader)
            }
        } else {
            val frames = extractSampledFrames(context, uri, durationMs)
            content {
                text(promptHeader)
                frames.forEachIndexed { idx, bitmap ->
                    text("Timeline keyframe ${idx + 1} of ${frames.size}:")
                    image(bitmap)
                }
            }
        }
    }

    private fun readBytesBounded(context: Context, uri: Uri, maxBytes: Long): ByteArray? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) {
                        return null
                    }
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Falling back to keyframe sampling because reading video bytes failed", e)
            null
        }
    }

    private fun extractSampledFrames(context: Context, uri: Uri, durationMs: Long): List<Bitmap> {
        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<Bitmap>()
        try {
            retriever.setDataSource(context, uri)
            val count = 6
            for (i in 0 until count) {
                val timeUs = ((durationMs * (i + 0.5)) / count).toLong().coerceAtLeast(0L) * 1000L
                val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (frame != null) {
                    frames.add(scaleDownBitmap(frame, 640))
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Keyframe extraction encountered an issue", e)
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
        return frames
    }

    private fun scaleDownBitmap(source: Bitmap, maxEdge: Int): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= maxEdge && h <= maxEdge) return source
        val scale = maxEdge.toFloat() / maxOf(w, h).toFloat()
        val targetW = (w * scale).toInt().coerceAtLeast(1)
        val targetH = (h * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    private fun parseAiEditPlan(rawJson: String, metadata: VideoMetadata): AiEditPlan {
        val json = JSONObject(rawJson)
        val duration = metadata.durationMs.coerceAtLeast(1000L)

        var trimStart = json.optLong("trimStartMs", 0L).coerceIn(0L, (duration - 500L).coerceAtLeast(0L))
        var trimEnd = json.optLong("trimEndMs", duration).coerceIn((trimStart + 500L).coerceAtMost(duration), duration)
        if (trimEnd <= trimStart) {
            trimStart = 0L
            trimEnd = duration
        }

        val speed = json.optDouble("speedMultiplier", 1.0).toFloat().coerceIn(0.5f, 2.5f)
        val visualFilter = enumOrDefault(json.optString("visualFilter"), VisualFilterPreset.CINEMATIC_TEAL_ORANGE)
        val motionEffect = enumOrDefault(json.optString("motionEffect"), MotionEffectPreset.NONE)
        val transitionStyle = enumOrDefault(json.optString("transitionStyle"), TransitionStyle.CUT)
        val audioPreset = enumOrDefault(json.optString("audioPreset"), AudioEnhancePreset.ORIGINAL)
        val aspectRatio = enumOrDefault(json.optString("aspectRatio"), AspectRatioPreset.ORIGINAL)

        val sfxList = parseSoundEffects(json.optJSONArray("soundEffects"), trimStart, trimEnd)
        val captionList = parseCaptions(json.optJSONArray("captions"), trimStart, trimEnd)
        val beatMarkers = parseBeatMarkers(json.optJSONArray("beatMarkersMs"), trimStart, trimEnd)

        return AiEditPlan(
            projectTitle = json.optString("projectTitle").ifBlank { metadata.title },
            aiDirectorSummary = json.optString("aiDirectorSummary").ifBlank { "تم تطبيق خطة المونتاج والمؤثرات بنجاح." },
            trimStartMs = trimStart,
            trimEndMs = trimEnd,
            speedMultiplier = speed,
            visualFilter = visualFilter,
            brightness = json.optDouble("brightness", 0.0).toFloat().coerceIn(-0.35f, 0.35f),
            contrast = json.optDouble("contrast", 0.0).toFloat().coerceIn(-0.35f, 0.35f),
            saturation = json.optDouble("saturation", 0.0).toFloat().coerceIn(-0.8f, 0.8f),
            motionEffect = motionEffect,
            transitionStyle = transitionStyle,
            audioPreset = audioPreset,
            volumeBoost = json.optDouble("volumeBoost", 1.0).toFloat().coerceIn(0.0f, 1.8f),
            musicMood = json.optString("musicMood").ifBlank { "إيقاع متوازن" },
            soundEffects = sfxList,
            captions = captionList,
            aspectRatio = aspectRatio,
            beatMarkersMs = beatMarkers,
        )
    }

    private fun parseSoundEffects(
        array: JSONArray?,
        trimStart: Long,
        trimEnd: Long,
    ): List<SoundEffectCue> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { idx ->
            val item = array.optJSONObject(idx) ?: return@mapNotNull null
            val type = enumOrDefault(item.optString("type"), SoundEffectType.WHOOSH)
            val ts = item.optLong("timestampMs", trimStart).coerceIn(trimStart, trimEnd)
            val intensity = item.optDouble("intensity", 0.85).toFloat().coerceIn(0.2f, 1.0f)
            val reason = item.optString("reason")
            SoundEffectCue(
                id = UUID.randomUUID().toString(),
                type = type,
                timestampMs = ts,
                intensity = intensity,
                reason = reason,
            )
        }.sortedBy { it.timestampMs }
    }

    private fun parseCaptions(
        array: JSONArray?,
        trimStart: Long,
        trimEnd: Long,
    ): List<CaptionCue> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { idx ->
            val item = array.optJSONObject(idx) ?: return@mapNotNull null
            val text = item.optString("text").trim()
            if (text.isEmpty()) return@mapNotNull null
            val start = item.optLong("startMs", trimStart).coerceIn(trimStart, trimEnd)
            val end = item.optLong("endMs", (start + 1500L).coerceAtMost(trimEnd))
                .coerceIn((start + 300L).coerceAtMost(trimEnd), trimEnd)
            val style = enumOrDefault(item.optString("style"), CaptionStyle.POP_YELLOW)
            CaptionCue(
                id = UUID.randomUUID().toString(),
                startMs = start,
                endMs = end,
                text = text,
                style = style,
            )
        }.sortedBy { it.startMs }
    }

    private fun parseBeatMarkers(
        array: JSONArray?,
        trimStart: Long,
        trimEnd: Long,
    ): List<Long> {
        if (array == null) return emptyList()
        return (0 until array.length()).map { idx ->
            array.optLong(idx, trimStart).coerceIn(trimStart, trimEnd)
        }.distinct().sorted()
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(value: String?, fallback: T): T {
        if (value.isNullOrBlank()) return fallback
        return enumValues<T>().firstOrNull { it.name.equals(value.trim(), ignoreCase = true) } ?: fallback
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }
}
