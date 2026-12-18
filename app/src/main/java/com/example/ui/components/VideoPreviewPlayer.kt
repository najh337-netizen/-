package com.example.ui.components

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.media.VideoEffectsBuilder
import com.example.model.AiEditPlan
import com.example.model.AudioEnhancePreset
import com.example.model.CaptionStyle
import com.example.model.VideoMetadata
import com.example.ui.theme.AmberCaption
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.viewmodel.formatTimeShort
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun VideoPreviewPlayer(
    metadata: VideoMetadata,
    editPlan: AiEditPlan,
    compareOriginal: Boolean,
    playheadMs: Long,
    isPlaying: Boolean,
    seekRequestMs: Long?,
    onSeekConsumed: () -> Unit,
    onPlayheadUpdated: (Long) -> Unit,
    onPlayingChanged: (Boolean) -> Unit,
    onToggleCompare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    val exoPlayer = remember(metadata.uriString) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                onPlayingChanged(playing)
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Re-apply Clipping, Real-Time OpenGL Video Effects, Speed, and Volume whenever plan or compare mode changes
    LaunchedEffect(
        metadata.uriString,
        editPlan.trimStartMs,
        editPlan.trimEndMs,
        editPlan.visualFilter,
        editPlan.brightness,
        editPlan.contrast,
        editPlan.saturation,
        editPlan.motionEffect,
        editPlan.transitionStyle,
        editPlan.aspectRatio,
        editPlan.speedMultiplier,
        editPlan.audioPreset,
        editPlan.volumeBoost,
        compareOriginal,
    ) {
        val wasPlaying = exoPlayer.isPlaying
        val currentOffset = exoPlayer.currentPosition.coerceAtLeast(0L)

        val clipStart = if (compareOriginal) 0L else editPlan.trimStartMs
        val clipEnd = if (compareOriginal) metadata.durationMs else editPlan.trimEndMs

        val clipping = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(clipStart.coerceAtLeast(0L))
            .apply {
                if (clipEnd > clipStart) {
                    setEndPositionMs(clipEnd)
                }
            }
            .build()

        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(metadata.uriString))
            .setClippingConfiguration(clipping)
            .build()

        val effects = if (compareOriginal) {
            emptyList()
        } else {
            VideoEffectsBuilder.buildVideoEffects(
                plan = editPlan,
                includeBurnedCaptions = false,
            )
        }

        exoPlayer.setVideoEffects(effects)
        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.setPlaybackSpeed(if (compareOriginal) 1.0f else editPlan.speedMultiplier)
        exoPlayer.volume = when {
            compareOriginal -> 1.0f
            editPlan.audioPreset == AudioEnhancePreset.MUTED -> 0f
            else -> editPlan.volumeBoost.coerceIn(0f, 1.0f)
        }
        exoPlayer.prepare()
        if (currentOffset > 0L) {
            exoPlayer.seekTo(currentOffset.coerceAtMost((clipEnd - clipStart).coerceAtLeast(100L)))
        }
        exoPlayer.playWhenReady = wasPlaying
    }

    LaunchedEffect(seekRequestMs) {
        if (seekRequestMs != null) {
            val baseOffset = if (compareOriginal) 0L else editPlan.trimStartMs
            val relativeSeek = (seekRequestMs - baseOffset).coerceAtLeast(0L)
            exoPlayer.seekTo(relativeSeek)
            onSeekConsumed()
        }
    }

    // Track real-time playhead at ~16fps for smooth timeline needle & SFX sync
    LaunchedEffect(exoPlayer, isPlaying, editPlan.trimStartMs, compareOriginal) {
        while (true) {
            val baseOffset = if (compareOriginal) 0L else editPlan.trimStartMs
            onPlayheadUpdated(baseOffset + exoPlayer.currentPosition.coerceAtLeast(0L))
            delay(if (isPlaying) 60L else 220L)
        }
    }

    val activeCaption = if (compareOriginal) {
        null
    } else {
        editPlan.captions.firstOrNull { playheadMs in it.startMs..it.endMs }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Video Surface Frame
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        player = exoPlayer
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) {
                        view.player = exoPlayer
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )

            // Active Effect Status Badge (Top-Start)
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    color = StudioObsidian.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(
                        1.dp,
                        if (compareOriginal) Color.White.copy(alpha = 0.4f) else ElectricCyan.copy(alpha = 0.6f),
                    ),
                ) {
                    Text(
                        text = if (compareOriginal) "الأصل (قبل التعديل)" else "AI • ${editPlan.visualFilter.badge} • ${editPlan.speedMultiplier}x",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (compareOriginal) Color.White else ElectricCyan,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            // Compare Original Button (Top-End)
            IconButton(
                onClick = onToggleCompare,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .testTag("compare_original_button"),
            ) {
                Surface(
                    color = if (compareOriginal) ElectricCyan else StudioObsidian.copy(alpha = 0.75f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, StudioBorder),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Compare,
                        contentDescription = "مقارنة بالأصل",
                        tint = if (compareOriginal) StudioObsidian else Color.White,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(18.dp),
                    )
                }
            }

            // Live CapCut-Style Caption Preview Overlay
            androidx.compose.animation.AnimatedVisibility(
                visible = activeCaption != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
            ) {
                activeCaption?.let { cue ->
                    val (bgColor, textColor) = when (cue.style) {
                        CaptionStyle.POP_YELLOW -> StudioObsidian.copy(alpha = 0.78f) to AmberCaption
                        CaptionStyle.NEON_CYAN -> StudioSurfaceElevated.copy(alpha = 0.85f) to ElectricCyan
                        CaptionStyle.BOLD_BOX -> StudioObsidian.copy(alpha = 0.92f) to Color.White
                        CaptionStyle.MINIMAL_SUBTITLE -> Color.Black.copy(alpha = 0.55f) to Color.White
                    }
                    Surface(
                        color = bgColor,
                        shape = RoundedCornerShape(12.dp),
                        border = if (cue.style == CaptionStyle.NEON_CYAN) {
                            BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f))
                        } else {
                            null
                        },
                    ) {
                        Text(
                            text = cue.text,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = textColor,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        // Transport Controls Bar
        Surface(
            color = StudioSurface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, StudioBorder),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatTimeShort(playheadMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan,
                )

                IconButton(
                    onClick = {
                        if (exoPlayer.isPlaying) {
                            exoPlayer.pause()
                        } else {
                            exoPlayer.play()
                        }
                    },
                    modifier = Modifier.testTag("play_pause_button"),
                ) {
                    Surface(
                        color = ElectricCyan,
                        shape = CircleShape,
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "إيقاف" else "تشغيل",
                            tint = StudioObsidian,
                            modifier = Modifier
                                .padding(6.dp)
                                .size(22.dp),
                        )
                    }
                }

                val activeDuration = (editPlan.trimEndMs - editPlan.trimStartMs)
                    .coerceAtLeast(500L)
                Text(
                    text = formatTimeShort(activeDuration),
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonViolet,
                )
            }
        }
    }
}
