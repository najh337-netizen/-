package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.example.ai.GeminiVideoEditorService
import com.example.media.SampleVideoGenerator
import com.example.media.SoundEffectSynthesizer
import com.example.media.VideoExportEngine
import com.example.media.VideoMetadataExtractor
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

private val Application.studioDataStore by preferencesDataStore(name = "cutmind_prefs")

enum class StudioScreen {
    HOME,
    EDITOR,
    EXPORT_RESULT,
}

enum class EditorToolTab(val labelAr: String) {
    AI_DIRECTOR("المخرج AI"),
    VFX("مؤثرات بصرية"),
    AUDIO_SFX("صوت و SFX"),
    CAPTIONS("كابشن وترجمة"),
    SPEED_TRIM("السرعة والقص"),
}

sealed interface AiDirectorState {
    data object Idle : AiDirectorState
    data class Analyzing(val stageLabel: String) : AiDirectorState
    data class Ready(val summary: String) : AiDirectorState
    data class Error(val message: String) : AiDirectorState
}

sealed interface ExportState {
    data object Idle : ExportState
    data class Exporting(val progressPercent: Int) : ExportState
    data class Success(
        val outputFile: File,
        val shareUri: Uri,
        val savedToGallery: Boolean = false,
        val galleryMessage: String? = null,
    ) : ExportState
    data class Error(val message: String) : ExportState
}

data class StudioUiState(
    val screen: StudioScreen = StudioScreen.HOME,
    val videoMetadata: VideoMetadata? = null,
    val timelineThumbnails: List<Bitmap> = emptyList(),
    val editPlan: AiEditPlan = AiEditPlan(),
    val undoStack: List<AiEditPlan> = emptyList(),
    val activeTab: EditorToolTab = EditorToolTab.AI_DIRECTOR,
    val promptInput: String = "",
    val aiState: AiDirectorState = AiDirectorState.Idle,
    val exportState: ExportState = ExportState.Idle,
    val isPreparingVideo: Boolean = false,
    val compareOriginal: Boolean = false,
    val playheadMs: Long = 0L,
    val isPlaying: Boolean = false,
    val lastProjectSummary: String? = null,
    val totalExportsCount: Int = 0,
)

