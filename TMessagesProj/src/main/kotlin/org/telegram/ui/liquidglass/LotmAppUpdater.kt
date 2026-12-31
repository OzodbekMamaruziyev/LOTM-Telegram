package org.telegram.ui.liquidglass

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.BetaUpdate
import org.telegram.messenger.FileLog
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.UserConfig
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.LaunchActivity
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class LotmReleaseInfo(
    val tagName: String,
    val versionName: String,
    val versionCode: Long,
    val lotmBuild: Int,
    val changelog: String,
    val apkName: String,
    val apkUrl: String,
    val apkSizeBytes: Long
)

/**
 * Native in-app GitHub Releases auto-updater for LOTM (`OzodbekMamaruziyev/LOTM-Telegram`).
 *
 * Pure parsing/comparison helpers ([parseReleasesJson], [isNewerRelease]) use a self-contained
 * minimal Kotlin JSON parser with zero Android framework / `org.json` stub dependencies so they
 * work identically in JVM unit tests and on Android devices.
 */
object LotmAppUpdater {

    const val GITHUB_OWNER = "OzodbekMamaruziyev"
    const val GITHUB_REPO = "LOTM-Telegram"
    const val RELEASES_API_URL =
        "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases?per_page=10"
    const val CURRENT_LOTM_BUILD = 14
    const val AUTO_CHECK_INTERVAL_MS = 2L * 60L * 60L * 1000L

    private val executor = Executors.newSingleThreadExecutor()
    private val checking = AtomicBoolean(false)
    private val downloading = AtomicBoolean(false)
    private val cancelRequested = AtomicBoolean(false)

    @Volatile
    private var lastCheckMs: Long = 0L

    @Volatile
    private var pendingRelease: LotmReleaseInfo? = null

    @Volatile
    private var pendingBetaUpdate: BetaUpdate? = null

    @Volatile
    private var downloadProgress: Float = 0f

    @Volatile
    private var downloadedApkFile: File? = null

    @Volatile
    private var activeProgressDialog: AlertDialog? = null

    // ===== Pure JVM-testable release parser & version comparator =====

    @JvmStatic
    @JvmOverloads
    fun parseReleasesJson(json: String, preferArm64: Boolean = true): LotmReleaseInfo? {
        val trimmed = json.trim()
        if (!trimmed.startsWith("[")) return null
        val root = runCatching { MiniJsonParser(trimmed).parseValue() }.getOrNull() as? List<*>
            ?: return null

        var best: LotmReleaseInfo? = null
        for (entry in root) {
            val map = entry as? Map<*, *> ?: continue
            val isDraft = map["draft"] as? Boolean ?: false
            if (isDraft) continue

            val tagName = (map["tag_name"] as? String)?.trim().orEmpty()
            val body = (map["body"] as? String)?.trim().orEmpty()
            val assetsRaw = map["assets"] as? List<*> ?: continue

            var chosenName = ""
            var chosenUrl = ""
            var chosenSize = 0L
            var firstName = ""
            var firstUrl = ""
            var firstSize = 0L

            for (assetAny in assetsRaw) {
                val asset = assetAny as? Map<*, *> ?: continue
                val name = (asset["name"] as? String)?.trim().orEmpty()
                val url = (asset["browser_download_url"] as? String)?.trim().orEmpty()
                val size = (asset["size"] as? Number)?.toLong() ?: 0L
                if (!name.lowercase().endsWith(".apk") || url.isEmpty()) continue
                if (firstUrl.isEmpty()) {
                    firstName = name
                    firstUrl = url
                    firstSize = size
                }
                if (preferArm64 && name.lowercase().contains("arm64")) {
                    chosenName = name
                    chosenUrl = url
                    chosenSize = size
                    break
                }
            }

            if (chosenUrl.isEmpty()) {
                chosenName = firstName
                chosenUrl = firstUrl
                chosenSize = firstSize
            }
            if (chosenUrl.isEmpty()) continue

            val versionCode = extractLong(
                Regex("(?i)(?:lotm-version-code|versionCode)\\s*[:=]\\s*(\\d+)"),
                body
            )
            val lotmBuild = extractInt(
                Regex("(?i)lotm-build\\s*[:=]\\s*(\\d+)"),
                body
            ) ?: extractInt(
                Regex("(?i)-[vb](\\d+)"),
                tagName
            ) ?: extractInt(
                Regex("(?i)-v(\\d+)\\.apk$"),
                chosenName
            ) ?: 0

            val versionName = Regex("(?i)v?(\\d+\\.\\d+\\.\\d+)").find(tagName)?.groupValues?.getOrNull(1)
                ?: tagName.ifEmpty { "0.0.0" }

            val candidate = LotmReleaseInfo(
                tagName = tagName,
                versionName = versionName,
                versionCode = versionCode ?: 0L,
                lotmBuild = lotmBuild,
                changelog = body,
                apkName = chosenName,
                apkUrl = chosenUrl,
                apkSizeBytes = chosenSize
            )
            if (best == null || isNewerRelease(best.versionCode, best.lotmBuild, candidate)) {
                best = candidate
            }
        }
        return best
    }

