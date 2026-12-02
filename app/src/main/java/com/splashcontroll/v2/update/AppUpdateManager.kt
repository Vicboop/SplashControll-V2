package com.splashcontroll.v2.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.splashcontroll.v2.AppConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

sealed class UpdateCheckResult {
    data class UpdateAvailable(val release: AppReleaseInfo) : UpdateCheckResult()
    data object UpToDate : UpdateCheckResult()
    data object NotConfigured : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

object AppUpdateManager {
    private const val UPDATES_DIR_NAME = "updates"
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val DOWNLOAD_READ_TIMEOUT_MS = 30_000
    private const val MAX_REDIRECTS = 5

    suspend fun checkForUpdate(
        repo: String = AppConfig.githubUpdateRepo,
        currentVersion: String = AppConfig.versionName
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val cleanRepo = repo.trim()
        if (cleanRepo.isEmpty()) return@withContext UpdateCheckResult.NotConfigured
        if (!isValidGithubRepo(cleanRepo)) {
            return@withContext UpdateCheckResult.Error(
                "Repositório GitHub inválido ($cleanRepo). Usa o formato utilizador/repositorio."
            )
        }

        val apiUrl = "https://api.github.com/repos/$cleanRepo/releases/latest"
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "SplashControll-Android/${AppConfig.versionName}")
            }

