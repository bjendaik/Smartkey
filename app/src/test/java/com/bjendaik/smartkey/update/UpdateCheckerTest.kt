package com.bjendaik.smartkey.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UpdateCheckerTest {

    @Test
    fun `semver orders alpha beta and stable correctly`() {
        val alpha1 = SemanticVersion.parse("v0.1.0-alpha.1")!!
        val alpha2 = SemanticVersion.parse("v0.1.0-alpha.2")!!
        val beta1 = SemanticVersion.parse("v0.1.0-beta.1")!!
        val stable = SemanticVersion.parse("v0.1.0")!!

        assertTrue(alpha1 < alpha2)
        assertTrue(alpha2 < beta1)
        assertTrue(beta1 < stable)
    }

    @Test
    fun `stable channel skips prereleases while beta channel selects newest`() {
        val json = """
            [
              {
                "tag_name": "v0.2.0-beta.1",
                "name": "Beta 0.2.0",
                "body": "Thử nghiệm",
                "draft": false,
                "prerelease": true,
                "html_url": "https://github.com/bjendaik/Smartkey/releases/tag/v0.2.0-beta.1",
                "published_at": "2026-12-30T10:00:00Z",
                "assets": [
                  {"name": "MySmartkey-v0.2.0-beta.1.apk", "browser_download_url": "https://example.com/app.apk"},
                  {"name": "MySmartkey-v0.2.0-beta.1.apk.sha256", "browser_download_url": "https://example.com/app.apk.sha256"}
                ]
              },
              {
                "tag_name": "v0.1.0",
                "name": "Stable 0.1.0",
                "body": "Ổn định",
                "draft": false,
                "prerelease": false,
                "html_url": "https://github.com/bjendaik/Smartkey/releases/tag/v0.1.0",
                "published_at": "2026-12-20T10:00:00Z",
                "assets": []
              }
            ]
        """.trimIndent()

        val checker = GitHubUpdateChecker("https://api.github.com/repos/bjendaik/Smartkey/releases")

        val stableResult = checker.parseAndSelect(json, "0.1.0-alpha.1", UpdateChannel.STABLE)
        assertTrue(stableResult is UpdateCheckResult.UpdateAvailable)
        assertEquals("v0.1.0", (stableResult as UpdateCheckResult.UpdateAvailable).release.tagName)

        val betaResult = checker.parseAndSelect(json, "0.1.0-alpha.1", UpdateChannel.BETA)
        assertTrue(betaResult is UpdateCheckResult.UpdateAvailable)
        val betaRelease = (betaResult as UpdateCheckResult.UpdateAvailable).release
        assertEquals("v0.2.0-beta.1", betaRelease.tagName)
        assertNotNull(betaRelease.apkDownloadUrl)
        assertNotNull(betaRelease.expectedSha256)
    }

    @Test
    fun `checksum parser and sha256 verifier work correctly`() {
        val temp = File.createTempFile("smartkey-test", ".bin")
        temp.writeText("my-smartkey")
        val hash = ApkIntegrityVerifier.sha256Hex(temp)
        temp.delete()

        assertEquals(64, hash.length)
        assertEquals(hash, ApkIntegrityVerifier.parseSha256FromChecksumFile("$hash  MySmartkey.apk\n"))
        assertNull(ApkIntegrityVerifier.parseSha256FromChecksumFile("not-a-valid-hash"))
    }
}
