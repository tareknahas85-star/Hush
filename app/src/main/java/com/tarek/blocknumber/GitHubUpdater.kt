package com.tarek.blocknumber

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val versionCode: Long,
    val notes: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val publishedAtMs: Long
)

/**
 * Checks GitHub Releases for newer Hush APK builds, downloads the APK to app cache,
 * and launches Android's package installer via FileProvider.
 */
object GitHubUpdater {

    const val RELEASES_API_URL =
        "https://api.github.com/repos/tareknahas85-star/Hush/releases"

    private val executor = Executors.newSingleThreadExecutor()
    private val semVerRegex = Regex("""(\d+\.\d+\.\d+)""")
    private val buildRegex = Regex("""build\s+(\d+)""", RegexOption.IGNORE_CASE)

    sealed class CheckResult {
        data class UpdateAvailable(val release: ReleaseInfo) : CheckResult()
        data class UpToDate(val currentVersion: String, val latestTag: String) : CheckResult()
        data class Failed(val message: String) : CheckResult()
    }

    fun checkAsync(context: Context, callback: (CheckResult) -> Unit) {
        val appContext = context.applicationContext
        executor.execute {
            val result = try {
                val pkg = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
                val currentName = pkg.versionName ?: "0.0.0"
                val currentCode = PackageInfoCompat.getLongVersionCode(pkg)
                val installedTime = pkg.lastUpdateTime

                val json = fetchString(RELEASES_API_URL)
                val best = parseBestRelease(json)
                    ?: return@execute callback(CheckResult.UpToDate(currentName, ""))

                if (isNewer(best, currentName, currentCode, installedTime)) {
                    CheckResult.UpdateAvailable(best)
                } else {
                    CheckResult.UpToDate(currentName, best.tagName)
                }
            } catch (e: Exception) {
                CheckResult.Failed(e.message ?: e.javaClass.simpleName)
            }
            callback(result)
        }
    }

