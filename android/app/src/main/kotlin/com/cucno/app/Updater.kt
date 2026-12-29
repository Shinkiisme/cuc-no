package com.cucno.app

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/** A version of the app newer than this one, and the file for this phone. */
data class NewVersion(val name: String, val url: String, val bytes: Long)

/** Reads GitHub's answer about the latest release; null unless it is newer than [mine] and has a file for one of [processors], best first. */
fun newVersion(answer: String, mine: String, processors: List<String>): NewVersion? {
    val release = Json.parseToJsonElement(answer).jsonObject
    val name = release.getValue("tag_name").jsonPrimitive.content.removePrefix("v")
    if (!isNewer(name, mine)) return null
    val files = release.getValue("assets").jsonArray.map { it.jsonObject }
    val file = processors.firstNotNullOfOrNull { p -> files.firstOrNull { it.getValue("name").jsonPrimitive.content.endsWith("$p.apk") } } ?: return null
    return NewVersion(name, file.getValue("browser_download_url").jsonPrimitive.content, file.getValue("size").jsonPrimitive.long)
}

/** By number, not by letter: 1.10 comes after 1.9. */
fun isNewer(one: String, other: String): Boolean {
    val (a, b) = listOf(one, other).map { v -> v.split('.').map { it.toIntOrNull() ?: 0 } }
    return (0 until maxOf(a.size, b.size)).map { (a.getOrNull(it) ?: 0).compareTo(b.getOrNull(it) ?: 0) }.firstOrNull { it != 0 } == 1
}

/**
 * Finds, fetches and hands over new versions. Nothing else in the app uses the network, and `network_security.xml` lets
 * nothing else through. Android itself refuses an update that is not signed with the key of the app already here.
 */
class Updater(private val context: Context) {
    sealed interface Step {
        data object Found : Step
        data class Loading(val part: Float, val waiting: Boolean) : Step
        data object Ready : Step
    }

    private val prefs = context.getSharedPreferences("cucno_update", Context.MODE_PRIVATE)
    private val downloads = context.getSystemService(DownloadManager::class.java)
    private val lock = Any()
    private val file get() = context.getExternalFilesDir(DIR)?.let { File(it, FILE) }

    /** The newer version, once one is known. */
    var found by mutableStateOf(prefs.getString("name", null)?.takeIf { isNewer(it, BuildConfig.VERSION_NAME) }
        ?.let { NewVersion(it, prefs.getString("url", null).orEmpty(), prefs.getLong("bytes", 0)) })
        private set
    var step by mutableStateOf<Step>(Step.Found)
        private set
    /** The version the user does not want to hear about now. */
    var putOff by mutableStateOf(prefs.getString("put_off", null))
        private set

    fun later() { if (step != Step.Ready) drop(); putOff = found?.name; prefs.edit().putString("put_off", putOff).apply() }

    private val autoState = mutableStateOf(prefs.getBoolean("auto", true))
    /** Looks for new versions and fetches them over Wi-Fi without being told to. When off, the network is left alone until the user asks. */
    var auto: Boolean
        get() = autoState.value
        set(value) {
            autoState.value = value
            // Switched on, it looks right away.
            prefs.edit().putBoolean("auto", value).remove("asked_at").apply()
            if (!value && !wanted && step != Step.Ready) drop()
        }
    /** Whether the download was asked for with a tap. */
    val wanted get() = prefs.getBoolean("wanted", false)

    /** Asks for the latest version: at most once a day by itself, always [byHand]. False when nobody answered. */
    suspend fun check(byHand: Boolean): Boolean = withContext(Dispatchers.IO) {
        look()
        val now = System.currentTimeMillis()
        if (!byHand && (!auto || now - prefs.getLong("asked_at", 0) in 0 until DAY)) return@withContext true
        prefs.edit().putLong("asked_at", now).apply()
        try {
            val new = newVersion(ask(), BuildConfig.VERSION_NAME, Build.SUPPORTED_ABIS.toList())
            if (new?.name != found?.name) drop()
            prefs.edit().putString("name", new?.name).putString("url", new?.url).putLong("bytes", new?.bytes ?: 0).apply()
            found = new
            if (!byHand && new != null && new.name != putOff && prefs.getLong("download", -1) < 0) download(byHand = false)
            true
        } catch (_: Exception) {
            // Offline, or an answer that makes no sense. By itself it tries again in an hour.
            prefs.edit().putLong("asked_at", now - DAY + HOUR).apply()
            false
        }
    }

