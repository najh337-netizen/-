package com.example.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.media3.common.Effect
import androidx.media3.common.OverlaySettings
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.StaticOverlaySettings
import com.example.model.AiEditPlan
import com.example.model.AudioEnhancePreset
import com.example.model.CaptionCue
import com.example.model.CaptionStyle
import com.example.model.MotionEffectPreset
import com.example.model.TransitionStyle
import com.example.model.VisualFilterPreset
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

@UnstableApi
object VideoEffectsBuilder {

    fun buildVideoEffects(
        plan: AiEditPlan,
        includeBurnedCaptions: Boolean,
    ): List<Effect> {
        val effects = mutableListOf<Effect>()

        // 1. Aspect Ratio Framing
        plan.aspectRatio.ratioValue?.let { ratio ->
            effects.add(
                Presentation.createForAspectRatio(
                    ratio,
                    Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP,
                ),
            )
        }

        // 2. Color Grading + Brightness/Contrast/Saturation + Transition Flash/Fade
        val needsColorShader = plan.visualFilter != VisualFilterPreset.NONE ||
            abs(plan.brightness) > 0.01f ||
            abs(plan.contrast) > 0.01f ||
            abs(plan.saturation) > 0.01f ||
            plan.transitionStyle != TransitionStyle.CUT

        if (needsColorShader) {
            effects.add(createColorAndTransitionEffect(plan))
        }

        // 3. Camera Motion & Zoom Transitions
        if (plan.motionEffect != MotionEffectPreset.NONE ||
            plan.transitionStyle == TransitionStyle.ZOOM_BLUR
        ) {
            effects.add(createMotionMatrixEffect(plan))
        }

        // 4. Burned-in AI Captions for MP4 Export
        if (includeBurnedCaptions && plan.captions.isNotEmpty()) {
            effects.add(createCaptionOverlayEffect(plan.captions, plan.trimStartMs))
        }

        return effects
    }

    fun buildAudioProcessors(plan: AiEditPlan, includeSpeedProcessor: Boolean): List<AudioProcessor> {
        val processors = mutableListOf<AudioProcessor>()

        val pitch = when (plan.audioPreset) {
            AudioEnhancePreset.CHIPMUNK_FUN -> 1.38f
            AudioEnhancePreset.DEEP_EPIC -> 0.78f
            else -> 1.0f
        }
        val speed = if (includeSpeedProcessor) plan.speedMultiplier else 1.0f

        if (abs(speed - 1.0f) > 0.02f || abs(pitch - 1.0f) > 0.02f) {
            processors.add(
                SonicAudioProcessor().apply {
                    setSpeed(speed)
                    setPitch(pitch)
                },
            )
        }

        val gain = when (plan.audioPreset) {
            AudioEnhancePreset.MUTED -> 0f
            AudioEnhancePreset.STUDIO_VOICE_BOOST,
            AudioEnhancePreset.CINEMATIC_BASS -> (plan.volumeBoost * 1.18f).coerceAtMost(1.9f)
            else -> plan.volumeBoost
        }
        if (abs(gain - 1.0f) > 0.02f) {
            val mixing = ChannelMixingAudioProcessor()
            mixing.putChannelMixingMatrix(
                ChannelMixingMatrix.createForConstantGain(2, 2).scaleBy(gain),
            )
            mixing.putChannelMixingMatrix(
                ChannelMixingMatrix.createForConstantGain(1, 1).scaleBy(gain),
            )
            processors.add(mixing)
        }

        return processors
    }

    private fun createColorAndTransitionEffect(plan: AiEditPlan): RgbMatrix {
        return RgbMatrix { presentationTimeUs, _ ->
            val timeMs = presentationTimeUs / 1000f
            val base = filterMatrix(plan.visualFilter)
            val adjusted = applyColorAdjustments(
                matrix = base,
                brightness = plan.brightness,
                contrast = plan.contrast,
                saturation = plan.saturation,
            )

            when (plan.transitionStyle) {
                TransitionStyle.FLASH_WHITE -> {
                    val flashStrength = if (timeMs < 380f) (1f - timeMs / 380f) * 0.75f else 0f
                    if (flashStrength > 0f) addExposure(adjusted, flashStrength) else adjusted
                }
                TransitionStyle.FADE_BLACK -> {
                    val factor = if (timeMs < 550f) (timeMs / 550f).coerceIn(0.05f, 1f) else 1f
                    if (factor < 1f) scaleRgb(adjusted, factor) else adjusted
                }
                TransitionStyle.GLITCH_RGB -> {
                    val cycle = (timeMs % 2000f)
                    if (cycle < 140f) {
                        adjusted[0] *= 1.28f
                        adjusted[10] *= 1.28f
                    }
                    adjusted
                }
                else -> adjusted
            }
        }
    }

