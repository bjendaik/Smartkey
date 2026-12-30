package com.bjendaik.smartkey.update

enum class UpdateChannel(val displayName: String) {
    STABLE("Ổn định (Stable)"),
    BETA("Thử nghiệm (Beta / Alpha)")
}

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val changelog: String,
    val isPrerelease: Boolean,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val expectedSha256: String?,
    val htmlUrl: String,
    val publishedAt: String
)

sealed class UpdateCheckResult {
    data object Idle : UpdateCheckResult()
    data object Checking : UpdateCheckResult()
    data class UpToDate(val currentVersion: String, val channel: UpdateChannel) : UpdateCheckResult()
    data class UpdateAvailable(val release: ReleaseInfo, val currentVersion: String) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

sealed class DownloadState {
    data object Idle : DownloadState()
    data class Downloading(val percent: Int) : DownloadState()
    data class Verifying(val message: String) : DownloadState()
    data class ReadyToInstall(val apkPath: String, val sha256Verified: Boolean, val signatureMatched: Boolean) : DownloadState()
    data class Failed(val reason: String) : DownloadState()
}