    private fun ask(): String = (URL(BuildConfig.UPDATE_URL).openConnection() as HttpURLConnection).run {
        connectTimeout = 10_000
        readTimeout = 10_000
        // The default one names the phone's model.
        setRequestProperty("User-Agent", AGENT)
        try { inputStream.bufferedReader().use { it.readText() } } finally { disconnect() }
    }

    /** The phone's own download service carries on when the app is closed or the network drops. Mobile data is only spent [byHand]. */
    fun download(byHand: Boolean) = synchronized(lock) {
        val new = found ?: return@synchronized
        drop()
        val id = downloads.enqueue(DownloadManager.Request(Uri.parse(new.url)).setTitle("${context.getString(R.string.app_name)} ${new.name}")
            .setMimeType(APK).setAllowedOverMetered(byHand).addRequestHeader("User-Agent", AGENT)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, DIR, FILE))
        prefs.edit().putLong("download", id).putBoolean("wanted", byHand).apply()
        step = Step.Loading(0f, false)
    }

    /** Brings [step] up to date. Returns what went wrong, if something did. */
    suspend fun follow(): String? = withContext(Dispatchers.IO) { look() }

    private fun look(): String? = synchronized(lock) {
        val id = prefs.getLong("download", -1).takeIf { it >= 0 } ?: return@synchronized null
        // This is the new version now; the file is only in the way.
        val new = found ?: return@synchronized drop().let { null }
        downloads.query(DownloadManager.Query().setFilterById(id))?.use { row ->
            if (!row.moveToFirst()) return@use
            fun read(column: String) = row.getLong(row.getColumnIndexOrThrow(column))
            when (val status = read(DownloadManager.COLUMN_STATUS).toInt()) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    val target = file
                    if (target == null || !target.exists()) {
                        if (prefs.getLong("download", -1) == id) drop()
                        return@synchronized "File tải về đã bị xóa. Tải lại nhé."
                    }
                    step = Step.Ready
                }
                DownloadManager.STATUS_FAILED -> {
                    val full = read(DownloadManager.COLUMN_REASON).toInt() == DownloadManager.ERROR_INSUFFICIENT_SPACE
                    if (prefs.getLong("download", -1) == id) drop()
                    return@synchronized if (full) "Máy hết chỗ. Dọn bớt rồi tải lại." else "Tải hỏng giữa chừng. Thử lại nhé."
                }
                // Fetching by itself and waiting for Wi-Fi: offered as before, so the user can still have it at once.
                else -> step = if (!wanted && status != DownloadManager.STATUS_RUNNING) Step.Found
                    else Step.Loading((read(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR).toFloat() / new.bytes.coerceAtLeast(1)).coerceIn(0f, 1f), status != DownloadManager.STATUS_RUNNING)
            }
            return@synchronized null
        }
        // Cancelled from the notification, or cleaned up by the phone.
        if (prefs.getLong("download", -1) == id) drop()
        null
    }

    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    /** Opens the phone's installer. False, and the file is gone, when it is not a newer copy of this app. */
    fun install(): Boolean {
        val target = file ?: run { drop(); return false }
        if (!target.exists()) { drop(); return false }
        val info = context.packageManager.getPackageArchiveInfo(target.path, 0)
        val minCode = if (BuildConfig.DEBUG) BuildConfig.VERSION_CODE else BuildConfig.VERSION_CODE + 1
        if (info?.packageName != context.packageName || PackageInfoCompat.getLongVersionCode(info) < minCode) { drop(); return false }
        // Cleared, or the phone brings back the "App installed" page left over from the update before.
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(FileProvider.getUriForFile(context, "${context.packageName}.files", target), APK)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        return true
    }

    private fun drop() = synchronized(lock) {
        prefs.getLong("download", -1).takeIf { it >= 0 }?.let { downloads.remove(it) }
        // The download service would put a second file beside one that is still there.
        file?.delete()
        prefs.edit().remove("download").apply()
        step = Step.Found
    }

    private companion object {
        const val DIR = "update"
        const val FILE = "cucno.apk"
        const val APK = "application/vnd.android.package-archive"
        const val AGENT = "update-check"
        const val HOUR = 3_600_000L
        const val DAY = 24 * HOUR
    }
}
