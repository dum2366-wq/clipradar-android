package com.clipradar.app.media

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import com.clipradar.app.data.AudioTrackInfo
import com.clipradar.app.data.OfflineMediaProbeResult
import com.clipradar.app.data.OfflineVideoItem
import com.clipradar.app.data.SubtitleTrackInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/**
 * Handles Scoped Storage SAF access, FFprobe media track inspection, softsub extraction,
 * safe temp-copy fallback for FFmpegKit, and gallery/folder video discovery.
 */
object OfflineMediaHelper {

    private val SUPPORTED_EXTENSIONS = setOf("mp4", "mkv", "mov", "webm", "avi")
    private const val OFFLINE_CACHE_DIR = "offline_temp"

    /**
     * Always requests a fresh SAF parameter per FFmpegKit / FFprobeKit invocation because
     * `saf:` file descriptors are single-use and can invalidate on heavy MKV seeks.
     */
    fun getFreshSafReadParam(context: Context, uri: Uri): String? {
        return if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
            uri.path
        } else {
            runCatching { FFmpegKitConfig.getSafParameterForRead(context, uri) }.getOrNull()
        }
    }

    fun getOfflineCacheDir(context: Context): File {
        return File(context.cacheDir, OFFLINE_CACHE_DIR).apply {
            if (!exists()) mkdirs()
        }
    }

    fun getOfflineCacheSizeBytes(context: Context): Long {
        val dir = getOfflineCacheDir(context)
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun getAvailableStorageBytes(context: Context): Long {
        return runCatching {
            val stat = StatFs(context.cacheDir.absolutePath)
            stat.availableBytes
        }.getOrDefault(0L)
    }

    fun clearOfflineCache(context: Context): Long {
        val dir = getOfflineCacheDir(context)
        var freed = 0L
        dir.listFiles()?.forEach { file ->
            if (file.isFile) freed += file.length()
            file.deleteRecursively()
        }
        return freed
    }

    suspend fun copyToTempCache(context: Context, uri: Uri, displayName: String): File =
        withContext(Dispatchers.IO) {
            val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val target = File(getOfflineCacheDir(context), "tmp_$safeName")
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Tidak dapat membuka file video dari URI")
            target
        }

    fun readFileMeta(context: Context, uri: Uri): Pair<String, Long> {
        var name = "video.mp4"
        var size = 0L
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nIdx >= 0) name = cursor.getString(nIdx) ?: name
                if (sIdx >= 0) size = cursor.getLong(sIdx)
            }
        }
        return name to size
    }

    suspend fun probeMediaTracks(context: Context, uri: Uri): OfflineMediaProbeResult =
        withContext(Dispatchers.IO) {
            val inputParam = getFreshSafReadParam(context, uri)
                ?: return@withContext OfflineMediaProbeResult(0L, 0, 0, 0L)
            val cmd = "-v quiet -print_format json -show_format -show_streams \"$inputParam\""
            val session = FFprobeKit.execute(cmd)
            val output = session.output ?: return@withContext OfflineMediaProbeResult(0L, 0, 0, 0L)
            parseProbeJson(output)
        }

    internal fun parseProbeJson(jsonStr: String): OfflineMediaProbeResult {
        return runCatching {
            val root = Json.parseToJsonElement(jsonStr).jsonObject
            val format = root["format"]?.jsonObject
            val durationSec = format?.get("duration")?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0
            val sizeBytes = format?.get("size")?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
            val streams = root["streams"]?.jsonArray ?: emptyList()

            var width = 0
            var height = 0
            var audioRel = 0
            var subRel = 0
            val audioTracks = mutableListOf<AudioTrackInfo>()
            val subtitleTracks = mutableListOf<SubtitleTrackInfo>()

            for (el in streams) {
                val obj = el.jsonObject
                val codecType = obj["codec_type"]?.jsonPrimitive?.content ?: continue
                val codecName = obj["codec_name"]?.jsonPrimitive?.content ?: "unknown"
                val index = obj["index"]?.jsonPrimitive?.intOrNull ?: 0
                val tags = obj["tags"]?.jsonObject
                val lang = tags?.get("language")?.jsonPrimitive?.content ?: ""
                val title = tags?.get("title")?.jsonPrimitive?.content ?: ""

                when (codecType) {
                    "video" -> if (width == 0) {
                        width = obj["width"]?.jsonPrimitive?.intOrNull ?: 0
                        height = obj["height"]?.jsonPrimitive?.intOrNull ?: 0
                    }

                    "audio" -> {
                        val channels = obj["channels"]?.jsonPrimitive?.intOrNull ?: 2
                        audioTracks.add(
                            AudioTrackInfo(
                                streamIndex = index,
                                audioRelativeIndex = audioRel++,
                                codecName = codecName,
                                language = lang,
                                title = title,
                                channels = channels
                            )
                        )
                    }

                    "subtitle" -> {
                        subtitleTracks.add(
                            SubtitleTrackInfo(
                                streamIndex = index,
                                subtitleRelativeIndex = subRel++,
                                codecName = codecName,
                                language = lang,
                                title = title
                            )
                        )
                    }
                }
            }

            OfflineMediaProbeResult(
                durationMs = (durationSec * 1000.0).toLong().coerceAtLeast(0L),
                width = width,
                height = height,
                sizeBytes = sizeBytes,
                audioTracks = audioTracks,
                subtitleTracks = subtitleTracks
            )
        }.getOrDefault(OfflineMediaProbeResult(0L, 0, 0, 0L))
    }

    suspend fun extractInternalSubtitle(
        context: Context,
        videoUri: Uri,
        track: SubtitleTrackInfo
    ): File? = withContext(Dispatchers.IO) {
        val inputParam = getFreshSafReadParam(context, videoUri) ?: return@withContext null
        val ext = when (track.codecName.lowercase()) {
            "ass", "ssa" -> "ass"
            "webvtt" -> "vtt"
            else -> "srt"
        }
        val outFile = File(getOfflineCacheDir(context), "extracted_sub_${track.subtitleRelativeIndex}.$ext")
        val cmd = "-y -i \"$inputParam\" -map 0:s:${track.subtitleRelativeIndex} \"${outFile.absolutePath}\""
        val session = FFmpegKit.execute(cmd)
        if (ReturnCode.isSuccess(session.returnCode) && outFile.exists() && outFile.length() > 0L) {
            outFile
        } else {
            null
        }
    }

    suspend fun listVideosFromTree(context: Context, treeUri: Uri): List<OfflineVideoItem> =
        withContext(Dispatchers.IO) {
            val doc = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext emptyList()
            val results = mutableListOf<OfflineVideoItem>()
            for (file in doc.listFiles()) {
                if (!file.isFile) continue
                val name = file.name ?: continue
                val ext = name.substringAfterLast('.', "").lowercase()
                if (ext !in SUPPORTED_EXTENSIONS) continue
                results.add(
                    OfflineVideoItem(
                        uriString = file.uri.toString(),
                        displayName = name,
                        sizeBytes = file.length(),
                        durationMs = 0L,
                        lastModifiedMs = file.lastModified(),
                        mimeType = file.type ?: "video/$ext"
                    )
                )
            }
            results.sortedByDescending { it.lastModifiedMs }
        }

    suspend fun scanGalleryVideos(context: Context): List<OfflineVideoItem> =
        withContext(Dispatchers.IO) {
            val results = mutableListOf<OfflineVideoItem>()
            val projection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.WIDTH,
                MediaStore.Video.Media.HEIGHT,
                MediaStore.Video.Media.DATE_MODIFIED,
                MediaStore.Video.Media.MIME_TYPE
            )
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val modCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    results.add(
                        OfflineVideoItem(
                            uriString = uri.toString(),
                            displayName = cursor.getString(nameCol) ?: "video_$id.mp4",
                            sizeBytes = cursor.getLong(sizeCol),
                            durationMs = cursor.getLong(durCol),
                            width = cursor.getInt(wCol),
                            height = cursor.getInt(hCol),
                            lastModifiedMs = cursor.getLong(modCol) * 1000L,
                            mimeType = cursor.getString(mimeCol) ?: "video/mp4"
                        )
                    )
                }
            }
            results
        }
}
