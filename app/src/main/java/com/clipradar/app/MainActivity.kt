package com.clipradar.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.clipradar.app.ui.screens.EditClipScreen
import com.clipradar.app.ui.screens.LinkScanScreen
import com.clipradar.app.ui.theme.ClipRadarTheme

class MainActivity : ComponentActivity() {

    private val viewModel: ClipRadarViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingVideoIntent(intent)

        setContent {
            ClipRadarTheme {
                val state by viewModel.uiState.collectAsState()

                val singleVideoLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument()
                ) { uri ->
                    uri?.let {
                        runCatching {
                            contentResolver.takePersistableUriPermission(
                                it,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        }
                        viewModel.onSingleVideoPicked(it)
                    }
                }

                val folderLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocumentTree()
                ) { treeUri ->
                    treeUri?.let {
                        runCatching {
                            contentResolver.takePersistableUriPermission(
                                it,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        }
                        viewModel.onFolderPicked(it)
                    }
                }

                val subImportLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument()
                ) { uri ->
                    uri?.let { viewModel.importExternalSubtitle(it) }
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    viewModel.scanGallery()
                }

                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = state.activeTab == 0,
                                onClick = { viewModel.setActiveTab(0) },
                                icon = { Icon(Icons.Default.Search, contentDescription = null) },
                                label = { Text("Link & Scan") }
                            )
                            NavigationBarItem(
                                selected = state.activeTab == 1,
                                onClick = { viewModel.setActiveTab(1) },
                                icon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                label = { Text("Edit Klip") }
                            )
                        }
                    }
                ) { innerPadding ->
                    if (state.activeTab == 0) {
                        LinkScanScreen(
                            state = state,
                            onModeChange = viewModel::setSourceMode,
                            onYoutubeUrlChange = viewModel::setYoutubeUrl,
                            onScanYoutube = viewModel::scanYoutubePlaceholder,
                            onPickSingleVideo = {
                                singleVideoLauncher.launch(
                                    arrayOf("video/mp4", "video/x-matroska", "video/quicktime", "video/webm", "video/avi", "video/*")
                                )
                            },
                            onPickDownloadFolder = { folderLauncher.launch(null) },
                            onScanGallery = {
                                val perms = when {
                                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                                        arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                                        arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
                                    else ->
                                        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                                }
                                permissionLauncher.launch(perms)
                            },
                            onSelectOfflineVideo = viewModel::selectOfflineVideo,
                            onSearchQueryChange = viewModel::setSearchQuery,
                            onSortOrderChange = viewModel::setSortOrder,
                            onSelectAudioTrack = viewModel::setSelectedAudioTrack,
                            onExtractInternalSub = viewModel::extractInternalSubtitle,
                            onImportExternalSub = {
                                subImportLauncher.launch(arrayOf("*/*"))
                            },
                            onToggleSceneBoost = viewModel::setSceneBoostEnabled,
                            onAnalyzeOffline = viewModel::analyzeOfflineMoments,
                            onAnalyzeWithGemini = viewModel::analyzeWithGeminiPlaceholder,
                            onClearCache = viewModel::clearOfflineCache,
                            onManualRangeChange = viewModel::setManualRange,
                            onOpenManualClipInEditor = viewModel::openManualClipInEditor,
                            onOpenCandidateInEditor = viewModel::openCandidateInEditor,
                            modifier = Modifier.padding(innerPadding)
                        )
                    } else {
                        EditClipScreen(
                            videoUriString = state.selectedOfflineVideo?.uriString,
                            sampleSubtitleText = state.activeCaptionDraft,
                            subtitleStyle = state.subtitleStyle,
                            framingMode = state.framingMode,
                            avatarConfig = state.avatarConfig,
                            speakerTags = state.speakerTags,
                            showGuides = state.showGuides,
                            onSubtitleStyleChange = viewModel::setSubtitleStyle,
                            onFramingModeChange = viewModel::setFramingMode,
                            onAvatarConfigChange = viewModel::setAvatarConfig,
                            onAvatarPresetSelected = viewModel::applyAvatarPreset,
                            onCaptionDraftChange = viewModel::setActiveCaptionDraft,
                            onInsertSpeakerTag = viewModel::insertSpeakerTag,
                            onTranslateClipperStyle = viewModel::translateActiveClipWithGemini,
                            onToggleGuides = viewModel::toggleGuides,
                            onSaveDefaultStyle = viewModel::saveStyleAsDefault,
                            onExportDraft = { viewModel.exportClip(isDraft = true) },
                            onExportFinal = { viewModel.exportClip(isDraft = false) },
                            modifier = Modifier.padding(innerPadding)
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingVideoIntent(intent)
    }

    @Suppress("DEPRECATION")
    private fun handleIncomingVideoIntent(intent: Intent?) {
        if (intent == null) return
        val videoUri: Uri? = when (intent.action) {
            Intent.ACTION_SEND -> intent.getParcelableExtra(Intent.EXTRA_STREAM)
            Intent.ACTION_VIEW -> intent.data
            else -> null
        }
        if (videoUri != null) {
            viewModel.onSingleVideoPicked(videoUri)
        }
    }
}
