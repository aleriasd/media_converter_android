// Copyright (c) 2026 Vincentius Aleria

package com.aleria.mediastudio

import android.app.Activity
import android.content.ContentUris
import android.content.ContentValues
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import android.webkit.MimeTypeMap
import android.webkit.WebView
import androidx.activity.result.ActivityResult
import androidx.core.content.FileProvider
import app.tauri.annotation.ActivityCallback
import app.tauri.annotation.Command
import app.tauri.annotation.InvokeArg
import app.tauri.annotation.TauriPlugin
import app.tauri.plugin.Invoke
import app.tauri.plugin.JSArray
import app.tauri.plugin.JSObject
import app.tauri.plugin.Plugin
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

@InvokeArg
class DownloadArgs {
    var id: String = ""
    var url: String = ""
    var args: Array<String> = emptyArray()
    var label: String = ""
}

@InvokeArg
class ConvertArgs {
    var id: String = ""
    var inputPath: String = ""
    var outputName: String = ""
    var args: Array<String> = emptyArray()
    var trimStartMs: Double = 0.0
    var trimEndMs: Double = 0.0
}

@InvokeArg
class InfoArgs {
    var url: String = ""
}

@InvokeArg
class CancelArgs {
    var id: String = ""
}

@InvokeArg
class OpenArgs {
    var path: String = ""
}

