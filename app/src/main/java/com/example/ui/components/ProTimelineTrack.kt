package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.model.AiEditPlan
import com.example.ui.theme.AmberCaption
import com.example.ui.theme.CoralBeat
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextSecondary
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun ProTimelineTrack(
    durationMs: Long,
    playheadMs: Long,
    thumbnails: List<Bitmap>,
    editPlan: AiEditPlan,
    onSeekToMs: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeDuration = durationMs.coerceAtLeast(1000L)
    val playheadFraction = (playheadMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val trimStartFraction = (editPlan.trimStartMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val trimEndFraction = (editPlan.trimEndMs.toFloat() / safeDuration.toFloat()).coerceIn(trimStartFraction, 1f)

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = StudioSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, StudioBorder),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
                .pointerInput(safeDuration) {
                    detectTapGestures { offset ->
                        val fraction = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        onSeekToMs((fraction * safeDuration).toLong())
                    }
                },
        ) {
            val totalWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val trackMaxWidth = maxWidth
            val needleOffsetPx = (playheadFraction * totalWidthPx).roundToInt()

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // 1. Video Frames Strip + Active Trim Window
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioObsidian),
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        if (thumbnails.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(StudioSurfaceElevated),
                            )
                        } else {
                            thumbnails.forEach { bmp ->
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                        }
                    }

                    // Dim outside trim region
                    if (trimStartFraction > 0.01f) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(trimStartFraction)
                                .background(Color.Black.copy(alpha = 0.65f)),
                        )
                    }
                    if (trimEndFraction < 0.99f) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight()
                                .fillMaxWidth((1f - trimEndFraction).coerceIn(0f, 1f))
                                .background(Color.Black.copy(alpha = 0.65f)),
                        )
                    }

                    // Active Trim Border
                    Box(
                        modifier = Modifier
                            .offset { IntOffset((trimStartFraction * totalWidthPx).roundToInt(), 0) }
                            .width(trackMaxWidth * (trimEndFraction - trimStartFraction).coerceAtLeast(0.05f))
                            .fillMaxHeight()
                            .border(2.dp, ElectricCyan, RoundedCornerShape(8.dp)),
                    )
                }

                // 2. Audio Waveform & SFX Markers Track
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioSurfaceElevated),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val barCount = 48
                        val step = size.width / barCount
                        for (i in 0 until barCount) {
                            val t = i.toFloat() / barCount
                            val barH = size.height * (0.25f + 0.65f * abs(sin(t * 16f + editPlan.speedMultiplier)))
                            val isActive = t in trimStartFraction..trimEndFraction
                            drawLine(
                                color = if (isActive) NeonViolet.copy(alpha = 0.75f) else TextSecondary.copy(alpha = 0.25f),
                                start = Offset(i * step + step * 0.5f, (size.height - barH) / 2f),
                                end = Offset(i * step + step * 0.5f, (size.height + barH) / 2f),
                                strokeWidth = 3f,
                            )
                        }
                    }

                    // SFX Markers along audio track
                    editPlan.soundEffects.forEach { cue ->
                        val frac = (cue.timestampMs.toFloat() / safeDuration.toFloat()).coerceIn(0.02f, 0.96f)
                        Surface(
                            modifier = Modifier
                                .offset { IntOffset((frac * totalWidthPx).roundToInt() - 10, 0) }
                                .size(20.dp),
                            color = CoralBeat,
                            shape = CircleShape,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = cue.type.labelAr,
                                tint = Color.White,
                                modifier = Modifier.padding(3.dp),
                            )
                        }
                    }

                    if (editPlan.soundEffects.isEmpty()) {
                        Text(
                            text = "مسار الصوت و SFX (${editPlan.musicMood})",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                }

                // 3. Captions Track
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioObsidian),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (editPlan.captions.isEmpty()) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ClosedCaption,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "مسار الكابشن والترجمة",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }
                    } else {
                        editPlan.captions.forEach { cue ->
                            val startFrac = (cue.startMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 0.95f)
                            val lenFrac = ((cue.endMs - cue.startMs).toFloat() / safeDuration.toFloat()).coerceIn(0.06f, 1f - startFrac)
                            Surface(
                                modifier = Modifier
                                    .offset { IntOffset((startFrac * totalWidthPx).roundToInt(), 0) }
                                    .width(trackMaxWidth * lenFrac)
                                    .height(20.dp),
                                color = AmberCaption.copy(alpha = 0.25f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, AmberCaption.copy(alpha = 0.7f)),
                            ) {
                                Text(
                                    text = cue.text,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberCaption,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Playhead Vertical Needle across all tracks
            Box(
                modifier = Modifier
                    .offset { IntOffset(needleOffsetPx.coerceIn(0, (totalWidthPx - 4f).roundToInt()), 0) }
                    .width(2.5.dp)
                    .height(108.dp)
                    .background(Color.White),
            )
        }
    }
}
