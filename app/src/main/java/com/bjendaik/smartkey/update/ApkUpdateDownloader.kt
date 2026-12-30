package com.bjendaik.smartkey.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Downloads release APKs into app cache, validates SHA-256 checksum & APK signing certificate
 * against the currently installed package, and launches the standard Android user-confirmed installer.
 * NEVER performs silent background installs.
 */
object ApkIntegrityVerifier {
    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun parseSha256FromChecksumFile(content: String): String? {
        val token = content.trim().split(Regex("\\s+")).firstOrNull()?.lowercase() ?: return null
        return if (token.matches(Regex("^[0-9a-f]{64}$"))) token else null
    }
}

class ApkUpdateDownloader(private val context: Context) {

    suspend fun downloadAndVerify(
        release: ReleaseInfo,
        onState: (DownloadState) -> Unit
    ): DownloadState = withContext(Dispatchers.IO) {
        val apkUrl = release.apkDownloadUrl
            ?: return@withContext DownloadState.Failed("Bản phát hành chưa đính kèm file APK.")
        if (!apkUrl.startsWith("https://")) {
            return@withContext DownloadState.Failed("Từ chối tải APK qua kết nối không mã hóa.")
        }

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val safeName = (release.apkFileName ?: "MySmartkey-${release.versionName}.apk")
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
        val targetFile = File(updatesDir, safeName)

        try {
            onState(DownloadState.Downloading(0))
            val conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
            }
            if (conn.responseCode !in 200..299) {
                return@withContext DownloadState.Failed("Tải APK thất bại (HTTP ${conn.responseCode})")
            }
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                targetFile.outputStream().use { output ->
                    val buf = ByteArray(8192)
                    var downloaded = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        downloaded += read
                        if (total > 0) {
                            onState(DownloadState.Downloading(((downloaded * 100) / total).toInt().coerceIn(0, 100)))
                        }
                    }
                }
            }
            conn.disconnect()

            onState(DownloadState.Verifying("Đang kiểm tra checksum SHA-256 và chữ ký APK..."))
            var shaVerified = false
            val shaUrl = release.expectedSha256
            if (!shaUrl.isNullOrBlank() && shaUrl.startsWith("https://")) {
                val expectedText = runCatching { URL(shaUrl).readText() }.getOrNull()
                val expectedHash = expectedText?.let { ApkIntegrityVerifier.parseSha256FromChecksumFile(it) }
                if (expectedHash != null) {
                    val actualHash = ApkIntegrityVerifier.sha256Hex(targetFile)
                    if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                        targetFile.delete()
                        return@withContext DownloadState.Failed("Checksum SHA-256 không khớp! Đã xóa file tải về.")
                    }
                    shaVerified = true
                }
            }

            val signatureMatched = verifySigningCertMatchesInstalled(targetFile)
            val ready = DownloadState.ReadyToInstall(
                apkPath = targetFile.absolutePath,
                sha256Verified = shaVerified,
                signatureMatched = signatureMatched
            )
            onState(ready)
            ready
        } catch (e: Exception) {
            targetFile.delete()
            val fail = DownloadState.Failed("Lỗi tải/kiểm tra APK: ${e.message}")
            onState(fail)
            fail
        }
    }

    fun launchSystemInstaller(apkPath: String): Boolean {
        val file = File(apkPath)
        if (!file.exists()) return false
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    @Suppress("DEPRECATION")
    private fun verifySigningCertMatchesInstalled(apkFile: File): Boolean {
        return runCatching {
            val pm = context.packageManager
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            }
            val currentInfo = pm.getPackageInfo(context.packageName, flags)
            val archiveInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags) ?: return false

            val currentSigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                currentInfo.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet().orEmpty()
            } else {
                currentInfo.signatures?.map { it.toCharsString() }?.toSet().orEmpty()
            }
            val archiveSigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                archiveInfo.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet().orEmpty()
            } else {
                archiveInfo.signatures?.map { it.toCharsString() }?.toSet().orEmpty()
            }
            currentSigs.isNotEmpty() && currentSigs == archiveSigs
        }.getOrDefault(false)
    }
}
