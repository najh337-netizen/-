package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AiEditPlan
import com.example.model.AspectRatioPreset
import com.example.model.AudioEnhancePreset
import com.example.model.CaptionStyle
import com.example.model.MotionEffectPreset
import com.example.model.SoundEffectType
import com.example.model.StudioTemplates
import com.example.model.TransitionStyle
import com.example.model.VisualFilterPreset
import com.example.ui.theme.AmberCaption
import com.example.ui.theme.CoralBeat
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldExport
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceCard
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.AiDirectorState
import com.example.viewmodel.EditorToolTab
import com.example.viewmodel.formatTimeShort

@Composable
fun EditorToolPanels(
    activeTab: EditorToolTab,
    durationMs: Long,
    editPlan: AiEditPlan,
    promptInput: String,
    aiState: AiDirectorState,
    onPromptChange: (String) -> Unit,
    onRunAiDirector: (String?) -> Unit,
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
    when (activeTab) {
        EditorToolTab.AI_DIRECTOR -> AiDirectorPanel(
            promptInput = promptInput,
            aiState = aiState,
            editPlan = editPlan,
            onPromptChange = onPromptChange,
            onRunAiDirector = onRunAiDirector,
        )
        EditorToolTab.VFX -> VisualEffectsPanel(
            editPlan = editPlan,
            onVisualFilterChange = onVisualFilterChange,
            onMotionEffectChange = onMotionEffectChange,
            onTransitionChange = onTransitionChange,
            onAspectRatioChange = onAspectRatioChange,
            onColorAdjustChange = onColorAdjustChange,
        )
        EditorToolTab.AUDIO_SFX -> AudioAndSfxPanel(
            editPlan = editPlan,
            onAudioPresetChange = onAudioPresetChange,
            onVolumeBoostChange = onVolumeBoostChange,
            onAddSoundEffect = onAddSoundEffect,
            onAuditionSoundEffect = onAuditionSoundEffect,
            onRemoveSoundEffect = onRemoveSoundEffect,
        )
        EditorToolTab.CAPTIONS -> CaptionsPanel(
            editPlan = editPlan,
            onAddCaption = onAddCaption,
            onRemoveCaption = onRemoveCaption,
            onGenerateAiCaptions = {
                onRunAiDirector("قم بتوليد ترجمة وكابشن عربي احترافي متزامن مع لقطات الفيديو بنمط POP_YELLOW مع الاحتفاظ بباقي الإعدادات.")
            },
        )
        EditorToolTab.SPEED_TRIM -> SpeedAndTrimPanel(
            durationMs = durationMs,
            editPlan = editPlan,
            onSpeedChange = onSpeedChange,
            onTrimChange = onTrimChange,
        )
    }
}