    private fun createMotionMatrixEffect(plan: AiEditPlan): MatrixTransformation {
        return MatrixTransformation { presentationTimeUs ->
            val tSec = presentationTimeUs / 1_000_000f
            val matrix = Matrix()
            when (plan.motionEffect) {
                MotionEffectPreset.KEN_BURNS_ZOOM -> {
                    val scale = 1.0f + (tSec * 0.03f).coerceAtMost(0.18f)
                    matrix.postScale(scale, scale)
                }
                MotionEffectPreset.BEAT_PULSE -> {
                    val beatPhase = tSec % 0.65f
                    val pulse = 1.03f + 0.07f * exp(-beatPhase * 8f)
                    matrix.postScale(pulse, pulse)
                }
                MotionEffectPreset.CINEMA_SHAKE -> {
                    val scale = 1.07f
                    val dx = sin(tSec * 19f) * 0.018f
                    val dy = sin(tSec * 23f + 1.1f) * 0.014f
                    matrix.postScale(scale, scale)
                    matrix.postTranslate(dx, dy)
                }
                MotionEffectPreset.DRAMATIC_PUSH_IN -> {
                    val p = (tSec / 0.9f).coerceIn(0f, 1f)
                    val scale = 1.24f - (0.24f * p)
                    matrix.postScale(scale, scale)
                }
                MotionEffectPreset.NONE -> {
                    if (plan.transitionStyle == TransitionStyle.ZOOM_BLUR && tSec < 0.45f) {
                        val p = tSec / 0.45f
                        val scale = 1.22f - 0.22f * p
                        matrix.postScale(scale, scale)
                    }
                }
            }
            matrix
        }
    }