@OptIn(UnstableApi::class)
class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val aiService = GeminiVideoEditorService()
    private val sfxSynth = SoundEffectSynthesizer(application)
    private val exportEngine = VideoExportEngine(application)

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private var lastTriggeredSfxId: String? = null

    init {
        viewModelScope.launch {
            sfxSynth.ensureInitialized()
        }
        viewModelScope.launch {
            application.studioDataStore.data.map { prefs ->
                Pair(
                    prefs[stringPreferencesKey("last_summary")],
                    prefs[intPreferencesKey("exports_count")] ?: 0,
                )
            }.collect { (summary, count) ->
                _uiState.update {
                    it.copy(lastProjectSummary = summary, totalExportsCount = count)
                }
            }
        }
    }

    fun loadPickedVideo(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isPreparingVideo = true) }
            try {
                val context = getApplication<Application>()
                val metadata = VideoMetadataExtractor.extractMetadata(context, uri)
                val thumbs = VideoMetadataExtractor.extractTimelineThumbnails(
                    context = context,
                    uri = uri,
                    durationMs = metadata.durationMs,
                )
                openEditorWithVideo(metadata, thumbs)
            } catch (e: Exception) {
                Log.e("StudioViewModel", "Failed loading video", e)
                _uiState.update {
                    it.copy(
                        isPreparingVideo = false,
                        aiState = AiDirectorState.Error("تعذر فتح الفيديو المحدد: ${e.localizedMessage ?: "خطأ غير معروف"}"),
                    )
                }
            }
        }
    }

    fun createAndLoadSampleVideo() {
        viewModelScope.launch {
            _uiState.update { it.copy(isPreparingVideo = true) }
            try {
                val context = getApplication<Application>()
                val metadata = SampleVideoGenerator.generateSampleReel(context)
                val thumbs = VideoMetadataExtractor.extractTimelineThumbnails(
                    context = context,
                    uri = Uri.parse(metadata.uriString),
                    durationMs = metadata.durationMs,
                )
                openEditorWithVideo(metadata, thumbs)
            } catch (e: Exception) {
                Log.e("StudioViewModel", "Failed generating sample video", e)
                _uiState.update {
                    it.copy(
                        isPreparingVideo = false,
                        aiState = AiDirectorState.Error("تعذر إنشاء الفيديو التجريبي: ${e.localizedMessage ?: ""}"),
                    )
                }
            }
        }
    }

    private fun openEditorWithVideo(metadata: VideoMetadata, thumbs: List<Bitmap>) {
        val initialPlan = AiEditPlan(
            projectTitle = metadata.title,
            trimStartMs = 0L,
            trimEndMs = metadata.durationMs,
        )
        _uiState.update {
            it.copy(
                screen = StudioScreen.EDITOR,
                videoMetadata = metadata,
                timelineThumbnails = thumbs,
                editPlan = initialPlan,
                undoStack = emptyList(),
                activeTab = EditorToolTab.AI_DIRECTOR,
                aiState = AiDirectorState.Idle,
                exportState = ExportState.Idle,
                isPreparingVideo = false,
                compareOriginal = false,
                playheadMs = 0L,
            )
        }
    }

    fun navigateBackToHome() {
        exportEngine.cancel()
        _uiState.update {
            it.copy(
                screen = StudioScreen.HOME,
                exportState = ExportState.Idle,
                isPlaying = false,
            )
        }
    }

    fun navigateBackToEditor() {
        _uiState.update {
            it.copy(
                screen = StudioScreen.EDITOR,
                exportState = ExportState.Idle,
            )
        }
    }

    fun selectTab(tab: EditorToolTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun updatePromptInput(value: String) {
        _uiState.update { it.copy(promptInput = value) }
    }

    fun toggleCompareOriginal() {
        _uiState.update { it.copy(compareOriginal = !it.compareOriginal) }
    }

    fun setPlaying(playing: Boolean) {
        _uiState.update { it.copy(isPlaying = playing) }
        if (!playing) lastTriggeredSfxId = null
    }

    fun updatePlayhead(positionMs: Long) {
        val state = _uiState.value
        _uiState.update { it.copy(playheadMs = positionMs) }
        if (state.isPlaying && !state.compareOriginal) {
            val hitCue = state.editPlan.soundEffects.firstOrNull { cue ->
                kotlin.math.abs(cue.timestampMs - positionMs) <= 130L && cue.id != lastTriggeredSfxId
            }
            if (hitCue != null) {
                lastTriggeredSfxId = hitCue.id
                sfxSynth.play(hitCue.type, hitCue.intensity)
            }
        }
    }

    fun auditionSoundEffect(type: SoundEffectType) {
        sfxSynth.play(type, 0.9f)
    }

    fun runAiDirector(customPrompt: String? = null) {
        val state = _uiState.value
        val metadata = state.videoMetadata ?: return
        val effectivePrompt = (customPrompt ?: state.promptInput).trim()
        if (effectivePrompt.isEmpty()) {
            _uiState.update {
                it.copy(aiState = AiDirectorState.Error("اكتب ما تريده في الفيديو أولاً أو اختر قالباً جاهزاً."))
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    promptInput = if (customPrompt != null) customPrompt else it.promptInput,
                    aiState = AiDirectorState.Analyzing("جاري تحليل الفيديو بالذكاء الاصطناعي وبناء خطة المونتاج..."),
                )
            }
            try {
                val context = getApplication<Application>()
                val newPlan = aiService.generateEditPlan(
                    context = context,
                    metadata = metadata,
                    userPrompt = effectivePrompt,
                    currentPlan = state.editPlan,
                )
                saveLastSummary(newPlan.aiDirectorSummary)
                _uiState.update { current ->
                    current.copy(
                        undoStack = (current.undoStack + current.editPlan).takeLast(12),
                        editPlan = newPlan,
                        compareOriginal = false,
                        aiState = AiDirectorState.Ready(newPlan.aiDirectorSummary),
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("StudioViewModel", "AI edit plan timed out", e)
                _uiState.update {
                    it.copy(aiState = AiDirectorState.Error("انتهت مهلة تحليل الذكاء الاصطناعي. حاول مجدداً بأمر أقصر."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("StudioViewModel", "AI Director failed", e)
                _uiState.update {
                    it.copy(
                        aiState = AiDirectorState.Error(
                            e.localizedMessage ?: "تعذر تنفيذ طلب الذكاء الاصطناعي.",
                        ),
                    )
                }
            }
        }
    }

    fun undoLastEdit() {
        _uiState.update { state ->
            val previous = state.undoStack.lastOrNull() ?: return@update state
            state.copy(
                editPlan = previous,
                undoStack = state.undoStack.dropLast(1),
            )
        }
    }

    fun updatePlan(transform: (AiEditPlan) -> AiEditPlan) {
        _uiState.update { state ->
            state.copy(
                undoStack = (state.undoStack + state.editPlan).takeLast(12),
                editPlan = transform(state.editPlan),
                compareOriginal = false,
            )
        }
    }

    fun addManualSoundEffect(type: SoundEffectType) {
        val currentPos = _uiState.value.playheadMs.coerceAtLeast(_uiState.value.editPlan.trimStartMs)
        sfxSynth.play(type, 0.9f)
        updatePlan { plan ->
            val cue = SoundEffectCue(
                id = UUID.randomUUID().toString(),
                type = type,
                timestampMs = currentPos,
                intensity = 0.9f,
                reason = "مضاف يدوياً عند ${formatTimeShort(currentPos)}",
            )
            plan.copy(soundEffects = (plan.soundEffects + cue).sortedBy { it.timestampMs })
        }
    }

    fun removeSoundEffect(id: String) {
        updatePlan { plan ->
            plan.copy(soundEffects = plan.soundEffects.filterNot { it.id == id })
        }
    }

    fun addManualCaption(text: String, style: CaptionStyle) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val state = _uiState.value
        val start = state.playheadMs.coerceIn(state.editPlan.trimStartMs, state.editPlan.trimEndMs)
        val end = (start + 2000L).coerceAtMost(state.editPlan.trimEndMs.coerceAtLeast(start + 500L))
        updatePlan { plan ->
            val cue = CaptionCue(
                id = UUID.randomUUID().toString(),
                startMs = start,
                endMs = end,
                text = clean,
                style = style,
            )
            plan.copy(captions = (plan.captions + cue).sortedBy { it.startMs })
        }
    }

    fun removeCaption(id: String) {
        updatePlan { plan ->
            plan.copy(captions = plan.captions.filterNot { it.id == id })
        }
    }

    fun updateVisualFilter(filter: VisualFilterPreset) = updatePlan { it.copy(visualFilter = filter) }
    fun updateMotionEffect(motion: MotionEffectPreset) = updatePlan { it.copy(motionEffect = motion) }
    fun updateTransition(transition: TransitionStyle) = updatePlan { it.copy(transitionStyle = transition) }
    fun updateAudioPreset(preset: AudioEnhancePreset) = updatePlan { it.copy(audioPreset = preset) }
    fun updateAspectRatio(ratio: AspectRatioPreset) = updatePlan { it.copy(aspectRatio = ratio) }
    fun updateSpeed(speed: Float) = updatePlan { it.copy(speedMultiplier = speed.coerceIn(0.5f, 2.5f)) }
    fun updateVolumeBoost(gain: Float) = updatePlan { it.copy(volumeBoost = gain.coerceIn(0f, 1.8f)) }
    fun updateColorAdjustments(brightness: Float, contrast: Float, saturation: Float) =
        updatePlan { it.copy(brightness = brightness, contrast = contrast, saturation = saturation) }
    fun updateTrimRange(startMs: Long, endMs: Long) =
        updatePlan { it.copy(trimStartMs = startMs, trimEndMs = endMs) }

    fun exportEditedVideo() {
        val state = _uiState.value
        val metadata = state.videoMetadata ?: return
        _uiState.update { it.copy(exportState = ExportState.Exporting(0), isPlaying = false) }
        exportEngine.startExport(
            metadata = metadata,
            plan = state.editPlan,
            onProgress = { pct ->
                _uiState.update { it.copy(exportState = ExportState.Exporting(pct)) }
            },
            onCompleted = { file, shareUri ->
                viewModelScope.launch {
                    incrementExportCount()
                }
                _uiState.update {
                    it.copy(
                        screen = StudioScreen.EXPORT_RESULT,
                        exportState = ExportState.Success(outputFile = file, shareUri = shareUri),
                    )
                }
            },
            onError = { msg ->
                _uiState.update { it.copy(exportState = ExportState.Error(msg)) }
            },
        )
    }

    fun cancelExport() {
        exportEngine.cancel()
        _uiState.update { it.copy(exportState = ExportState.Idle) }
    }

    fun saveExportToGallery() {
        val successState = _uiState.value.exportState as? ExportState.Success ?: return
        viewModelScope.launch {
            try {
                exportEngine.saveToGallery(
                    sourceFile = successState.outputFile,
                    displayTitle = _uiState.value.editPlan.projectTitle,
                )
                _uiState.update {
                    it.copy(
                        exportState = successState.copy(
                            savedToGallery = true,
                            galleryMessage = "تم حفظ الفيديو في معرض الصور (Movies/CutMind).",
                        ),
                    )
                }
            } catch (e: Exception) {
                Log.e("StudioViewModel", "Failed saving to gallery", e)
                _uiState.update {
                    it.copy(
                        exportState = successState.copy(
                            galleryMessage = "تعذر الحفظ في المعرض: ${e.localizedMessage ?: ""}",
                        ),
                    )
                }
            }
        }
    }

    private suspend fun saveLastSummary(summary: String) {
        getApplication<Application>().studioDataStore.edit { prefs ->
            prefs[stringPreferencesKey("last_summary")] = summary
        }
    }

    private suspend fun incrementExportCount() {
        getApplication<Application>().studioDataStore.edit { prefs ->
            val key = intPreferencesKey("exports_count")
            prefs[key] = (prefs[key] ?: 0) + 1
        }
    }

    override fun onCleared() {
        super.onCleared()
        exportEngine.cancel()
        sfxSynth.release()
    }
}

fun formatTimeShort(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    val tenths = ((ms % 1000L) / 100L).coerceIn(0L, 9L)
    return "%02d:%02d.%d".format(min, sec, tenths)
}
