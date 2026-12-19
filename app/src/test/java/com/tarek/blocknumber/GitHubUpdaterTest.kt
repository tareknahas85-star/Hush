package com.tarek.blocknumber

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdaterTest {

    @Test
    fun compareSemVer_handlesMultiPartVersions() {
        assertTrue(GitHubUpdater.compareSemVer("3.1.0", "3.0.0") > 0)
        assertTrue(GitHubUpdater.compareSemVer("v3.0.1", "3.0.0") > 0)
        assertTrue(GitHubUpdater.compareSemVer("3.0.0", "3.0.0") == 0)
        assertTrue(GitHubUpdater.compareSemVer("2.9.9", "3.0.0") < 0)
    }

    @Test
    fun buildAndSelectBestRelease_extractsVersionAndBuildAndPrefersNewest() {
        val r1 = GitHubUpdater.buildReleaseInfo(
            tag = "latest",
            title = "Hush v3.1.0 (latest build)",
            body = "Hush v3.1.0 (build 5) — Direct updater",
            apkUrl = "https://example.com/hush-3.1.0.apk",
            apkSize = 13_500_000L,
            publishedAt = "2026-12-20T10:00:00Z"
        )
        val rOld = GitHubUpdater.buildReleaseInfo(
            tag = "v2.0.0",
            title = "Hush v2.0.0",
            body = "Old build",
            apkUrl = "https://example.com/hush-2.0.0.apk",
            apkSize = 12_000_000L,
            publishedAt = "2026-11-01T10:00:00Z"
        )

        val best = GitHubUpdater.selectBestRelease(listOf(rOld, r1))
        assertNotNull(best)
        assertEquals("latest", best!!.tagName)
        assertEquals("3.1.0", best.versionName)
        assertEquals(5L, best.versionCode)
        assertTrue(GitHubUpdater.isNewer(best, "3.0.0", 4L, 0L))
        assertFalse(GitHubUpdater.isNewer(best, "3.1.0", 5L, 0L))
    }

    @Test
    fun isNewer_handlesRollingLatestWithoutVersionMetadata() {
        val rolling = ReleaseInfo(
            tagName = "latest",
            versionName = "",
            versionCode = 0L,
            notes = "Debug build",
            apkUrl = "https://example.com/latest.apk",
            apkSizeBytes = 12_000_000L,
            publishedAtMs = 1_700_000_000_000L
        )
        assertTrue(GitHubUpdater.isNewer(rolling, "3.0.0", 4L, 1_699_900_000_000L))
        assertFalse(GitHubUpdater.isNewer(rolling, "3.0.0", 4L, 1_700_000_000_000L))
    }
}