    @JvmStatic
    fun isNewerRelease(
        installedVersionCode: Long,
        installedLotmBuild: Int,
        remote: LotmReleaseInfo
    ): Boolean {
        if (remote.versionCode > 0L && installedVersionCode > 0L) {
            if (remote.versionCode != installedVersionCode) {
                return remote.versionCode > installedVersionCode
            }
            return remote.lotmBuild > installedLotmBuild
        }
        return remote.lotmBuild > installedLotmBuild
    }

    private fun extractLong(regex: Regex, text: String): Long? =
        regex.find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()

    private fun extractInt(regex: Regex, text: String): Int? =
        regex.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()

    private class MiniJsonParser(private val src: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWs()
            if (pos >= src.length) return null
            return when (src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> parseLiteral("true", true)
                'f' -> parseLiteral("false", false)
                'n' -> parseLiteral("null", null)
                else -> parseNumber()
            }
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun parseObject(): Map<String, Any?> {
            val map = LinkedHashMap<String, Any?>()
            pos++ // '{'
            skipWs()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (pos < src.length) {
                skipWs()
                if (pos >= src.length || src[pos] != '"') error("Expected string key at $pos")
                val key = parseString()
                skipWs()
                if (pos >= src.length || src[pos] != ':') error("Expected ':' at $pos")
                pos++
                val value = parseValue()
                map[key] = value
                skipWs()
                if (pos >= src.length) break
                when (src[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> error("Expected ',' or '}' at $pos")
                }
            }
            return map
        }

        private fun parseArray(): List<Any?> {
            val list = ArrayList<Any?>()
            pos++ // '['
            skipWs()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (pos < src.length) {
                list.add(parseValue())
                skipWs()
                if (pos >= src.length) break
                when (src[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> error("Expected ',' or ']' at $pos")
                }
            }
            return list
        }

        private fun parseString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                if (ch == '"') return sb.toString()
                if (ch == '\\' && pos < src.length) {
                    val esc = src[pos++]
                    when (esc) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 <= src.length) {
                                val hex = src.substring(pos, pos + 4)
                                pos += 4
                                val code = hex.toIntOrNull(16)
                                if (code != null) sb.append(code.toChar())
                            }
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(ch)
                }
            }
            error("Unterminated string")
        }

        private fun parseLiteral(lit: String, value: Any?): Any? {
            if (!src.startsWith(lit, pos)) error("Expected $lit at $pos")
            pos += lit.length
            return value
        }

