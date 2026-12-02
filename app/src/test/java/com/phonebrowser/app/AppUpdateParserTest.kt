package com.phonebrowser.app

import com.phonebrowser.app.update.AppUpdateParser
import com.phonebrowser.app.update.ChangelogCategory
import com.phonebrowser.app.update.abbreviateSha256
import com.phonebrowser.app.update.formatUpdateBytes
import com.phonebrowser.app.update.formatUpdateEta
import com.phonebrowser.app.update.formatUpdateSpeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateParserTest {

    @Test
    fun semVerComparison_handlesStableAndPreReleasesProperly() {
        assertTrue(AppUpdateParser.isRemoteNewer("1.0.0", "v1.0.1"))
        assertTrue(AppUpdateParser.isRemoteNewer("1.0.0", "v1.1.0"))
        assertTrue(AppUpdateParser.isRemoteNewer("1.1.0-beta.2", "v1.1.0-beta.10"))
        assertTrue(AppUpdateParser.isRemoteNewer("1.1.0-rc.1", "v1.1.0"))
        assertTrue(AppUpdateParser.isRemoteNewer("1.0.0", "v1.1.0-beta.1"))

        assertFalse(AppUpdateParser.isRemoteNewer("1.1.0", "v1.1.0"))
        assertFalse(AppUpdateParser.isRemoteNewer("1.1.0", "v1.1.0-rc.2"))
        assertFalse(AppUpdateParser.isRemoteNewer("1.2.0", "v1.1.9"))
        assertFalse(AppUpdateParser.isRemoteNewer("1.0.0", "not-a-version"))
    }

    @Test
    fun parseSingleReleaseJson_extractsApkSha256AndGroupedChangelog() {
        val sampleJson = """
            {
              "tag_name": "v1.1.0",
              "name": "PhoneBrowser v1.1.0",
              "draft": false,
              "prerelease": false,
              "published_at": "2026-12-03T08:15:00Z",
              "html_url": "https://github.com/drhhhao/phonebrowser/releases/tag/v1.1.0",
              "body": "### Added\n- **应用自动更新**：启动静默检测新版本，支持应用内阅读更新说明\n- 支持 `SHA-256` 安装包完整性校验\n\n### Changed\n- 缩短弱网环境下动态 IP 提取超时\n\n### Fixed\n- 修复热切换环境槽位时偶发残留旧代理端口问题\n\n---\n\n### Release Artifacts\n\n| Field | Value |\n| :--- | :--- |\n| APK | `PhoneBrowser-v1.1.0-arm64-v8a.apk` (196.60 MB) |\n| SHA-256 | `8f3a9d1c2e4b70112233445566778899aabbccddeeff001122334455e47b91c4` |",
              "assets": [
                {
                  "name": "PhoneBrowser-v1.1.0-armeabi-v7a.apk",
                  "size": 180000000,
                  "browser_download_url": "https://github.com/drhhhao/phonebrowser/releases/download/v1.1.0/PhoneBrowser-v1.1.0-armeabi-v7a.apk"
                },
                {
                  "name": "PhoneBrowser-v1.1.0-arm64-v8a.apk",
                  "size": 206195393,
                  "browser_download_url": "https://github.com/drhhhao/phonebrowser/releases/download/v1.1.0/PhoneBrowser-v1.1.0-arm64-v8a.apk"
                },
                {
                  "name": "SHA256SUMS.txt",
                  "size": 98,
                  "browser_download_url": "https://github.com/drhhhao/phonebrowser/releases/download/v1.1.0/SHA256SUMS.txt"
                }
              ]
            }
        """.trimIndent()

        val info = AppUpdateParser.parseLatestReleaseFromSingleJson(sampleJson, preferredAbi = "arm64-v8a")
        assertNotNull(info)
        info!!

        assertEquals("v1.1.0", info.tagName)
        assertEquals("1.1.0", info.versionName)
        assertEquals("2026-12-03", info.publishedDate)
        assertFalse(info.isPreRelease)
        assertEquals("PhoneBrowser-v1.1.0-arm64-v8a.apk", info.apkName)
        assertEquals("arm64-v8a", info.abiLabel)
        assertEquals(206195393L, info.apkSizeBytes)
        assertTrue(info.canDownloadInApp)
        assertEquals(
            "https://github.com/drhhhao/phonebrowser/releases/download/v1.1.0/SHA256SUMS.txt",
            info.sha256SumsUrl
        )
        assertEquals(
            "8f3a9d1c2e4b70112233445566778899aabbccddeeff001122334455e47b91c4",
            info.inlineSha256
        )

        // Verify Release Artifacts metadata table is excluded from user-facing changelog
        assertEquals(3, info.changelogSections.size)
        assertEquals(ChangelogCategory.ADDED, info.changelogSections[0].category)
        assertEquals(2, info.changelogSections[0].items.size)
        assertEquals("应用自动更新：启动静默检测新版本，支持应用内阅读更新说明", info.changelogSections[0].items[0])
        assertEquals("支持 SHA-256 安装包完整性校验", info.changelogSections[0].items[1])

        assertEquals(ChangelogCategory.CHANGED, info.changelogSections[1].category)
        assertEquals(1, info.changelogSections[1].items.size)

        assertEquals(ChangelogCategory.FIXED, info.changelogSections[2].category)
        assertEquals(1, info.changelogSections[2].items.size)
        assertEquals(4, info.totalChangeCount)
    }

    @Test
    fun parseReleaseList_respectsDraftAndPreReleaseFilterAndPicksHighestSemVer() {
        val listJson = """
            [
              {
                "tag_name": "v1.3.0",
                "draft": true,
                "prerelease": false,
                "html_url": "https://github.com/drhhhao/phonebrowser/releases/tag/v1.3.0",
                "body": "Draft release",
                "assets": []
              },
              {
                "tag_name": "v1.2.0-beta.2",
                "draft": false,
                "prerelease": true,
                "html_url": "https://github.com/drhhhao/phonebrowser/releases/tag/v1.2.0-beta.2",
                "body": "### Added\n- Beta feature",
                "assets": []
              },
              {
                "tag_name": "v1.1.0",
                "draft": false,
                "prerelease": false,
                "html_url": "https://github.com/drhhhao/phonebrowser/releases/tag/v1.1.0",
                "body": "### Added\n- Stable feature",
                "assets": []
              },
              {
                "tag_name": "v1.2.0-beta.1",
                "draft": false,
                "prerelease": true,
                "html_url": "https://github.com/drhhhao/phonebrowser/releases/tag/v1.2.0-beta.1",
                "body": "Older beta",
                "assets": []
              }
            ]
        """.trimIndent()

        val stableOnly = AppUpdateParser.parseLatestReleaseFromListJson(listJson, includePreRelease = false)
        assertNotNull(stableOnly)
        assertEquals("v1.1.0", stableOnly!!.tagName)
        assertFalse(stableOnly.isPreRelease)

        val withPreRelease = AppUpdateParser.parseLatestReleaseFromListJson(listJson, includePreRelease = true)
        assertNotNull(withPreRelease)
        assertEquals("v1.2.0-beta.2", withPreRelease!!.tagName)
        assertTrue(withPreRelease.isPreRelease)
    }

    @Test
    fun parseSha256Sums_matchesExactFilenameOrSingleEntry() {
        val multi = """
            # generated by sha256sum
            aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa  PhoneBrowser-v1.1.0-armeabi-v7a.apk
            8f3a9d1c2e4b70112233445566778899aabbccddeeff001122334455e47b91c4 *PhoneBrowser-v1.1.0-arm64-v8a.apk
        """.trimIndent()

        assertEquals(
            "8f3a9d1c2e4b70112233445566778899aabbccddeeff001122334455e47b91c4",
            AppUpdateParser.parseSha256ForFile(multi, "PhoneBrowser-v1.1.0-arm64-v8a.apk")
        )
        assertNull(AppUpdateParser.parseSha256ForFile(multi, "nonexistent.apk"))

        val single = "111122223333444455556666777788889999aaaabbbbccccddddeeeeffff0000  any.apk"
        assertEquals(
            "111122223333444455556666777788889999aaaabbbbccccddddeeeeffff0000",
            AppUpdateParser.parseSha256ForFile(single, "different.apk")
        )
    }

    @Test
    fun parseAutoGeneratedGitHubNotes_cleansPrAuthorSuffixAndInfersCategory() {
        val autoNotes = """
            ### Release Artifacts
            | Field | Value |
            | :--- | :--- |
            | APK | `PhoneBrowser-v1.1.0-arm64-v8a.apk` |

            ## What's Changed
            * feat: add in-app update dialog by @drhhhao in https://github.com/drhhhao/phonebrowser/pull/1
            * fix: avoid crash on empty bookmarks by @drhhhao in https://github.com/drhhhao/phonebrowser/pull/2

            **Full Changelog**: https://github.com/drhhhao/phonebrowser/compare/v1.0.0...v1.1.0
        """.trimIndent()

        val sections = AppUpdateParser.parseChangelogSections(autoNotes)
        assertEquals(2, sections.size)
        assertEquals(ChangelogCategory.ADDED, sections[0].category)
        assertEquals("feat: add in-app update dialog", sections[0].items.single())
        assertEquals(ChangelogCategory.FIXED, sections[1].category)
        assertEquals("fix: avoid crash on empty bookmarks", sections[1].items.single())
    }

    @Test
    fun formattingHelpers_renderReadableSizeSpeedEtaAndDigest() {
        assertEquals("196.6 MB", formatUpdateBytes(206195393L))
        assertEquals("8.0 MB/s", formatUpdateSpeed(8L * 1024 * 1024))
        assertEquals("约 10s", formatUpdateEta(100L, 1100L, 100L))
        assertEquals(
            "8f3a9d1c…e47b91c4",
            abbreviateSha256("8f3a9d1c2e4b70112233445566778899aabbccddeeff001122334455e47b91c4")
        )
    }
}
