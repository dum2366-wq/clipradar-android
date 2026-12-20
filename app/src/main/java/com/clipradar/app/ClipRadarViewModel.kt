package com.clipradar.app

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import com.clipradar.app.data.AvatarCornerPreset
import com.clipradar.app.data.ClipEntity
import com.clipradar.app.data.ClipRadarDatabase
import com.clipradar.app.data.DefaultStyleEntity
import com.clipradar.app.data.FramingMode
import com.clipradar.app.data.OfflineMediaProbeResult
import com.clipradar.app.data.OfflineSortOrder
import com.clipradar.app.data.OfflineVideoItem
import com.clipradar.app.data.ProjectEntity
import com.clipradar.app.data.SpeakerTag
import com.clipradar.app.data.SubtitleStyle
import com.clipradar.app.data.TranscriptCue
import com.clipradar.app.data.VideoSourceMode
import com.clipradar.app.data.ClipCandidate
import com.clipradar.app.data.VtuberAvatarConfig
import com.clipradar.app.media.ExportRenderer
import com.clipradar.app.media.FontManager
import com.clipradar.app.media.GeminiOfflineClient
import com.clipradar.app.media.OfflineMediaHelper
import com.clipradar.app.scoring.OfflineMomentAnalyzer
import com.clipradar.app.scoring.ViralScorer
import com.clipradar.app.subtitle.AssSubtitleGenerator
import com.clipradar.app.subtitle.TranscriptParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

data class ClipRadarUiState(
    val activeTab: Int = 0, // 0 = Link & Scan, 1 = Edit Klip
    val sourceMode: VideoSourceMode = VideoSourceMode.OFFLINE,
    val youtubeUrl: String = "",
    val offlineVideos: List<OfflineVideoItem> = emptyList(),
    val offlineSearchQuery: String = "",
    val offlineSortOrder: OfflineSortOrder = OfflineSortOrder.NEWEST,
    val selectedOfflineVideo: OfflineVideoItem? = null,
    val probeResult: OfflineMediaProbeResult = OfflineMediaProbeResult(0L, 0, 0, 0L),
    val selectedAudioTrackIndex: Int = 0,
    val importedSubtitlePath: String? = null,
    val cues: List<TranscriptCue> = emptyList(),
    val energyCurve: List<Float> = emptyList(),
    val sceneBoostCurve: List<Float> = emptyList(),
    val sceneBoostEnabled: Boolean = false,
    val candidates: List<ClipCandidate> = emptyList(),
    val manualRangeSec: ClosedFloatingPointRange<Float> = 0f..30f,
    val activeProjectId: Long? = null,
    val activeClipStartMs: Long = 0L,
    val activeClipEndMs: Long = 30_000L,
    val subtitleStyle: SubtitleStyle = SubtitleStyle(),
    val framingMode: FramingMode = FramingMode.CENTER_CROP,
    val avatarConfig: VtuberAvatarConfig = VtuberAvatarConfig(),
    val speakerTags: List<SpeakerTag> = listOf(
        SpeakerTag("Nama1", 0xFFFFD600.toInt()),
        SpeakerTag("Nama2", 0xFF00E5FF.toInt())
    ),
    val activeCaptionDraft: String = "Halo ClipRadar Viral",
    val geminiApiKey: String = "",
    val showGuides: Boolean = true,
    val isBusy: Boolean = false,
    val statusMessage: String = "",
    val availableStorageMb: Double = 0.0
) {
    val filteredOfflineVideos: List<OfflineVideoItem>
        get() {
            val searched = if (offlineSearchQuery.isBlank()) offlineVideos
            else offlineVideos.filter { it.displayName.contains(offlineSearchQuery, ignoreCase = true) }
            return when (offlineSortOrder) {
                OfflineSortOrder.NEWEST -> searched.sortedByDescending { it.lastModifiedMs }
                OfflineSortOrder.LARGEST -> searched.sortedByDescending { it.sizeBytes }
                OfflineSortOrder.SHORTEST -> searched.sortedBy { if (it.durationMs > 0) it.durationMs else Long.MAX_VALUE }
            }
        }
}

class ClipRadarViewModel(application: Application) : AndroidViewModel(application) {
    private val db = ClipRadarDatabase.getInstance(application)
    private val dao = db.dao()
    private val json = Json { ignoreUnknownKeys = true }

