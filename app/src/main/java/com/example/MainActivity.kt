package com.example

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.ui.screens.ExportResultScreen
import com.example.ui.screens.StudioEditorScreen
import com.example.ui.screens.StudioHomeScreen
import com.example.ui.theme.CutMindTheme
import com.example.viewmodel.AiDirectorState
import com.example.viewmodel.ExportState
import com.example.viewmodel.StudioScreen
import com.example.viewmodel.StudioViewModel
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            CutMindTheme {
                val studioViewModel: StudioViewModel = viewModel()
                val uiState by studioViewModel.uiState.collectAsStateWithLifecycle()

                var pendingCaptureUri by remember { mutableStateOf<Uri?>(null) }

                val videoPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia(),
                ) { uri ->
                    if (uri != null) {
                        studioViewModel.loadPickedVideo(uri)
                    }
                }

                val captureVideoLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CaptureVideo(),
                ) { success ->
                    val captured = pendingCaptureUri
                    if (success && captured != null) {
                        studioViewModel.loadPickedVideo(captured)
                    }
                }

                when (uiState.screen) {
                    StudioScreen.HOME -> {
                        val homeError = (uiState.aiState as? AiDirectorState.Error)?.message
                        StudioHomeScreen(
                            isPreparingVideo = uiState.isPreparingVideo,
                            lastProjectSummary = uiState.lastProjectSummary,
                            totalExportsCount = uiState.totalExportsCount,
                            errorMessage = homeError,
                            onPickVideo = {
                                videoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly),
                                )
                            },
                            onRecordVideo = {
                                val outDir = File(filesDir, "videos").apply { mkdirs() }
                                val outFile = File(outDir, "capture_${System.currentTimeMillis()}.mp4")
                                val uri = FileProvider.getUriForFile(
                                    this@MainActivity,
                                    "$packageName.fileprovider",
                                    outFile,
                                )
                                pendingCaptureUri = uri
                                captureVideoLauncher.launch(uri)
                            },
                            onCreateSampleVideo = {
                                studioViewModel.createAndLoadSampleVideo()
                            },
                        )
                    }

                    StudioScreen.EDITOR -> {
                        StudioEditorScreen(
                            state = uiState,
                            onBackHome = studioViewModel::navigateBackToHome,
                            onUndo = studioViewModel::undoLastEdit,
                            onExportVideo = studioViewModel::exportEditedVideo,
                            onCancelExport = studioViewModel::cancelExport,
                            onSelectTab = studioViewModel::selectTab,
                            onPromptChange = studioViewModel::updatePromptInput,
                            onRunAiDirector = studioViewModel::runAiDirector,
                            onToggleCompare = studioViewModel::toggleCompareOriginal,
                            onPlayheadUpdated = studioViewModel::updatePlayhead,
                            onPlayingChanged = studioViewModel::setPlaying,
                            onVisualFilterChange = studioViewModel::updateVisualFilter,
                            onMotionEffectChange = studioViewModel::updateMotionEffect,
                            onTransitionChange = studioViewModel::updateTransition,
                            onAspectRatioChange = studioViewModel::updateAspectRatio,
                            onColorAdjustChange = studioViewModel::updateColorAdjustments,
                            onAudioPresetChange = studioViewModel::updateAudioPreset,
                            onVolumeBoostChange = studioViewModel::updateVolumeBoost,
                            onAddSoundEffect = studioViewModel::addManualSoundEffect,
                            onAuditionSoundEffect = studioViewModel::auditionSoundEffect,
                            onRemoveSoundEffect = studioViewModel::removeSoundEffect,
                            onAddCaption = studioViewModel::addManualCaption,
                            onRemoveCaption = studioViewModel::removeCaption,
                            onSpeedChange = studioViewModel::updateSpeed,
                            onTrimChange = studioViewModel::updateTrimRange,
                        )
                    }

                    StudioScreen.EXPORT_RESULT -> {
                        val success = uiState.exportState as? ExportState.Success
                        if (success != null) {
                            ExportResultScreen(
                                exportSuccess = success,
                                editPlan = uiState.editPlan,
                                onSaveToGallery = studioViewModel::saveExportToGallery,
                                onBackToEditor = studioViewModel::navigateBackToEditor,
                                onBackToHome = studioViewModel::navigateBackToHome,
                            )
                        } else {
                            studioViewModel.navigateBackToEditor()
                        }
                    }
                }
            }
        }
    }
}
