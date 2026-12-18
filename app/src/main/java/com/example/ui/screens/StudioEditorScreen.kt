package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AspectRatioPreset
import com.example.model.AudioEnhancePreset
import com.example.model.CaptionStyle
import com.example.model.MotionEffectPreset
import com.example.model.SoundEffectType
import com.example.model.TransitionStyle
import com.example.model.VisualFilterPreset
import com.example.ui.components.EditorToolPanels
import com.example.ui.components.ProTimelineTrack
import com.example.ui.components.VideoPreviewPlayer
import com.example.ui.theme.CoralBeat
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldExport
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.EditorToolTab
import com.example.viewmodel.ExportState
import com.example.viewmodel.StudioUiState

@Composable
fun StudioEditorScreen(
    state: StudioUiState,
    onBackHome: () -> Unit,
    onUndo: () -> Unit,
    onExportVideo: () -> Unit,
    onCancelExport: () -> Unit,
    onSelectTab: (EditorToolTab) -> Unit,
    onPromptChange: (String) -> Unit,
    onRunAiDirector: (String?) -> Unit,
    onToggleCompare: () -> Unit,
    onPlayheadUpdated: (Long) -> Unit,
    onPlayingChanged: (Boolean) -> Unit,
    onVisualFilterChange: (VisualFilterPreset) -> Unit,
    onMotionEffectChange: (MotionEffectPreset) -> Unit,
    onTransitionChange: (TransitionStyle) -> Unit,
    onAspectRatioChange: (AspectRatioPreset) -> Unit,
    onColorAdjustChange: (Float, Float, Float) -> Unit,
    onAudioPresetChange: (AudioEnhancePreset) -> Unit,
    onVolumeBoostChange: (Float) -> Unit,
    onAddSoundEffect: (SoundEffectType) -> Unit,
    onAuditionSoundEffect: (SoundEffectType) -> Unit,
    onRemoveSoundEffect: (String) -> Unit,
    onAddCaption: (String, CaptionStyle) -> Unit,
    onRemoveCaption: (String) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onTrimChange: (Long, Long) -> Unit,
) {
    val metadata = state.videoMetadata ?: return
    var seekRequestMs by remember { mutableStateOf<Long?>(null) }

    BackHandler {
        onBackHome()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioObsidian)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            // Top Studio Action Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    IconButton(
                        onClick = onBackHome,
                        modifier = Modifier.testTag("editor_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "العودة",
                            tint = TextPrimary,
                        )
                    }
                    Text(
                        text = state.editPlan.projectTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = onUndo,
                        enabled = state.undoStack.isNotEmpty(),
                        modifier = Modifier.testTag("undo_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = "تراجع",
                            tint = if (state.undoStack.isNotEmpty()) ElectricCyan else TextSecondary.copy(alpha = 0.35f),
                        )
                    }

                    Button(
                        onClick = onExportVideo,
                        modifier = Modifier
                            .height(42.dp)
                            .testTag("export_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldExport,
                            contentColor = StudioObsidian,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.export_video_cta),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            // Scrollable Studio Workspace
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                VideoPreviewPlayer(
                    metadata = metadata,
                    editPlan = state.editPlan,
                    compareOriginal = state.compareOriginal,
                    playheadMs = state.playheadMs,
                    isPlaying = state.isPlaying,
                    seekRequestMs = seekRequestMs,
                    onSeekConsumed = { seekRequestMs = null },
                    onPlayheadUpdated = onPlayheadUpdated,
                    onPlayingChanged = onPlayingChanged,
                    onToggleCompare = onToggleCompare,
                )

                ProTimelineTrack(
                    durationMs = metadata.durationMs,
                    playheadMs = state.playheadMs,
                    thumbnails = state.timelineThumbnails,
                    editPlan = state.editPlan,
                    onSeekToMs = { seekRequestMs = it },
                )

                if (state.exportState is ExportState.Error) {
                    Surface(
                        color = CoralBeat.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CoralBeat.copy(alpha = 0.5f)),
                    ) {
                        Text(
                            text = state.exportState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CoralBeat,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                EditorToolPanels(
                    activeTab = state.activeTab,
                    durationMs = metadata.durationMs,
                    editPlan = state.editPlan,
                    promptInput = state.promptInput,
                    aiState = state.aiState,
                    onPromptChange = onPromptChange,
                    onRunAiDirector = onRunAiDirector,
                    onVisualFilterChange = onVisualFilterChange,
                    onMotionEffectChange = onMotionEffectChange,
                    onTransitionChange = onTransitionChange,
                    onAspectRatioChange = onAspectRatioChange,
                    onColorAdjustChange = onColorAdjustChange,
                    onAudioPresetChange = onAudioPresetChange,
                    onVolumeBoostChange = onVolumeBoostChange,
                    onAddSoundEffect = onAddSoundEffect,
                    onAuditionSoundEffect = onAuditionSoundEffect,
                    onRemoveSoundEffect = onRemoveSoundEffect,
                    onAddCaption = onAddCaption,
                    onRemoveCaption = onRemoveCaption,
                    onSpeedChange = onSpeedChange,
                    onTrimChange = onTrimChange,
                )

                Spacer(Modifier.height(12.dp))
            }

            // Bottom CapCut-style Studio Tool Dock
            Surface(
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioBorder),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EditorToolTab.entries.forEach { tab ->
                        val selected = state.activeTab == tab
                        val icon = when (tab) {
                            EditorToolTab.AI_DIRECTOR -> Icons.Rounded.AutoAwesome
                            EditorToolTab.VFX -> Icons.Rounded.ColorLens
                            EditorToolTab.AUDIO_SFX -> Icons.Rounded.GraphicEq
                            EditorToolTab.CAPTIONS -> Icons.Rounded.ClosedCaption
                            EditorToolTab.SPEED_TRIM -> Icons.Rounded.Speed
                        }
                        Surface(
                            onClick = { onSelectTab(tab) },
                            color = if (selected) ElectricCyan.copy(alpha = 0.18f) else StudioSurfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (selected) ElectricCyan else StudioBorder,
                            ),
                            modifier = Modifier.testTag("tab_${tab.name.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (selected) ElectricCyan else TextSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = tab.labelAr,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) ElectricCyan else TextPrimary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.exportState is ExportState.Exporting) {
        AlertDialog(
            onDismissRequest = {},
            containerColor = StudioSurfaceElevated,
            title = {
                Text(
                    text = "جاري معالجة وتصدير الفيديو MP4...",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "يتم الآن دمج الفلاتر والمؤثرات البصرية والسمعية والكابشن بجودة عالية.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                    LinearProgressIndicator(
                        progress = { state.exportState.progressPercent / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp),
                        color = ElectricCyan,
                        trackColor = StudioObsidian,
                    )
                    Text(
                        text = "${state.exportState.progressPercent}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = onCancelExport) {
                    Text("إلغاء التصدير", color = CoralBeat)
                }
            },
        )
    }
}