    fun downloadApkAsync(
        context: Context,
        apkUrl: String,
        onProgress: (Int) -> Unit,
        onDone: (Result<File>) -> Unit
    ) {
        val appContext = context.applicationContext
        executor.execute {
            val outcome = runCatching {
                val updatesDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
                val target = File(updatesDir, "hush-update.apk")
                if (target.exists()) target.delete()

                val conn = openConnectionWithRedirects(apkUrl)
                try {
                    if (conn.responseCode != 200) {
                        throw IllegalStateException("HTTP ${conn.responseCode}")
                    }
                    val total = conn.contentLengthLong
                    var downloaded = 0L
                    var lastPercent = -1

                    conn.inputStream.use { input ->
                        FileOutputStream(target).use { output ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                output.write(buf, 0, read)
                                downloaded += read
                                if (total > 0) {
                                    val pct = ((downloaded * 100) / total).toInt().coerceIn(0, 100)
                                    if (pct != lastPercent) {
                                        lastPercent = pct
                                        onProgress(pct)
                                    }
                                }
                            }
                        }
                    }
                    target
                } finally {
                    conn.disconnect()
                }
            }
            onDone(outcome)
        }
    }

    /**
     * Launches Android's installer for [apkFile].
     * Returns `true` if installer intent started, or `false` if the user must first
     * enable "Install unknown apps" for Hush (settings page is opened automatically).
     */
    fun installApk(activity: Activity, apkFile: File): Boolean {
        if (!activity.packageManager.canRequestPackageInstalls()) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${activity.packageName}")
            )
            activity.startActivity(settingsIntent)
            return false
        }

        val uri = FileProvider.getUriForFile(
            activity,
            "${activity.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        activity.startActivity(installIntent)
        return true
    }

    internal fun compareSemVer(a: String, b: String): Int {
        val pa = a.removePrefix("v").trim().split(".").map { it.toIntOrNull() ?: 0 }
        val pb = b.removePrefix("v").trim().split(".").map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(pa.size, pb.size, 3)
        for (i in 0 until maxLen) {
            val da = pa.getOrElse(i) { 0 }
            val db = pb.getOrElse(i) { 0 }
            if (da != db) return da.compareTo(db)
        }
        return 0
    }

    internal fun isNewer(
        release: ReleaseInfo,
        currentVersionName: String,
        currentVersionCode: Long,
        installedTimeMs: Long
    ): Boolean {
        if (release.versionCode > 0L && release.versionCode > currentVersionCode) return true
        if (release.versionName.isNotBlank() &&
            compareSemVer(release.versionName, currentVersionName) > 0
        ) return true
        // Rolling "latest" release without bumped version metadata: compare publish timestamp
        if (release.tagName.equals("latest", ignoreCase = true) &&
            release.versionName.isBlank() &&
            release.versionCode == 0L &&
            release.publishedAtMs > installedTimeMs + 5 * 60_000L
        ) return true
        return false
    }

    internal fun selectBestRelease(candidates: List<ReleaseInfo>): ReleaseInfo? {
        if (candidates.isEmpty()) return null
        return candidates.maxWithOrNull { a, b ->
            when {
                a.versionName.isNotBlank() && b.versionName.isNotBlank() -> {
                    val c = compareSemVer(a.versionName, b.versionName)
                    if (c != 0) c else a.publishedAtMs.compareTo(b.publishedAtMs)
                }
                a.versionCode != b.versionCode -> a.versionCode.compareTo(b.versionCode)
                else -> a.publishedAtMs.compareTo(b.publishedAtMs)
            }
        }
    }

    internal fun buildReleaseInfo(
        tag: String,
        title: String,
        body: String,
        apkUrl: String,
        apkSize: Long,
        publishedAt: String
    ): ReleaseInfo {
        val combined = "$tag $title $body"
        val versionName = semVerRegex.find(tag)?.groupValues?.get(1)
            ?: semVerRegex.find("$title $body")?.groupValues?.get(1).orEmpty()
        val versionCode = buildRegex.find(combined)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        return ReleaseInfo(
            tagName = tag,
            versionName = versionName,
            versionCode = versionCode,
            notes = body,
            apkUrl = apkUrl,
            apkSizeBytes = apkSize,
            publishedAtMs = parseIsoDate(publishedAt)
        )
    }

    internal fun parseBestRelease(jsonArrayString: String): ReleaseInfo? {
        val arr = JSONArray(jsonArrayString)
        val candidates = mutableListOf<ReleaseInfo>()

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.optBoolean("draft", false)) continue

            val assets = obj.optJSONArray("assets") ?: continue
            var apkUrl = ""
            var apkSize = 0L
            for (j in 0 until assets.length()) {
                val asset = assets.optJSONObject(j) ?: continue
                val name = asset.optString("name")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.optString("browser_download_url")
                    apkSize = asset.optLong("size", 0L)
                    break
                }
            }
            if (apkUrl.isEmpty()) continue

            candidates.add(
                buildReleaseInfo(
                    tag = obj.optString("tag_name").trim(),
                    title = obj.optString("name").trim(),
                    body = obj.optString("body").trim(),
                    apkUrl = apkUrl,
                    apkSize = apkSize,
                    publishedAt = obj.optString("published_at")
                )
            )
        }

        return selectBestRelease(candidates)
    }

    private fun parseIsoDate(raw: String): Long {
        if (raw.isBlank()) return 0L
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            fmt.parse(raw)?.time ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    private fun fetchString(url: String): String {
        val conn = openConnectionWithRedirects(url)
        return try {
            if (conn.responseCode == 403) {
                throw IllegalStateException("GitHub API rate limit reached")
            }
            if (conn.responseCode != 200) {
                throw IllegalStateException("HTTP ${conn.responseCode}")
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun openConnectionWithRedirects(startUrl: String): HttpURLConnection {
        var current = startUrl
        repeat(6) {
            val conn = URL(current).openConnection() as HttpURLConnection
            conn.connectTimeout = 15_000
            conn.readTimeout = 60_000
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "Hush-Android")
            val code = conn.responseCode
            if (code in 301..308) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) throw IllegalStateException("Redirect missing Location")
                current = loc
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects")
    }
}