@Composable
private fun AiDirectorPanel(
    promptInput: String,
    aiState: AiDirectorState,
    editPlan: AiEditPlan,
    onPromptChange: (String) -> Unit,
    onRunAiDirector: (String?) -> Unit,
) {
    val isLoading = aiState is AiDirectorState.Analyzing

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = promptInput,
            onValueChange = onPromptChange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_prompt_input"),
            placeholder = {
                Text(
                    text = stringResource(R.string.ai_prompt_placeholder),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            },
            minLines = 2,
            maxLines = 4,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ElectricCyan,
                unfocusedBorderColor = StudioBorder,
                focusedContainerColor = StudioSurface,
                unfocusedContainerColor = StudioSurface,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
            ),
        )

        Button(
            onClick = { onRunAiDirector(null) },
            enabled = !isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("ai_apply_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = NeonViolet,
                contentColor = TextPrimary,
            ),
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = ElectricCyan,
                )
                Spacer(Modifier.width(10.dp))
                Text(aiState.stageLabel, style = MaterialTheme.typography.labelLarge)
            } else {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.ai_magic_apply),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        AnimatedVisibility(visible = aiState is AiDirectorState.Error) {
            val msg = (aiState as? AiDirectorState.Error)?.message.orEmpty()
            Surface(
                color = CoralBeat.copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, CoralBeat.copy(alpha = 0.5f)),
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CoralBeat,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        AnimatedVisibility(visible = aiState is AiDirectorState.Ready || editPlan.aiDirectorSummary.isNotBlank()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = StudioSurfaceCard),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, StudioBorder),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = EmeraldExport,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = editPlan.projectTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = ElectricCyan,
                        )
                        Text(
                            text = editPlan.aiDirectorSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                }
            }
        }

        Text(
            text = "قوالب CapCut AI الفورية (بضغطة واحدة)",
            style = MaterialTheme.typography.labelLarge,
            color = TextPrimary,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StudioTemplates.quickTemplates.forEach { tpl ->
                Card(
                    onClick = { if (!isLoading) onRunAiDirector(tpl.prompt) },
                    modifier = Modifier
                        .width(210.dp)
                        .testTag("template_${tpl.id}"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
                    border = BorderStroke(1.dp, StudioBorder),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Surface(
                            color = ElectricCyan.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(50),
                        ) {
                            Text(
                                text = tpl.badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                        Text(
                            text = tpl.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                        Text(
                            text = tpl.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            maxLines = 2,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VisualEffectsPanel(
    editPlan: AiEditPlan,
    onVisualFilterChange: (VisualFilterPreset) -> Unit,
    onMotionEffectChange: (MotionEffectPreset) -> Unit,
    onTransitionChange: (TransitionStyle) -> Unit,
    onAspectRatioChange: (AspectRatioPreset) -> Unit,
    onColorAdjustChange: (Float, Float, Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("فلاتر التلوين السينمائية (LUTs)", style = MaterialTheme.typography.labelLarge, color = ElectricCyan)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            VisualFilterPreset.entries.forEach { preset ->
                val selected = editPlan.visualFilter == preset
                FilterChip(
                    selected = selected,
                    onClick = { onVisualFilterChange(preset) },
                    label = { Text(preset.labelAr) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricCyan,
                        selectedLabelColor = StudioObsidian,
                    ),
                )
            }
        }

        Text("حركة الكاميرا والزوم (Motion VFX)", style = MaterialTheme.typography.labelLarge, color = NeonViolet)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MotionEffectPreset.entries.forEach { motion ->
                FilterChip(
                    selected = editPlan.motionEffect == motion,
                    onClick = { onMotionEffectChange(motion) },
                    label = { Text(motion.labelAr) },
                )
            }
        }

        Text("الانتقالات (Transitions)", style = MaterialTheme.typography.labelLarge, color = CoralBeat)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TransitionStyle.entries.forEach { trans ->
                FilterChip(
                    selected = editPlan.transitionStyle == trans,
                    onClick = { onTransitionChange(trans) },
                    label = { Text(trans.labelAr) },
                )
            }
        }

        Text("أبعاد الفيديو (Aspect Ratio)", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AspectRatioPreset.entries.forEach { ratio ->
                FilterChip(
                    selected = editPlan.aspectRatio == ratio,
                    onClick = { onAspectRatioChange(ratio) },
                    label = { Text("${ratio.ratioLabel} • ${ratio.labelAr}") },
                )
            }
        }

        // Color Fine-tuning Sliders
        ColorSliderRow(
            label = "الإضاءة",
            value = editPlan.brightness,
            range = -0.35f..0.35f,
            onValueChange = { b -> onColorAdjustChange(b, editPlan.contrast, editPlan.saturation) },
        )
        ColorSliderRow(
            label = "التباين",
            value = editPlan.contrast,
            range = -0.35f..0.35f,
            onValueChange = { c -> onColorAdjustChange(editPlan.brightness, c, editPlan.saturation) },
        )
        ColorSliderRow(
            label = "تشبع الألوان",
            value = editPlan.saturation,
            range = -0.8f..0.8f,
            onValueChange = { s -> onColorAdjustChange(editPlan.brightness, editPlan.contrast, s) },
        )
    }
}

@Composable
private fun ColorSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            modifier = Modifier.width(86.dp),
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = ElectricCyan,
                activeTrackColor = ElectricCyan,
            ),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AudioAndSfxPanel(
    editPlan: AiEditPlan,
    onAudioPresetChange: (AudioEnhancePreset) -> Unit,
    onVolumeBoostChange: (Float) -> Unit,
    onAddSoundEffect: (SoundEffectType) -> Unit,
    onAuditionSoundEffect: (SoundEffectType) -> Unit,
    onRemoveSoundEffect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("معالجة الصوت (Audio FX)", style = MaterialTheme.typography.labelLarge, color = ElectricCyan)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AudioEnhancePreset.entries.forEach { preset ->
                FilterChip(
                    selected = editPlan.audioPreset == preset,
                    onClick = { onAudioPresetChange(preset) },
                    label = { Text(preset.labelAr) },
                )
            }
        }

        ColorSliderRow(
            label = "مستوى الصوت",
            value = editPlan.volumeBoost,
            range = 0f..1.8f,
            onValueChange = onVolumeBoostChange,
        )

        Text(
            text = "إضافة مؤثر سمعي عند موضع المؤشر (اضغط للمعاينة والإضافة)",
            style = MaterialTheme.typography.labelLarge,
            color = CoralBeat,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SoundEffectType.entries.forEach { type ->
                OutlinedButton(
                    onClick = { onAddSoundEffect(type) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CoralBeat.copy(alpha = 0.55f)),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = CoralBeat,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(type.labelAr, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        if (editPlan.soundEffects.isNotEmpty()) {
            Text(
                text = "المؤثرات السمعية المضافة (${editPlan.soundEffects.size})",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
            )
            editPlan.soundEffects.forEach { cue ->
                Surface(
                    color = StudioSurfaceCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, StudioBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${cue.type.labelAr} • ${formatTimeShort(cue.timestampMs)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = CoralBeat,
                            )
                            if (cue.reason.isNotBlank()) {
                                Text(
                                    text = cue.reason,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                            }
                        }
                        Row {
                            IconButton(onClick = { onAuditionSoundEffect(cue.type) }) {
                                Icon(
                                    imageVector = Icons.Rounded.VolumeUp,
                                    contentDescription = "استماع",
                                    tint = ElectricCyan,
                                )
                            }
                            IconButton(onClick = { onRemoveSoundEffect(cue.id) }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "حذف المؤثر",
                                    tint = TextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CaptionsPanel(
    editPlan: AiEditPlan,
    onAddCaption: (String, CaptionStyle) -> Unit,
    onRemoveCaption: (String) -> Unit,
    onGenerateAiCaptions: () -> Unit,
) {
    var captionText by remember { mutableStateOf("") }
    var selectedStyle by remember { mutableStateOf(CaptionStyle.POP_YELLOW) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(
            onClick = onGenerateAiCaptions,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, AmberCaption.copy(alpha = 0.65f)),
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = AmberCaption,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("توليد كابشن تلقائي بالذكاء الاصطناعي", color = AmberCaption)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = captionText,
                onValueChange = { captionText = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("اكتب كابشن يظهر عند موضع المؤشر...") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )
            Button(
                onClick = {
                    onAddCaption(captionText, selectedStyle)
                    captionText = ""
                },
                modifier = Modifier.height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AmberCaption, contentColor = StudioObsidian),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "إضافة كابشن")
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CaptionStyle.entries.forEach { style ->
                FilterChip(
                    selected = selectedStyle == style,
                    onClick = { selectedStyle = style },
                    label = { Text(style.labelAr) },
                )
            }
        }

        editPlan.captions.forEach { cue ->
            Surface(
                color = StudioSurfaceCard,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, StudioBorder),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = cue.text,
                            style = MaterialTheme.typography.titleMedium,
                            color = AmberCaption,
                        )
                        Text(
                            text = "${formatTimeShort(cue.startMs)} → ${formatTimeShort(cue.endMs)} • ${cue.style.labelAr}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                    IconButton(onClick = { onRemoveCaption(cue.id) }) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "حذف الكابشن",
                            tint = TextSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedAndTrimPanel(
    durationMs: Long,
    editPlan: AiEditPlan,
    onSpeedChange: (Float) -> Unit,
    onTrimChange: (Long, Long) -> Unit,
) {
    val safeDuration = durationMs.coerceAtLeast(1000L).toFloat()
    val startVal = editPlan.trimStartMs.toFloat().coerceIn(0f, safeDuration - 500f)
    val endVal = editPlan.trimEndMs.toFloat().coerceIn(startVal + 500f, safeDuration)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "السرعة (Speed): ${"%.2f".format(editPlan.speedMultiplier)}x",
            style = MaterialTheme.typography.labelLarge,
            color = ElectricCyan,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                FilterChip(
                    selected = kotlin.math.abs(editPlan.speedMultiplier - spd) < 0.05f,
                    onClick = { onSpeedChange(spd) },
                    label = { Text("${spd}x") },
                )
            }
        }

        Text(
            text = "القص الذكي (Trim): ${formatTimeShort(editPlan.trimStartMs)} — ${formatTimeShort(editPlan.trimEndMs)}",
            style = MaterialTheme.typography.labelLarge,
            color = NeonViolet,
        )
        RangeSlider(
            value = startVal..endVal,
            onValueChange = { range ->
                val newStart = range.start.toLong()
                val newEnd = range.endInclusive.toLong().coerceAtLeast(newStart + 500L)
                onTrimChange(newStart, newEnd)
            },
            valueRange = 0f..safeDuration,
            colors = SliderDefaults.colors(
                thumbColor = ElectricCyan,
                activeTrackColor = ElectricCyan,
            ),
        )
    }
}