            val code = connection.responseCode
            if (code == 404) {
                return@withContext UpdateCheckResult.UpToDate
            }
            if (code == 403 || code == 429) {
                return@withContext UpdateCheckResult.Error(
                    "Limite temporário de pedidos do GitHub atingido. Tenta novamente mais tarde."
                )
            }
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error(
                    "Não foi possível verificar atualizações (HTTP $code)."
                )
            }

            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val release = parseReleaseResponse(body)
                ?: return@withContext UpdateCheckResult.UpToDate

            if (isNewerVersion(release.versionName, currentVersion)) {
                UpdateCheckResult.UpdateAvailable(release)
            } else {
                UpdateCheckResult.UpToDate
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(
                "Sem ligação para verificar atualizações. Verifica a internet e tenta novamente."
            )
        } finally {
            connection?.disconnect()
        }
    }

    private fun parseReleaseResponse(jsonText: String): AppReleaseInfo? {
        val obj = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
        if (obj.optBoolean("draft", false) || obj.optBoolean("prerelease", false)) return null

        val tagName = obj.optString("tag_name", "").trim()
        if (tagName.isEmpty()) return null

        val assetsArray = obj.optJSONArray("assets") ?: JSONArray()
        val assets = buildList {
            for (i in 0 until assetsArray.length()) {
                val assetObj = assetsArray.optJSONObject(i) ?: continue
                add(
                    GithubReleaseAsset(
                        name = assetObj.optString("name", ""),
                        downloadUrl = assetObj.optString("browser_download_url", ""),
                        sizeBytes = assetObj.optLong("size", 0L)
                    )
                )
            }
        }

        val apkAsset = selectBestApkAsset(assets) ?: return null
        return AppReleaseInfo(
            tagName = tagName,
            versionName = normalizeVersionName(tagName),
            releaseNotes = obj.optString("body", "").trim(),
            apkUrl = apkAsset.downloadUrl,
            apkSizeBytes = apkAsset.sizeBytes,
            apkName = apkAsset.name
        )
    }

    suspend fun downloadApk(
        context: Context,
        release: AppReleaseInfo,
        onProgress: (Float?) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!isAllowedApkDownloadUrl(release.apkUrl)) {
            return@withContext Result.failure(IllegalArgumentException("Endereço de transferência inválido."))
        }

        val updatesDir = File(context.cacheDir, UPDATES_DIR_NAME).apply { mkdirs() }
        updatesDir.listFiles()?.forEach { it.delete() }

        val safeVersion = release.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val partFile = File(updatesDir, "splashcontroll-$safeVersion.apk.part")
        val finalFile = File(updatesDir, "splashcontroll-$safeVersion.apk")

        var connection: HttpURLConnection? = null
        try {
            connection = openFollowingRedirects(release.apkUrl)
            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException("Falha ao transferir atualização (HTTP $code)."))
            }

            val totalBytes = connection.contentLengthLong.takeIf { it > 0 } ?: release.apkSizeBytes
            var downloadedBytes = 0L
            val buffer = ByteArray(8 * 1024)
            var lastReportedPercent = -1

            connection.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        if (totalBytes > 0) {
                            val progress = (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            val percent = (progress * 100).toInt()
                            if (percent != lastReportedPercent) {
                                lastReportedPercent = percent
                                withContext(Dispatchers.Main) { onProgress(progress) }
                            }
                        } else if (lastReportedPercent == -1) {
                            lastReportedPercent = 0
                            withContext(Dispatchers.Main) { onProgress(null) }
                        }
                    }
                    output.flush()
                }
            }

            if (downloadedBytes < 1024 || !isValidZipHeader(partFile)) {
                partFile.delete()
                return@withContext Result.failure(IllegalStateException("O ficheiro transferido não é um APK válido."))
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            withContext(Dispatchers.Main) { onProgress(1f) }
            Result.success(finalFile)
        } catch (e: Exception) {
            partFile.delete()
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    private fun openFollowingRedirects(startUrl: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = DOWNLOAD_READ_TIMEOUT_MS
                setRequestProperty("User-Agent", "SplashControll-Android/${AppConfig.versionName}")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank() || !isAllowedApkDownloadUrl(location)) {
                    throw IllegalStateException("Redirecionamento inválido ao transferir o APK.")
                }
                currentUrl = location
            } else {
                return conn
            }
        }
        throw IllegalStateException("Demasiados redirecionamentos ao transferir o APK.")
    }

    private fun isValidZipHeader(file: File): Boolean {
        val header = ByteArray(2)
        val read = file.inputStream().use { it.read(header) }
        return read == 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun createInstallPermissionIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        )
    }

    suspend fun installApkWithPackageInstaller(context: Context, apkFile: File): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appCtx = context.applicationContext
                val packageInstaller = appCtx.packageManager.packageInstaller

                // Clean up stale open sessions created by our app
                runCatching {
                    packageInstaller.mySessions.forEach { info ->
                        runCatching { packageInstaller.abandonSession(info.sessionId) }
                    }
                }

                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setAppPackageName(appCtx.packageName)
                    setSize(apkFile.length())
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        setInstallReason(PackageManager.INSTALL_REASON_USER)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                    }
                }

                val sessionId = packageInstaller.createSession(params)
                val session = packageInstaller.openSession(sessionId)
                try {
                    apkFile.inputStream().use { input ->
                        session.openWrite("splashcontroll_update.apk", 0L, apkFile.length()).use { output ->
                            input.copyTo(output, bufferSize = 32 * 1024)
                            session.fsync(output)
                        }
                    }

                    val callbackIntent = Intent(appCtx, AppUpdateInstallReceiver::class.java).apply {
                        action = AppUpdateInstallReceiver.ACTION_INSTALL_RESULT
                    }
                    val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                    } else {
                        PendingIntent.FLAG_UPDATE_CURRENT
                    }
                    val pendingIntent = PendingIntent.getBroadcast(appCtx, sessionId, callbackIntent, flags)
                    session.commit(pendingIntent.intentSender)
                } catch (t: Throwable) {
                    runCatching { session.abandon() }
                    throw t
                } finally {
                    runCatching { session.close() }
                }
            }
        }

    fun launchApkInstall(context: Context, apkFile: File): Result<Unit> {
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun cleanupCachedUpdates(context: Context) {
        runCatching {
            val updatesDir = File(context.cacheDir, UPDATES_DIR_NAME)
            if (updatesDir.exists()) {
                updatesDir.listFiles()?.forEach { it.delete() }
            }
        }
    }
}