        private fun parseNumber(): Number {
            val start = pos
            if (pos < src.length && src[pos] == '-') pos++
            while (pos < src.length && (src[pos].isDigit() || src[pos] == '.' || src[pos] == 'e' || src[pos] == 'E' || src[pos] == '+' || src[pos] == '-')) {
                if ((src[pos] == '+' || src[pos] == '-') && pos > start && src[pos - 1] != 'e' && src[pos - 1] != 'E') {
                    break
                }
                pos++
            }
            val token = src.substring(start, pos)
            return if (token.contains('.') || token.contains('e') || token.contains('E')) {
                token.toDouble()
            } else {
                token.toLong()
            }
        }
    }

    // ===== Android runtime updater =====

    @JvmStatic
    fun getInstalledVersionCode(context: Context?): Long {
        val ctx = context?.applicationContext ?: runCatching { ApplicationLoader.applicationContext }.getOrNull()
            ?: return 0L
        return runCatching {
            val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            PackageInfoCompat.getLongVersionCode(pi)
        }.getOrDefault(0L)
    }

    @JvmStatic
    fun getInstalledVersionLabel(context: Context?): String {
        val ctx = context?.applicationContext ?: runCatching { ApplicationLoader.applicationContext }.getOrNull()
        val versionName = ctx?.let {
            runCatching { it.packageManager.getPackageInfo(it.packageName, 0).versionName }.getOrNull()
        } ?: "13.4.6"
        return "v$versionName (v$CURRENT_LOTM_BUILD)"
    }

    @JvmStatic
    fun getPendingUpdate(): BetaUpdate? = pendingBetaUpdate

    @JvmStatic
    fun getPendingRelease(): LotmReleaseInfo? = pendingRelease

    @JvmStatic
    fun isDownloading(): Boolean = downloading.get()

    @JvmStatic
    fun getDownloadProgress(): Float = downloadProgress

    @JvmStatic
    fun getDownloadedApkFile(): File? {
        val rel = pendingRelease ?: return null
        val f = downloadedApkFile
        if (f != null && f.exists() && f.length() > 1_000_000L && f.name.contains("_${rel.versionCode}_b${rel.lotmBuild}.")) {
            return f
        }
        val appCtx = runCatching { ApplicationLoader.applicationContext }.getOrNull() ?: return null
        val candidate = File(File(appCtx.filesDir, "cache"), "lotm_update_${rel.versionCode}_b${rel.lotmBuild}.apk")
        return if (candidate.exists() && candidate.length() > 1_000_000L) {
            downloadedApkFile = candidate
            candidate
        } else {
            null
        }
    }

    @JvmStatic
    fun cancelDownload() {
        cancelRequested.set(true)
        dismissProgressDialog()
    }

    @JvmStatic
    fun checkForUpdates(force: Boolean, onDone: Runnable?) {
        val now = System.currentTimeMillis()
        if (!force && lastCheckMs > 0L && (now - lastCheckMs) < AUTO_CHECK_INTERVAL_MS) {
            AndroidUtilities.runOnUIThread { onDone?.run() }
            return
        }
        if (!checking.compareAndSet(false, true)) {
            AndroidUtilities.runOnUIThread { onDone?.run() }
            return
        }
        executor.execute {
            var foundNew = false
            try {
                val json = fetchTextWithRedirects(RELEASES_API_URL, 5)
                lastCheckMs = System.currentTimeMillis()
                val preferArm64 = isDeviceArm64()
                val latest = parseReleasesJson(json, preferArm64)
                val appCtx = ApplicationLoader.applicationContext
                val installedCode = getInstalledVersionCode(appCtx)
                if (latest != null && isNewerRelease(installedCode, CURRENT_LOTM_BUILD, latest)) {
                    pendingRelease = latest
                    pendingBetaUpdate = BetaUpdate(
                        latest.versionName,
                        latest.versionCode.coerceIn(1L, Int.MAX_VALUE.toLong()).toInt(),
                        latest.changelog
                    )
                    foundNew = true
                    // Check if already downloaded on disk
                    getDownloadedApkFile()
                } else {
                    pendingRelease = null
                    pendingBetaUpdate = null
                }
            } catch (e: Throwable) {
                FileLog.e("LotmAppUpdater check failed", e)
            } finally {
                checking.set(false)
                AndroidUtilities.runOnUIThread {
                    if (foundNew) {
                        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.appUpdateAvailable)
                    }
                    onDone?.run()
                }
            }
        }
    }

    @JvmStatic
    @JvmOverloads
    fun downloadUpdate(activityOrContext: Context?, autoInstallOnFinish: Boolean = true) {
        val rel = pendingRelease ?: return
        val existing = getDownloadedApkFile()
        if (existing != null) {
            if (autoInstallOnFinish) {
                val act = activityOrContext as? Activity ?: LaunchActivity.instance
                if (act != null) installDownloadedApk(act)
            }
            return
        }
        if (!downloading.compareAndSet(false, true)) return
        cancelRequested.set(false)
        downloadProgress = 0f

        val appCtx = activityOrContext?.applicationContext ?: ApplicationLoader.applicationContext
        val cacheDir = File(appCtx.filesDir, "cache").apply { mkdirs() }
        val finalFile = File(cacheDir, "lotm_update_${rel.versionCode}_b${rel.lotmBuild}.apk")
        val partFile = File(cacheDir, "${finalFile.name}.part")

        AndroidUtilities.runOnUIThread {
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.appUpdateLoading)
        }

        executor.execute {
            var conn: HttpURLConnection? = null
            var lastNotifyMs = 0L
            try {
                conn = openConnectionWithRedirects(rel.apkUrl, 5, "application/octet-stream")
                val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: rel.apkSizeBytes
                if (partFile.exists()) partFile.delete()

                var downloaded = 0L
                BufferedInputStream(conn.inputStream, 32 * 1024).use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            if (cancelRequested.get()) {
                                throw InterruptedException("Update download cancelled")
                            }
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                downloadProgress = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 0.99f)
                            }
                            val now = System.currentTimeMillis()
                            if (now - lastNotifyMs >= 80L) {
                                lastNotifyMs = now
                                val pInt = (downloadProgress * 100f).toInt().coerceIn(0, 99)
                                AndroidUtilities.runOnUIThread {
                                    activeProgressDialog?.setProgress(pInt)
                                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.appUpdateLoading)
                                }
                            }
                        }
                        output.flush()
                    }
                }

                if (partFile.length() < 1_000_000L) {
                    throw IllegalStateException("Downloaded APK is too small (${partFile.length()} bytes)")
                }
                cacheDir.listFiles()?.forEach { f ->
                    if (f.name.startsWith("lotm_update_") && f.name.endsWith(".apk") && f.name != finalFile.name) {
                        runCatching { f.delete() }
                    }
                }
                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }
                downloadedApkFile = finalFile
                downloadProgress = 1f

                AndroidUtilities.runOnUIThread {
                    dismissProgressDialog()
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.appUpdateLoading)
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.appUpdateAvailable)
                    if (autoInstallOnFinish) {
                        val act = activityOrContext as? Activity ?: LaunchActivity.instance
                        if (act != null && !act.isFinishing) {
                            installDownloadedApk(act)
                        }
                    }
                }
            } catch (_: InterruptedException) {
                runCatching { partFile.delete() }
                downloadProgress = 0f
                AndroidUtilities.runOnUIThread {
                    dismissProgressDialog()
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.appUpdateLoading)
                }
            } catch (e: Throwable) {
                FileLog.e("LotmAppUpdater download failed", e)
                runCatching { partFile.delete() }
                downloadProgress = 0f
                AndroidUtilities.runOnUIThread {
                    dismissProgressDialog()
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.appUpdateLoading)
                    val frag = LaunchActivity.getLastFragment()
                    if (frag != null) {
                        BulletinFactory.of(frag).createErrorBulletin("Yuklab olishda xatolik: ${e.message ?: "Internetni tekshiring"}").show()
                    }
                }
            } finally {
                runCatching { conn?.disconnect() }
                downloading.set(false)
            }
        }
    }

    @JvmStatic
    fun installDownloadedApk(activity: Activity?): Boolean {
        if (activity == null || activity.isFinishing) return false
        val apkFile = getDownloadedApkFile() ?: return false
        if (!ApplicationLoader.applicationLoaderInstance.checkApkInstallPermissions(activity)) {
            return false
        }
        return runCatching {
            val uri = FileProvider.getUriForFile(
                activity,
                ApplicationLoader.getApplicationId() + ".provider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activity.startActivity(intent)
            true
        }.onFailure {
            FileLog.e("LotmAppUpdater install failed", it)
        }.getOrDefault(false)
    }

    @JvmStatic
    fun showUpdateDialog(context: Context?, update: BetaUpdate?) {
        val act = (context as? Activity) ?: LaunchActivity.instance ?: return
        if (act.isFinishing || act.isDestroyed) return
        val rel = pendingRelease ?: return
        val alreadyDownloaded = getDownloadedApkFile() != null
        val sizeText = if (rel.apkSizeBytes > 0L) {
            String.format("%.1f MB", rel.apkSizeBytes / (1024f * 1024f))
        } else {
            ""
        }
        val cleanNotes = rel.changelog
            .replace(Regex("(?im)^\\s*(?:lotm-version-code|versionCode|lotm-build)\\s*[:=].*$"), "")
            .trim()
            .take(520)

        val msg = buildString {
            append("Yangi versiya: v").append(rel.versionName)
            if (rel.lotmBuild > 0) append(" (v").append(rel.lotmBuild).append(")")
            if (sizeText.isNotEmpty()) append("\nHajmi: ").append(sizeText)
            append("\nLiquid Glass, Jelly va barcha sozlamalaringiz saqlanib qoladi.")
            if (cleanNotes.isNotEmpty()) {
                append("\n\n").append(cleanNotes)
            }
        }

        AndroidUtilities.runOnUIThread {
            if (act.isFinishing || act.isDestroyed) return@runOnUIThread
            val builder = AlertDialog.Builder(act)
            builder.setTitle("LOTM yangilanishi mavjud")
            builder.setMessage(msg)
            builder.setPositiveButton(if (alreadyDownloaded) "Hozir o‘rnatish" else "Yuklab olish va yangilash") { _, _ ->
                if (getDownloadedApkFile() != null) {
                    installDownloadedApk(act)
                } else {
                    showDownloadProgressDialog(act, rel)
                    downloadUpdate(act, true)
                }
            }
            builder.setNegativeButton("Keyinroq", null)
            builder.show()
        }
    }

    private fun showDownloadProgressDialog(activity: Activity, rel: LotmReleaseInfo) {
        dismissProgressDialog()
        if (activity.isFinishing || activity.isDestroyed) return
        val dialog = AlertDialog(activity, AlertDialog.ALERT_TYPE_LOADING)
        dialog.setTitle("LOTM v${rel.versionName} yuklanmoqda...")
        dialog.setMessage("Yuklab bo‘lingach o‘rnatish oynasi avtomatik ochiladi.")
        dialog.setNegativeButton("Bekor qilish") { _, _ ->
            cancelDownload()
        }
        dialog.setCancelable(false)
        dialog.setCanCancel(false)
        activeProgressDialog = dialog
        dialog.show()
    }

    private fun dismissProgressDialog() {
        val d = activeProgressDialog
        activeProgressDialog = null
        if (d != null) {
            runCatching { d.dismiss() }
        }
    }

    private fun isDeviceArm64(): Boolean =
        runCatching {
            Build.SUPPORTED_ABIS.any { it.equals("arm64-v8a", ignoreCase = true) }
        }.getOrDefault(true)

    private fun fetchTextWithRedirects(url: String, maxRedirects: Int): String {
        val conn = openConnectionWithRedirects(url, maxRedirects, "application/vnd.github+json")
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("GitHub API HTTP $code")
            }
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    private fun openConnectionWithRedirects(
        startUrl: String,
        maxRedirects: Int,
        accept: String
    ): HttpURLConnection {
        var currentUrl = startUrl
        var redirects = 0
        while (true) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 12_000
                readTimeout = 25_000
                requestMethod = "GET"
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", "LOTM-Telegram-Updater/1.0")
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_MOVED_TEMP
                || code == HttpURLConnection.HTTP_MOVED_PERM
                || code == HttpURLConnection.HTTP_SEE_OTHER
                || code == 307
                || code == 308
            ) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank() || redirects >= maxRedirects) {
                    throw IllegalStateException("Too many redirects ($code)")
                }
                currentUrl = URL(URL(currentUrl), loc).toString()
                redirects++
                continue
            }
            return conn
        }
    }
}
