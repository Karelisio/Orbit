package io.karelisio.orbit.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateCheckerTest {
    private fun asset(name: String, size: Long = 12345678) =
        """{"name": "$name", "browser_download_url": "https://example.com/$name", "size": $size}"""

    private fun release(
        tag: String?,
        assets: List<String> = listOf(asset("notes.txt", 10), asset("orbit-release.apk")),
        body: String? = "## Notes"
    ) = """
        {
          "tag_name": ${tag?.let { "\"$it\"" } ?: "null"},
          "body": ${body?.let { "\"$it\"" } ?: "null"},
          "draft": false,
          "assets": [${assets.joinToString(",")}]
        }
    """.trimIndent()

    @Test
    fun newerReleaseWithApk() {
        assertEquals(
            UpdateInfo("v1.2.0", "## Notes", "https://example.com/orbit-release.apk", 12345678),
            parseLatestRelease(release("v1.2.0"), "1.1.0")
        )
    }

    @Test
    fun anyApkAssetIsAccepted() {
        assertEquals(
            "https://example.com/app-release.apk",
            parseLatestRelease(release("v1.2.0", assets = listOf(asset("notes.txt"), asset("app-release.apk"))), "1.1.0")?.apkUrl
        )
        assertEquals(
            "https://example.com/Orbit-2.0.APK",
            parseLatestRelease(release("v2.0.0", assets = listOf(asset("Orbit-2.0.APK"))), "1.1.0")?.apkUrl
        )
    }

    @Test
    fun orbitReleaseApkIsPreferred() {
        val assets = listOf(asset("app-debug.apk"), asset("orbit-release.apk", 42), asset("other.apk"))
        assertEquals(
            UpdateInfo("v1.2.0", "## Notes", "https://example.com/orbit-release.apk", 42),
            parseLatestRelease(release("v1.2.0", assets = assets), "1.1.0")
        )
    }

    @Test
    fun assetWithoutUrlIsSkipped() {
        val assets = listOf(
            """{"name": "orbit-release.apk", "browser_download_url": "", "size": 1}""",
            asset("app-release.apk")
        )
        assertEquals(
            "https://example.com/app-release.apk",
            parseLatestRelease(release("v1.2.0", assets = assets), "1.1.0")?.apkUrl
        )
    }

    @Test
    fun missingBodyBecomesEmptyChangelog() {
        assertEquals("", parseLatestRelease(release("v1.2.0", body = null), "1.1.0")?.changelog)
    }

    @Test
    fun sameOrOlderOrNoApkIsNull() {
        assertNull(parseLatestRelease(release("v1.1.0"), "1.1.0"))
        assertNull(parseLatestRelease(release("v1.0.9"), "1.1.0"))
        assertNull(parseLatestRelease(release("v1.2.0", assets = listOf(asset("notes.txt"), asset("orbit.aab"))), "1.1.0"))
        assertNull(parseLatestRelease(release("v1.2.0", assets = emptyList()), "1.1.0"))
        assertNull(parseLatestRelease(release(null), "1.1.0"))
    }
}