@TauriPlugin
class MediaBridgePlugin(private val activity: Activity) : Plugin(activity) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val engineReady = AtomicBoolean(false)
    @Volatile private var engineError: String? = null

    private val jobStates = ConcurrentHashMap<String, JSObject>()
    private val jobOrder = ConcurrentHashMap<String, Long>()
    private val activeFfmpegSessions = ConcurrentHashMap<String, Long>()

    private val legacyDownloadDir: File
        get() = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).apply {
            if (!exists()) mkdirs()
        }

    override fun load(webView: WebView) {
        super.load(webView)
        scope.launch {
            val ctx = activity.applicationContext

            val ytResult = runCatching {
                YoutubeDL.getInstance().init(ctx)
            }
            if (ytResult.isFailure) {
                val err = ytResult.exceptionOrNull()!!
                val detail = err.message?.takeIf { it.isNotBlank() }
                    ?: err.cause?.let { "${it::class.java.simpleName}: ${it.message ?: "null"}" }
                    ?: "tanpa detail"
                val msg = "Init yt-dlp gagal (${err::class.java.simpleName}): $detail"
                Log.e("VincyMedia", msg, err)
                engineError = msg
                return@launch
            }

            runCatching {
                FFmpeg.getInstance().init(ctx)
            }.onFailure { err ->
                Log.e("VincyMedia", "Init FFmpeg (yt-dlp) gagal", err)
            }

            runCatching {
                Aria2c.getInstance().init(ctx)
            }.onFailure { err ->
                Log.e("VincyMedia", "Init Aria2c gagal", err)
            }

            engineError = null
            engineReady.set(true)
        }
    }

    private fun putJob(
        id: String,
        label: String,
        status: String,
        progress: Double,
        meta: String,
        kind: String,
        outPath: String? = null
    ) {
        jobOrder.putIfAbsent(id, System.currentTimeMillis())
        val obj = JSObject()
            .put("id", id)
            .put("label", label)
            .put("status", status)
            .put("progress", progress.coerceIn(0.0, 100.0))
            .put("meta", meta.take(96))
            .put("kind", kind)
            .put("order", jobOrder[id] ?: 0L)
        if (outPath != null) obj.put("outPath", outPath)
        jobStates[id] = obj
    }

    private fun guessMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
        return when (ext) {
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "avi" -> "video/x-msvideo"
            "flv" -> "video/x-flv"
            "wmv" -> "video/x-ms-wmv"
            "3gp" -> "video/3gpp"
            "gif" -> "image/gif"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "mp3" -> "audio/mpeg"
            "m4a", "alac" -> "audio/mp4"
            "opus" -> "audio/opus"
            "ogg" -> "audio/ogg"
            "flac" -> "audio/flac"
            "wav" -> "audio/wav"
            "ac3" -> "audio/ac3"
            "aiff" -> "audio/aiff"
            "wma" -> "audio/x-ms-wma"
            "srt" -> "application/x-subrip"
            "vtt" -> "text/vtt"
            else -> "application/octet-stream"
        }
    }

    private fun isTempArtifact(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".part") ||
            lower.endsWith(".ytdl") ||
            lower.endsWith(".tmp") ||
            lower.endsWith(".temp") ||
            lower.endsWith(".aria2")
    }

    private fun resolveUniqueFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val dot = fileName.lastIndexOf('.')
        val base = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""
        var index = 1
        while (candidate.exists()) {
            candidate = File(dir, "$base ($index)$ext")
            index++
        }
        return candidate
    }

    private fun publishToDownloads(source: File, desiredName: String): Pair<String, String> {
        val mime = guessMimeType(desiredName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = activity.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, desiredName)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Gagal membuat file di folder Download.")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    source.inputStream().use { inp -> inp.copyTo(out) }
                } ?: error("Gagal menulis stream ke folder Download.")
                val doneValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
                val finalName = resolveDisplayName(uri) ?: desiredName
                return Pair(uri.toString(), finalName)
            } catch (err: Throwable) {
                resolver.delete(uri, null, null)
                throw err
            }
        } else {
            val dest = resolveUniqueFile(legacyDownloadDir, desiredName)
            source.inputStream().use { inp ->
                FileOutputStream(dest).use { out -> inp.copyTo(out) }
            }
            MediaScannerConnection.scanFile(activity, arrayOf(dest.absolutePath), arrayOf(mime), null)
            return Pair(dest.absolutePath, dest.name)
        }
    }

    private fun cleanupTempInput(path: String) {
        runCatching {
            val f = File(path)
            if (f.exists() && f.canonicalPath.startsWith(activity.cacheDir.canonicalPath)) {
                f.delete()
            }
        }
    }

    @Command
    fun pickLocalFile(invoke: Invoke) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("video/*", "audio/*", "image/*"))
        }
        startActivityForResult(invoke, intent, "onFilePicked")
    }

    @ActivityCallback
    private fun onFilePicked(invoke: Invoke, result: ActivityResult) {
        val uri: Uri? = result.data?.data
        if (uri == null) {
            invoke.reject("Pemilihan file dibatalkan.")
            return
        }
        scope.launch {
            runCatching {
                val rawName = resolveDisplayName(uri) ?: "input_${System.currentTimeMillis()}"
                val safeName = rawName.replace(Regex("[/\\\\:*?\"<>|]"), "_")
                val tempFile = File(activity.cacheDir, "${System.currentTimeMillis()}_$safeName")
                activity.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                } ?: error("Gagal membaca stream file.")

                invoke.resolve(
                    JSObject()
                        .put("path", tempFile.absolutePath)
                        .put("name", rawName)
                        .put("size", tempFile.length())
                )
            }.onFailure { invoke.reject(it.message ?: "Gagal menyalin file sumber") }
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        activity.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx)
            }
        }
        return null
    }

    @Command
    fun fetchInfo(invoke: Invoke) {
        val req = invoke.parseArgs(InfoArgs::class.java)
        scope.launch {
            if (!engineReady.get()) {
                invoke.reject(engineError ?: "Engine yt-dlp masih inisialisasi, tunggu sebentar.")
                return@launch
            }
            runCatching {
                val info = YoutubeDL.getInstance().getInfo(req.url)
                invoke.resolve(
                    JSObject()
                        .put("title", info.title ?: "Tanpa Judul")
                        .put("uploader", info.uploader ?: "")
                        .put("duration", info.duration)
                        .put("thumbnail", info.thumbnail ?: "")
                )
            }.onFailure { invoke.reject(it.message ?: "Gagal mengambil metadata URL") }
        }
    }

    @Command
    fun startDownload(invoke: Invoke) {
        val req = invoke.parseArgs(DownloadArgs::class.java)
        if (!engineReady.get()) {
            invoke.reject(engineError ?: "Engine yt-dlp belum siap, tunggu inisialisasi selesai.")
            return
        }

        val label = req.label.ifBlank { req.url }
        putJob(req.id, label, "running", 0.0, "Menyiapkan yt-dlp...", "download")
        invoke.resolve(JSObject().put("id", req.id).put("status", "queued"))

        scope.launch {
            val workDir = File(activity.cacheDir, "ms_dl_${req.id}").apply { mkdirs() }
            try {
                val ytReq = YoutubeDLRequest(req.url)
                ytReq.addOption("-o", "${workDir.absolutePath}/%(title)s.%(ext)s")
                var i = 0
                while (i < req.args.size) {
                    val token = req.args[i]
                    if (token.startsWith("-") && i + 1 < req.args.size && !req.args[i + 1].startsWith("-")) {
                        ytReq.addOption(token, req.args[i + 1])
                        i += 2
                    } else {
                        ytReq.addOption(token)
                        i += 1
                    }
                }
                YoutubeDL.getInstance().execute(ytReq, req.id) { progress, eta, line ->
                    val pct = if (progress >= 0f) progress.toDouble() else 0.0
                    val meta = if (eta >= 0L) "ETA ${eta}s · ${line.trim()}" else line.trim()
                    putJob(req.id, label, "running", pct, meta, "download")
                }

                val outputs = workDir.walkTopDown()
                    .filter { it.isFile && !isTempArtifact(it.name) }
                    .toList()
                if (outputs.isEmpty()) error("Tidak ada file hasil download yang ditemukan.")

                var lastSaved: Pair<String, String>? = null
                outputs.forEach { file ->
                    lastSaved = publishToDownloads(file, file.name)
                }

                val summary = if (outputs.size == 1 && lastSaved != null) {
                    "Tersimpan di Download/${lastSaved!!.second}"
                } else {
                    "${outputs.size} file tersimpan di Download/"
                }
                putJob(req.id, label, "done", 100.0, summary, "download", lastSaved?.first)
            } catch (err: Throwable) {
                val current = jobStates[req.id]
                if (current?.getString("status") != "cancelled") {
                    putJob(req.id, label, "error", 0.0, err.message ?: "Download gagal", "download")
                }
            } finally {
                runCatching { workDir.deleteRecursively() }
            }
        }
    }

    @Command
    fun startConvert(invoke: Invoke) {
        val req = invoke.parseArgs(ConvertArgs::class.java)
        val workDir = File(activity.cacheDir, "ms_cv_${req.id}").apply { mkdirs() }
        val tempOutFile = File(workDir, req.outputName)
        val resolvedArgs = req.args
            .map { it.replace("__OUT_DIR__/${req.outputName}", tempOutFile.absolutePath) }
            .toTypedArray()

        putJob(req.id, req.outputName, "running", 2.0, "Membaca info media...", "convert")
        invoke.resolve(JSObject().put("id", req.id).put("status", "queued"))

        scope.launch {
            val rawDurationMs = runCatching {
                val info = FFprobeKit.getMediaInformation(req.inputPath).mediaInformation
                info?.duration?.toDoubleOrNull()?.times(1000.0) ?: 0.0
            }.getOrDefault(0.0)

            val expectedDurationMs = when {
                req.trimEndMs > req.trimStartMs && req.trimEndMs > 0.0 -> req.trimEndMs - req.trimStartMs
                rawDurationMs > req.trimStartMs && req.trimStartMs > 0.0 -> rawDurationMs - req.trimStartMs
                else -> rawDurationMs
            }

            val session = FFmpegKit.executeWithArgumentsAsync(
                resolvedArgs,
                { done ->
                    activeFfmpegSessions.remove(req.id)
                    try {
                        when {
                            ReturnCode.isSuccess(done.returnCode) -> {
                                if (!tempOutFile.exists()) error("Output FFmpeg tidak ditemukan.")
                                val saved = publishToDownloads(tempOutFile, req.outputName)
                                putJob(
                                    req.id,
                                    saved.second,
                                    "done",
                                    100.0,
                                    "Selesai · Download/${saved.second}",
                                    "convert",
                                    saved.first
                                )
                            }
                            ReturnCode.isCancel(done.returnCode) -> {
                                putJob(req.id, req.outputName, "cancelled", 0.0, "Dibatalkan", "convert")
                            }
                            else -> {
                                val tail = done.logsAsString?.lines()?.lastOrNull { it.isNotBlank() }
                                    ?: "Kode ${done.returnCode}"
                                putJob(req.id, req.outputName, "error", 0.0, tail, "convert")
                            }
                        }
                    } catch (err: Throwable) {
                        putJob(req.id, req.outputName, "error", 0.0, err.message ?: "Gagal simpan output", "convert")
                    } finally {
                        cleanupTempInput(req.inputPath)
                        runCatching { workDir.deleteRecursively() }
                    }
                },
                { _ -> },
                { stats ->
                    val timeMs = stats.time
                    val pct = if (expectedDurationMs > 0.0 && timeMs > 0.0) {
                        min((timeMs / expectedDurationMs) * 100.0, 99.0)
                    } else {
                        15.0
                    }
                    val sizeMb = stats.size / (1024.0 * 1024.0)
                    val meta = String.format(
                        Locale.US,
                        "%.1fs · %.2fx · %.2f MB",
                        timeMs / 1000.0,
                        stats.speed,
                        sizeMb
                    )
                    putJob(req.id, req.outputName, "running", pct, meta, "convert")
                }
            )
            activeFfmpegSessions[req.id] = session.sessionId
        }
    }

    @Command
    fun cancelJob(invoke: Invoke) {
        val req = invoke.parseArgs(CancelArgs::class.java)
        val current = jobStates[req.id]
        val label = current?.getString("label") ?: req.id
        val kind = current?.getString("kind") ?: "download"
        putJob(req.id, label, "cancelled", 0.0, "Membatalkan...", kind)

        if (kind == "download") {
            YoutubeDL.getInstance().destroyProcessById(req.id)
        } else {
            activeFfmpegSessions.remove(req.id)?.let { FFmpegKit.cancel(it) }
        }
        invoke.resolve(JSObject().put("cancelled", true))
    }

    @Command
    fun updateYtdlp(invoke: Invoke) {
        scope.launch {
            runCatching {
                val status = YoutubeDL.getInstance().updateYoutubeDL(activity.applicationContext, YoutubeDL.UpdateChannel.STABLE)
                invoke.resolve(JSObject().put("status", status?.name ?: "ALREADY_UP_TO_DATE"))
            }.onFailure { invoke.reject(it.message ?: "Update yt-dlp gagal") }
        }
    }

    @Command
    fun listOutputs(invoke: Invoke) {
        val arr = JSArray()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val projection = arrayOf(
                MediaStore.Downloads._ID,
                MediaStore.Downloads.DISPLAY_NAME,
                MediaStore.Downloads.SIZE,
                MediaStore.Downloads.DATE_MODIFIED,
                MediaStore.Downloads.RELATIVE_PATH
            )
            val selection = "${MediaStore.MediaColumns.OWNER_PACKAGE_NAME} = ?"
            val selectionArgs = arrayOf(activity.packageName)
            val sortOrder = "${MediaStore.Downloads.DATE_MODIFIED} DESC"

            activity.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.SIZE)
                val modCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DATE_MODIFIED)
                val relCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.RELATIVE_PATH)

                while (cursor.moveToNext()) {
                    val rel = (cursor.getString(relCol) ?: "").trimEnd('/')
                    if (!rel.equals(Environment.DIRECTORY_DOWNLOADS, ignoreCase = true)) continue
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id)
                    arr.put(
                        JSObject()
                            .put("name", cursor.getString(nameCol) ?: "file")
                            .put("path", uri.toString())
                            .put("size", cursor.getLong(sizeCol))
                            .put("modified", cursor.getLong(modCol) * 1000L)
                    )
                }
            }
        } else {
            legacyDownloadDir.listFiles()
                ?.filter { it.isFile }
                ?.sortedByDescending { it.lastModified() }
                ?.forEach { file ->
                    arr.put(
                        JSObject()
                            .put("name", file.name)
                            .put("path", file.absolutePath)
                            .put("size", file.length())
                            .put("modified", file.lastModified())
                    )
                }
        }
        invoke.resolve(JSObject().put("files", arr).put("dir", "Download"))
    }

    @Command
    fun openOutput(invoke: Invoke) {
        val req = invoke.parseArgs(OpenArgs::class.java)
        runCatching {
            val isContentUri = req.path.startsWith("content://")
            val uri = if (isContentUri) {
                Uri.parse(req.path)
            } else {
                val file = File(req.path)
                if (!file.exists()) error("File tidak ditemukan.")
                FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", file)
            }
            val rawMime = if (isContentUri) activity.contentResolver.getType(uri) else null
            val mime = if (rawMime.isNullOrBlank() || rawMime == "application/octet-stream") {
                val displayName = resolveDisplayName(uri) ?: req.path
                guessMimeType(displayName)
            } else {
                rawMime
            }
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, if (mime == "application/octet-stream") "*/*" else mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activity.startActivity(Intent.createChooser(viewIntent, "Buka file dengan"))
            invoke.resolve(JSObject().put("opened", true))
        }.onFailure { invoke.reject(it.message ?: "Gagal membuka file") }
    }

    @Command
    fun pollState(invoke: Invoke) {
        val arr = JSArray()
        jobStates.values
            .sortedByDescending { it.optLong("order", 0L) }
            .forEach { arr.put(it) }

        val res = JSObject()
            .put("engineReady", engineReady.get())
            .put("engineError", engineError)
            .put("pendingShare", SharedIntentBridge.consume())
            .put("jobs", arr)
        invoke.resolve(res)
    }

    @Command
    fun clearCompletedJobs(invoke: Invoke) {
        val iter = jobStates.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            if (entry.value.getString("status") != "running") {
                jobOrder.remove(entry.key)
                iter.remove()
            }
        }
        invoke.resolve(JSObject().put("ok", true))
    }
}