package com.bjendaik.smartkey.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

class GitHubUpdateChecker(
    private val releasesApiUrl: String
) {
    suspend fun checkForUpdates(
        currentVersionName: String,
        channel: UpdateChannel
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(releasesApiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "MySmartkey-Android")
            }
            val code = conn.responseCode
            if (code == 404) {
                return@withContext UpdateCheckResult.UpToDate(currentVersionName, channel)
            }
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error("GitHub API trả về mã lỗi HTTP $code")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            parseAndSelect(body, currentVersionName, channel)
        } catch (e: Exception) {
            UpdateCheckResult.Error("Không kiểm tra được cập nhật: ${e.message ?: "lỗi mạng"}")
        }
    }

    internal fun parseAndSelect(
        jsonArrayString: String,
        currentVersionName: String,
        channel: UpdateChannel
    ): UpdateCheckResult {
        val currentSemVer = SemanticVersion.parse(currentVersionName)
            ?: return UpdateCheckResult.Error("Phiên bản hiện tại không hợp lệ: $currentVersionName")

        val array = JSONArray(jsonArrayString)
        val candidates = mutableListOf<Pair<SemanticVersion, ReleaseInfo>>()

        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            if (obj.optBoolean("draft", false)) continue
            val isPrerelease = obj.optBoolean("prerelease", false)
            if (channel == UpdateChannel.STABLE && isPrerelease) continue

            val tagName = obj.optString("tag_name")
            val semVer = SemanticVersion.parse(tagName) ?: continue

            val assets = obj.optJSONArray("assets")
            var apkUrl: String? = null
            var apkName: String? = null
            var shaUrl: String? = null
            if (assets != null) {
                for (j in 0 until assets.length()) {
                    val asset = assets.getJSONObject(j)
                    val name = asset.optString("name")
                    val url = asset.optString("browser_download_url")
                    when {
                        name.endsWith(".apk", ignoreCase = true) && apkUrl == null -> {
                            apkUrl = url
                            apkName = name
                        }
                        name.endsWith(".sha256", ignoreCase = true) && shaUrl == null -> {
                            shaUrl = url
                        }
                    }
                }
            }

            candidates.add(
                semVer to ReleaseInfo(
                    tagName = tagName,
                    versionName = tagName.removePrefix("v"),
                    title = obj.optString("name").ifBlank { tagName },
                    changelog = obj.optString("body").ifBlank { "Không có mô tả thay đổi." },
                    isPrerelease = isPrerelease,
                    apkDownloadUrl = apkUrl,
                    apkFileName = apkName,
                    expectedSha256 = shaUrl,
                    htmlUrl = obj.optString("html_url"),
                    publishedAt = obj.optString("published_at")
                )
            )
        }

        val latest = candidates.maxByOrNull { it.first }
            ?: return UpdateCheckResult.UpToDate(currentVersionName, channel)

        return if (latest.first > currentSemVer) {
            UpdateCheckResult.UpdateAvailable(latest.second, currentVersionName)
        } else {
            UpdateCheckResult.UpToDate(currentVersionName, channel)
        }
    }
}