    private val _uiState = MutableStateFlow(ClipRadarUiState())
    val uiState: StateFlow<ClipRadarUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val availMb = OfflineMediaHelper.getAvailableStorageBytes(getApplication()) / (1024.0 * 1024.0)
            val savedDefault = dao.getDefaultStyle()?.let {
                runCatching { json.decodeFromString<SubtitleStyle>(it.styleJson) }.getOrNull()
            } ?: SubtitleStyle()
            _uiState.update { it.copy(subtitleStyle = savedDefault, availableStorageMb = availMb) }
        }
    }

    fun setActiveTab(tab: Int) = _uiState.update { it.copy(activeTab = tab) }
    fun setSourceMode(mode: VideoSourceMode) = _uiState.update { it.copy(sourceMode = mode) }
    fun setYoutubeUrl(url: String) = _uiState.update { it.copy(youtubeUrl = url) }
    fun setSearchQuery(q: String) = _uiState.update { it.copy(offlineSearchQuery = q) }
    fun setSortOrder(order: OfflineSortOrder) = _uiState.update { it.copy(offlineSortOrder = order) }
    fun setSceneBoostEnabled(enabled: Boolean) = _uiState.update { it.copy(sceneBoostEnabled = enabled) }
    fun setManualRange(range: ClosedFloatingPointRange<Float>) = _uiState.update { it.copy(manualRangeSec = range) }
    fun setSubtitleStyle(style: SubtitleStyle) = _uiState.update { it.copy(subtitleStyle = style.clamped()) }
    fun setFramingMode(mode: FramingMode) = _uiState.update { it.copy(framingMode = mode) }
    fun toggleGuides() = _uiState.update { it.copy(showGuides = !it.showGuides) }
    fun setSelectedAudioTrack(idx: Int) = _uiState.update { it.copy(selectedAudioTrackIndex = idx) }
    fun setActiveCaptionDraft(text: String) = _uiState.update { it.copy(activeCaptionDraft = text) }

    fun setAvatarConfig(config: VtuberAvatarConfig) {
        val clamped = config.clamped()
        _uiState.update { it.copy(avatarConfig = clamped) }
        val projectId = _uiState.value.activeProjectId ?: return
        viewModelScope.launch {
            dao.getProjectById(projectId)?.let { proj ->
                dao.updateProject(
                    proj.copy(
                        avatarConfigJson = json.encodeToString(clamped),
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun applyAvatarPreset(preset: AvatarCornerPreset) {
        setAvatarConfig(_uiState.value.avatarConfig.withPreset(preset))
    }

    fun insertSpeakerTag(tag: SpeakerTag) {
        _uiState.update { state ->
            val updatedText = "${tag.bracketLabel} ${state.activeCaptionDraft}".trim()
            state.copy(
                activeCaptionDraft = updatedText,
                subtitleStyle = state.subtitleStyle.copy(highlightColor = tag.colorArgb),
                statusMessage = "Label pembicara ${tag.bracketLabel} disisipkan."
            )
        }
    }

    fun translateActiveClipWithGemini() {
        val state = _uiState.value
        val apiKey = state.geminiApiKey.ifBlank { System.getenv("GEMINI_API_KEY").orEmpty() }
        if (apiKey.isBlank()) {
            _uiState.update { it.copy(statusMessage = "GEMINI_API_KEY belum aktif.") }
            return
        }
        val clipCues = state.cues.filter {
            it.endMs > state.activeClipStartMs && it.startMs < state.activeClipEndMs
        }
        if (clipCues.isEmpty()) {
            _uiState.update { it.copy(statusMessage = "Belum ada baris subtitle di rentang klip ini.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, statusMessage = "Menerjemahkan subtitle ala clipper (JP/EN → ID)...") }
            val result = GeminiOfflineClient.translateClipperStyle(apiKey, clipCues)
            result.onSuccess { translated ->
                val mapByStart = translated.associateBy { it.startMs }
                val merged = state.cues.map { orig -> mapByStart[orig.startMs] ?: orig }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        cues = merged,
                        activeCaptionDraft = translated.firstOrNull()?.text ?: it.activeCaptionDraft,
                        statusMessage = "Terjemahan selesai (${translated.size} baris, timing tetap)."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = "Gagal menerjemahkan: ${err.message}")
                }
            }
        }
    }

    fun saveStyleAsDefault() {
        val style = _uiState.value.subtitleStyle.clamped()
        viewModelScope.launch {
            dao.saveDefaultStyle(DefaultStyleEntity(styleJson = json.encodeToString(style)))
            _uiState.update { it.copy(statusMessage = "Gaya subtitle disimpan sebagai default.") }
        }
    }

    fun scanYoutubePlaceholder() {
        val url = _uiState.value.youtubeUrl.trim()
        if (url.isBlank()) {
            _uiState.update { it.copy(statusMessage = "Masukkan link YouTube terlebih dahulu.") }
            return
        }
        _uiState.update { it.copy(statusMessage = "Siap memproses link YouTube v1.0: $url") }
    }

    fun onSingleVideoPicked(uri: Uri) {
        val app = getApplication<Application>()
        val (name, size) = OfflineMediaHelper.readFileMeta(app, uri)
        val item = OfflineVideoItem(uriString = uri.toString(), displayName = name, sizeBytes = size, durationMs = 0L)
        selectOfflineVideo(item)
    }

    fun onFolderPicked(treeUri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, statusMessage = "Memindai folder unduhan...") }
            val items = OfflineMediaHelper.listVideosFromTree(getApplication(), treeUri)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    offlineVideos = items,
                    statusMessage = "Ditemukan ${items.size} video offline di folder."
                )
            }
        }
    }

    fun scanGallery() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, statusMessage = "Memindai Galeri/MediaStore...") }
            val items = OfflineMediaHelper.scanGalleryVideos(getApplication())
            _uiState.update {
                it.copy(
                    isBusy = false,
                    offlineVideos = items,
                    statusMessage = "Ditemukan ${items.size} video di Galeri."
                )
            }
        }
    }

    fun selectOfflineVideo(video: OfflineVideoItem) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            _uiState.update {
                it.copy(
                    sourceMode = VideoSourceMode.OFFLINE,
                    selectedOfflineVideo = video,
                    isBusy = true,
                    statusMessage = "Memeriksa trek audio & subtitle..."
                )
            }
            val uri = Uri.parse(video.uriString)
            val probe = OfflineMediaHelper.probeMediaTracks(app, uri)

            // Restore cached project history if available
            val existing = dao.findProjectBySource(video.uriString)
            val projectId = existing?.id ?: dao.insertProject(
                ProjectEntity(
                    sourceMode = VideoSourceMode.OFFLINE.name,
                    title = video.displayName,
                    sourceUriOrUrl = video.uriString,
                    durationMs = probe.durationMs,
                    sizeBytes = maxOf(video.sizeBytes, probe.sizeBytes)
                )
            )
            val cachedEnergy = existing?.energyCurveJson?.let {
                runCatching { json.decodeFromString<List<Float>>(it) }.getOrNull()
            }.orEmpty()
            val cachedAvatar = existing?.avatarConfigJson?.let {
                runCatching { json.decodeFromString<VtuberAvatarConfig>(it) }.getOrNull()
            } ?: VtuberAvatarConfig()

            val durSec = (probe.durationMs / 1000f).coerceAtLeast(30f)
            _uiState.update {
                it.copy(
                    activeProjectId = projectId,
                    probeResult = probe,
                    selectedAudioTrackIndex = existing?.selectedAudioTrackIndex ?: 0,
                    energyCurve = cachedEnergy,
                    avatarConfig = cachedAvatar,
                    manualRangeSec = 0f..minOf(30f, durSec),
                    isBusy = false,
                    statusMessage = "Siap: ${probe.audioTracks.size} audio, ${probe.subtitleTracks.size} softsub."
                )
            }
        }
    }

    fun extractInternalSubtitle(subRelIndex: Int) {
        val video = _uiState.value.selectedOfflineVideo ?: return
        val track = _uiState.value.probeResult.subtitleTracks.firstOrNull { it.subtitleRelativeIndex == subRelIndex } ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, statusMessage = "Mengekstrak subtitle internal...") }
            val file = OfflineMediaHelper.extractInternalSubtitle(getApplication(), Uri.parse(video.uriString), track)
            if (file != null) {
                val cues = TranscriptParser.parseAuto(file.readText(), file.extension)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        importedSubtitlePath = file.absolutePath,
                        cues = cues,
                        statusMessage = "Subtitle diekstrak (${cues.size} baris)."
                    )
                }
            } else {
                _uiState.update { it.copy(isBusy = false, statusMessage = "Gagal mengekstrak subtitle internal.") }
            }
        }
    }

    fun importExternalSubtitle(uri: Uri) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val (name, _) = OfflineMediaHelper.readFileMeta(app, uri)
            val ext = name.substringAfterLast('.', "srt")
            val content = withContext(Dispatchers.IO) {
                app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
            }
            val cues = TranscriptParser.parseAuto(content, ext)
            val outFile = File(OfflineMediaHelper.getOfflineCacheDir(app), "imported.$ext").apply { writeText(content) }
            _uiState.update {
                it.copy(
                    importedSubtitlePath = outFile.absolutePath,
                    cues = cues,
                    statusMessage = "Subtitle impor dimuat: ${cues.size} baris ($name)."
                )
            }
        }
    }

    fun analyzeOfflineMoments() {
        val video = _uiState.value.selectedOfflineVideo ?: return
        viewModelScope.launch {
            val app = getApplication<Application>()
            _uiState.update { it.copy(isBusy = true, statusMessage = "Menganalisis kurva energi audio...") }
            val uri = Uri.parse(video.uriString)
            val metaFile = File(OfflineMediaHelper.getOfflineCacheDir(app), "rms_meta.txt")
            val audioParam = OfflineMediaHelper.getFreshSafReadParam(app, uri)
            if (audioParam == null) {
                _uiState.update { it.copy(isBusy = false, statusMessage = "Tidak dapat membaca file via SAF.") }
                return@launch
            }
            val energyCmd = OfflineMomentAnalyzer.buildAudioEnergyCommand(
                inputArg = audioParam,
                outputMetaFilePath = metaFile.absolutePath,
                audioTrackIndex = _uiState.value.selectedAudioTrackIndex
            )
            withContext(Dispatchers.IO) { FFmpegKit.execute(energyCmd) }
            val energyCurve = if (metaFile.exists()) {
                OfflineMomentAnalyzer.parseRmsMetadata(metaFile.readText())
            } else emptyList()

            val sceneCurve = if (_uiState.value.sceneBoostEnabled) {
                _uiState.update { it.copy(statusMessage = "Mendeteksi perpindahan adegan (scene_boost)...") }
                val sceneParam = OfflineMediaHelper.getFreshSafReadParam(app, uri)
                if (sceneParam != null) {
                    val sceneCmd = OfflineMomentAnalyzer.buildSceneBoostCommand(sceneParam)
                    val session = withContext(Dispatchers.IO) { FFmpegKit.execute(sceneCmd) }
                    OfflineMomentAnalyzer.parseSceneShowInfo(
                        session.allLogsAsString.orEmpty(),
                        _uiState.value.probeResult.durationMs / 1000f
                    )
                } else emptyList()
            } else emptyList()

            val candidates = OfflineMomentAnalyzer.analyzeToCandidates(
                durationMs = _uiState.value.probeResult.durationMs,
                audioEnergyCurve = energyCurve,
                sceneBoostCurve = sceneCurve,
                cues = _uiState.value.cues
            )

            // Persist offline project energy curve & clips to Room DB
            val projId = _uiState.value.activeProjectId
            if (projId != null) {
                dao.getProjectById(projId)?.let { proj ->
                    dao.updateProject(
                        proj.copy(
                            selectedAudioTrackIndex = _uiState.value.selectedAudioTrackIndex,
                            subtitlePath = _uiState.value.importedSubtitlePath,
                            energyCurveJson = json.encodeToString(energyCurve),
                            sceneBoostJson = json.encodeToString(sceneCurve),
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                }
                val styleJson = json.encodeToString(_uiState.value.subtitleStyle)
                dao.deleteClipsForProject(projId)
                dao.insertClips(
                    candidates.map {
                        ClipEntity(
                            projectId = projId,
                            title = it.title,
                            startMs = it.startMs,
                            endMs = it.endMs,
                            score = it.score,
                            reason = it.reason,
                            hookHeadline = it.hookHeadline,
                            audioTrackIndex = _uiState.value.selectedAudioTrackIndex,
                            subtitleStyleJson = styleJson
                        )
                    }
                )
            }

            _uiState.update {
                it.copy(
                    isBusy = false,
                    energyCurve = energyCurve,
                    sceneBoostCurve = sceneCurve,
                    candidates = candidates,
                    statusMessage = "Analisis selesai: ${candidates.size} kandidat momen FYP ditemukan."
                )
            }
        }
    }

    fun analyzeWithGeminiPlaceholder() {
        val video = _uiState.value.selectedOfflineVideo ?: return
        viewModelScope.launch {
            val app = getApplication<Application>()
            val param = OfflineMediaHelper.getFreshSafReadParam(app, Uri.parse(video.uriString)) ?: return@launch
            val outM4a = File(OfflineMediaHelper.getOfflineCacheDir(app), "gemini_light.m4a")
            _uiState.update { it.copy(isBusy = true, statusMessage = "Mengekstrak audio ringan (.m4a 32kbps)...") }
            val cmd = OfflineMomentAnalyzer.buildLightweightAudioExtractCommand(
                param, outM4a.absolutePath, _uiState.value.selectedAudioTrackIndex
            )
            val session = withContext(Dispatchers.IO) { FFmpegKit.execute(cmd) }
            val ok = ReturnCode.isSuccess(session.returnCode)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    statusMessage = if (ok) "Audio ringan siap (${outM4a.length() / 1024} KB). Hubungkan GEMINI_API_KEY untuk analisis AI."
                    else "Gagal mengekstrak audio ringan."
                )
            }
        }
    }

    fun clearOfflineCache() {
        val freed = OfflineMediaHelper.clearOfflineCache(getApplication())
        val availMb = OfflineMediaHelper.getAvailableStorageBytes(getApplication()) / (1024.0 * 1024.0)
        _uiState.update {
            it.copy(
                availableStorageMb = availMb,
                statusMessage = "Cache offline dibersihkan (${freed / 1024} KB dibebaskan)."
            )
        }
    }

    fun openManualClipInEditor() {
        val r = _uiState.value.manualRangeSec
        _uiState.update {
            it.copy(
                activeClipStartMs = (r.start * 1000L).toLong(),
                activeClipEndMs = (r.endInclusive * 1000L).toLong(),
                activeTab = 1
            )
        }
    }

    fun openCandidateInEditor(cand: ClipCandidate) {
        _uiState.update {
            it.copy(
                activeClipStartMs = cand.startMs,
                activeClipEndMs = cand.endMs,
                activeTab = 1
            )
        }
    }

    fun exportClip(isDraft: Boolean) {
        val video = _uiState.value.selectedOfflineVideo ?: return
        viewModelScope.launch {
            val app = getApplication<Application>()
            val param = OfflineMediaHelper.getFreshSafReadParam(app, Uri.parse(video.uriString)) ?: return@launch
            val assFile = File(OfflineMediaHelper.getOfflineCacheDir(app), "render.ass")
            val assContent = AssSubtitleGenerator.generateFromCues(
                cues = _uiState.value.cues,
                style = _uiState.value.subtitleStyle,
                clipStartMs = _uiState.value.activeClipStartMs,
                clipEndMs = _uiState.value.activeClipEndMs
            )
            assFile.writeText(assContent)
            val outFile = File(
                OfflineMediaHelper.getOfflineCacheDir(app),
                if (isDraft) "clip_draft_540p.mp4" else "clip_final_1080p.mp4"
            )
            val cmd = ExportRenderer.buildRenderCommand(
                inputArg = param,
                outputPath = outFile.absolutePath,
                startMs = _uiState.value.activeClipStartMs,
                endMs = _uiState.value.activeClipEndMs,
                audioTrackIndex = _uiState.value.selectedAudioTrackIndex,
                framingMode = _uiState.value.framingMode,
                assSubtitlePath = assFile.absolutePath,
                fontsDirPath = FontManager.getFontsDir(app).absolutePath,
                isDraft = isDraft,
                avatarConfig = _uiState.value.avatarConfig
            )
            _uiState.update {
                it.copy(isBusy = true, statusMessage = if (isDraft) "Merender Draft 540x960..." else "Merender Final 1080x1920...")
            }
            val session = withContext(Dispatchers.IO) { FFmpegKit.execute(cmd) }
            val ok = ReturnCode.isSuccess(session.returnCode)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    statusMessage = if (ok) "Render selesai: ${outFile.name}" else "Render gagal."
                )
            }
        }
    }
}