    private fun createCaptionOverlayEffect(
        captions: List<CaptionCue>,
        trimStartMs: Long,
    ): OverlayEffect {
        val emptyBitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val renderedCache = mutableMapOf<String, Bitmap>()

        val overlay = object : BitmapOverlay() {
            override fun getBitmap(presentationTimeUs: Long): Bitmap {
                val absoluteMs = trimStartMs + (presentationTimeUs / 1000L)
                val activeCue = captions.firstOrNull { absoluteMs in it.startMs..it.endMs }
                    ?: return emptyBitmap
                return renderedCache.getOrPut(activeCue.id) {
                    renderCaptionBitmap(activeCue)
                }
            }

            override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
                return StaticOverlaySettings.Builder()
                    .setOverlayFrameAnchor(0f, -0.72f)
                    .setBackgroundFrameAnchor(0f, -0.72f)
                    .build()
            }
        }
        return OverlayEffect(listOf(overlay))
    }

    private fun renderCaptionBitmap(cue: CaptionCue): Bitmap {
        val width = 920
        val height = 200
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val textColor = when (cue.style) {
            CaptionStyle.POP_YELLOW -> Color.rgb(255, 214, 10)
            CaptionStyle.NEON_CYAN -> Color.rgb(0, 229, 255)
            CaptionStyle.BOLD_BOX, CaptionStyle.MINIMAL_SUBTITLE -> Color.WHITE
        }
        val bgColor = when (cue.style) {
            CaptionStyle.BOLD_BOX -> Color.argb(225, 11, 14, 23)
            CaptionStyle.NEON_CYAN -> Color.argb(185, 19, 24, 38)
            CaptionStyle.POP_YELLOW -> Color.argb(180, 12, 12, 18)
            CaptionStyle.MINIMAL_SUBTITLE -> Color.argb(145, 0, 0, 0)
        }

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = 46f
            isFakeBoldText = true
            setShadowLayer(8f, 0f, 3f, Color.BLACK)
        }

        val layout = StaticLayout.Builder
            .obtain(cue.text, 0, cue.text.length, textPaint, width - 80)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(2)
            .build()

        val boxHeight = (layout.height + 36f).coerceAtMost(height.toFloat() - 8f)
        val top = (height - boxHeight) / 2f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
        canvas.drawRoundRect(RectF(40f, top, width - 40f, top + boxHeight), 24f, 24f, bgPaint)

        canvas.save()
        canvas.translate(40f, top + 18f)
        layout.draw(canvas)
        canvas.restore()

        return bitmap
    }

    private fun filterMatrix(preset: VisualFilterPreset): FloatArray {
        return when (preset) {
            VisualFilterPreset.NONE -> identityMatrix()
            VisualFilterPreset.CINEMATIC_TEAL_ORANGE -> floatArrayOf(
                1.14f, 0.04f, -0.04f, 0f,
                0.02f, 1.03f, 0.05f, 0f,
                -0.08f, 0.04f, 1.12f, 0f,
                0.02f, 0.0f, 0.03f, 1f,
            )
            VisualFilterPreset.CYBER_NEON -> floatArrayOf(
                1.18f, -0.05f, 0.14f, 0f,
                -0.04f, 1.08f, 0.10f, 0f,
                0.14f, 0.08f, 1.24f, 0f,
                0.02f, -0.02f, 0.06f, 1f,
            )
            VisualFilterPreset.VINTAGE_FILM -> floatArrayOf(
                1.08f, 0.12f, 0.04f, 0f,
                0.08f, 0.98f, 0.02f, 0f,
                -0.04f, 0.04f, 0.80f, 0f,
                0.05f, 0.03f, -0.02f, 1f,
            )
            VisualFilterPreset.NOIR_DRAMATIC -> floatArrayOf(
                0.36f, 0.36f, 0.36f, 0f,
                0.56f, 0.56f, 0.56f, 0f,
                0.14f, 0.14f, 0.14f, 0f,
                -0.06f, -0.06f, -0.06f, 1f,
            )
            VisualFilterPreset.WARM_SUNSET -> floatArrayOf(
                1.18f, 0.05f, 0f, 0f,
                0.04f, 1.02f, 0f, 0f,
                -0.04f, 0f, 0.84f, 0f,
                0.04f, 0.01f, -0.03f, 1f,
            )
            VisualFilterPreset.CRISP_VLOG -> floatArrayOf(
                1.10f, 0.02f, 0f, 0f,
                0.02f, 1.10f, 0.02f, 0f,
                0f, 0.02f, 1.12f, 0f,
                0.02f, 0.02f, 0.02f, 1f,
            )
        }
    }

    private fun applyColorAdjustments(
        matrix: FloatArray,
        brightness: Float,
        contrast: Float,
        saturation: Float,
    ): FloatArray {
        val out = matrix.copyOf()
        val c = (1f + contrast).coerceIn(0.5f, 1.6f)
        val t = 0.5f * (1f - c) + brightness
        for (i in 0..2) {
            out[i] *= c
            out[4 + i] *= c
            out[8 + i] *= c
            out[12 + i] += t
        }
        if (abs(saturation) > 0.01f) {
            val s = (1f + saturation).coerceIn(0.1f, 2.0f)
            val invS = 1f - s
            val rW = 0.299f * invS
            val gW = 0.587f * invS
            val bW = 0.114f * invS
            out[0] = out[0] * (rW + s) + out[1] * rW + out[2] * rW
            out[5] = out[4] * gW + out[5] * (gW + s) + out[6] * gW
            out[10] = out[8] * bW + out[9] * bW + out[10] * (bW + s)
        }
        return out
    }

    private fun addExposure(matrix: FloatArray, amount: Float): FloatArray {
        val out = matrix.copyOf()
        out[12] += amount
        out[13] += amount
        out[14] += amount
        return out
    }

    private fun scaleRgb(matrix: FloatArray, factor: Float): FloatArray {
        val out = matrix.copyOf()
        for (i in 0..10) {
            if (i % 4 != 3) out[i] *= factor
        }
        return out
    }

    private fun identityMatrix(): FloatArray = floatArrayOf(
        1f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f,
        0f, 0f, 1f, 0f,
        0f, 0f, 0f, 1f,
    )
}
