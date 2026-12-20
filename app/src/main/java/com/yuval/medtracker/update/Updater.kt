package com.yuval.medtracker.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.yuval.medtracker.data.Versions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checks GitHub Releases for a newer version, downloads its APK and hands it to Android's installer.
 * The app only reads the public release: no sign-in or keys.
 */
object Updater {
    private const val LATEST = "https://api.github.com/repos/omriyuval2-web/medtracker/releases/latest"
    private const val PREFS = "medtracker_update"
    private const val KEY_LAST = "lastCheck"
    private const val KEY_DISMISSED = "dismissed"
    private const val CHECK_EVERY_MS = 6 * 60 * 60 * 1000L

    data class Release(val version: String, val notes: String, val url: String, val size: Long)

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data class UpToDate(val at: Long) : State
        data class Available(val release: Release) : State
        data class Downloading(val release: Release, val progress: Float) : State
        data object Failed : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state
    private val _dismissed = MutableStateFlow<String?>(null)
    /** The version whose banner was hidden with ×. */
    val dismissed: StateFlow<String?> = _dismissed

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var checking: Job? = null
    private var downloading: Job? = null
    private var downloadId: Long? = null

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Debug mock-ups only: pretend an older version is installed. */
    var versionOverride: String? = null

    fun installedVersion(c: Context): String = versionOverride ?:
        runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull() ?: ""

    /** On opening the app: checks if the last check was over 6 hours ago (or never ran in this process). */
    fun checkIfDue(c: Context) {
        val last = prefs(c).getLong(KEY_LAST, 0L)
        val fresh = System.currentTimeMillis() - last < CHECK_EVERY_MS
        if (_dismissed.value == null) _dismissed.value = prefs(c).getString(KEY_DISMISSED, null)
        if (fresh && _state.value !is State.Idle) return
        check(c)
    }

    fun check(c: Context) {
        val app = c.applicationContext
        if (checking?.isActive == true || _state.value is State.Downloading) return
        _state.value = State.Checking
        checking = scope.launch {
            _state.value = runCatching { fetch(app) }.getOrElse { State.Failed }
            if (_state.value !is State.Failed) prefs(app).edit().putLong(KEY_LAST, System.currentTimeMillis()).apply()
        }
    }

    private fun fetch(c: Context): State {
        val conn = (URL(LATEST).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "MedTracker-Android")
        }
        try {
            if (conn.responseCode == 404) return State.UpToDate(System.currentTimeMillis())
            if (conn.responseCode != 200) return State.Failed
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val version = Versions.clean(json.optString("tag_name"))
            val assets = json.optJSONArray("assets")
            var url = ""
            var size = 0L
            if (assets != null) for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                    url = a.optString("browser_download_url"); size = a.optLong("size"); break
                }
            }
            return if (url.isNotBlank() && Versions.isNewer(version, installedVersion(c)))
                State.Available(Release(version, json.optString("body").trim(), url, size))
            else State.UpToDate(System.currentTimeMillis())
        } finally {
            conn.disconnect()
        }
    }

    /** Hides the banner for this version (Settings still offers it). */
    fun dismiss(c: Context, version: String) {
        _dismissed.value = version
        prefs(c).edit().putString(KEY_DISMISSED, version).apply()
    }

    /** Whether Android lets MedTracker install apps (the one-time "Install unknown apps" switch). */
    fun canInstall(c: Context): Boolean = c.packageManager.canRequestPackageInstalls()

    private fun apkFile(c: Context, version: String): File =
        File(c.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "MedTracker-$version.apk")

    /**
     * Update: first asks GitHub once more for the newest release, so a version that came out since
     * the last check is fetched straight away; if that check fails, downloads [r] as shown.
     */
    fun download(c: Context, r: Release) {
        val app = c.applicationContext
        if (_state.value is State.Downloading) return
        _state.value = State.Downloading(r, 0f)
        downloading = scope.launch {
            val newest = (runCatching { fetch(app) }.getOrNull() as? State.Available)?.release
            val target = newest?.takeIf { Versions.isNewer(it.version, r.version) } ?: r
            if (newest != null) prefs(app).edit().putLong(KEY_LAST, System.currentTimeMillis()).apply()
            startDownload(app, target)
        }
    }

    private fun startDownload(app: Context, r: Release) {
        val dm = app.getSystemService(DownloadManager::class.java)
        val file = apkFile(app, r.version)
        // Already downloaded (e.g. it finished while MedTracker was in the background): straight to the installer.
        if (file.exists() && r.size > 0 && file.length() == r.size) { _state.value = State.Available(r); install(app, file); return }
        app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.listFiles()?.forEach { f -> if (f.name.endsWith(".apk")) f.delete() }
        val req = DownloadManager.Request(r.url.toUri())
            .setTitle("MedTracker ${r.version}")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationUri(Uri.fromFile(file))
        val id = runCatching { dm.enqueue(req) }.getOrElse { _state.value = State.Failed; return }
        downloadId = id
        _state.value = State.Downloading(r, 0f)
        downloading = scope.launch {
            while (isActive) {
                delay(400)
                val q = dm.query(DownloadManager.Query().setFilterById(id))
                if (q == null || !q.moveToFirst()) { q?.close(); _state.value = State.Available(r); break }
                val status = q.getInt(q.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                val done = q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                val total = q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)).takeIf { it > 0 } ?: r.size
                q.close()
                when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        _state.value = State.Available(r)
                        install(app, file)
                        break
                    }
                    DownloadManager.STATUS_FAILED -> { _state.value = State.Failed; break }
                    else -> _state.value = State.Downloading(r, if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f)
                }
            }
            downloadId = null
        }
    }

    fun cancel(c: Context) {
        val r = (_state.value as? State.Downloading)?.release ?: return
        downloading?.cancel()
        downloadId?.let { c.getSystemService(DownloadManager::class.java).remove(it) }
        downloadId = null
        _state.value = State.Available(r)
    }

    /** Opens Android's "Do you want to update this app?" for the downloaded APK. */
    private fun install(c: Context, file: File) = runCatching {
        val uri = FileProvider.getUriForFile(c, c.packageName + ".files", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(intent)
    }
}
