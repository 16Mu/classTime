package com.wind.ggbond.classtime.service.contributors

import com.wind.ggbond.classtime.service.shiguang.SchoolAdapter
import com.wind.ggbond.classtime.service.shiguang.WarehouseSchool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RepoContributorsParserTest {

    @Test
    fun `parseGitHubRestJson filters bots and normalizes avatar size`() {
        val json = """
            [
              {
                "login": "XingHeYuZhuan",
                "type": "User",
                "avatar_url": "https://avatars.githubusercontent.com/u/93032435?v=4",
                "html_url": "https://github.com/XingHeYuZhuan",
                "contributions": 136
              },
              {
                "login": "dependabot[bot]",
                "type": "Bot",
                "avatar_url": "https://avatars.githubusercontent.com/in/29110?v=4",
                "html_url": "https://github.com/apps/dependabot",
                "contributions": 20
              }
            ]
        """.trimIndent()

        val result = RepoContributorsRepository.parseGitHubRestJson(json)
        assertEquals(1, result.size)
        assertEquals("XingHeYuZhuan", result[0].name)
        assertEquals("https://avatars.githubusercontent.com/u/93032435?v=4&s=120", result[0].avatarUrl)
        assertEquals("https://github.com/XingHeYuZhuan", result[0].profileUrl)
        assertEquals(136, result[0].contributions)
    }

    @Test
    fun `parseGitHubGraphJson sorts descending by total contributions`() {
        val json = """
            [
              {
                "total": 11,
                "author": {
                  "login": "Xuan-Xuann",
                  "avatar": "https://avatars.githubusercontent.com/u/98678327?s=60&v=4",
                  "path": "/Xuan-Xuann"
                }
              },
              {
                "total": 136,
                "author": {
                  "login": "XingHeYuZhuan",
                  "avatar": "https://avatars.githubusercontent.com/u/93032435?s=60&v=4",
                  "path": "/XingHeYuZhuan"
                }
              }
            ]
        """.trimIndent()

        val result = RepoContributorsRepository.parseGitHubGraphJson(json)
        assertEquals(2, result.size)
        assertEquals("XingHeYuZhuan", result[0].name)
        assertEquals("https://avatars.githubusercontent.com/u/93032435?v=4&s=120", result[0].avatarUrl)
        assertEquals("https://github.com/XingHeYuZhuan", result[0].profileUrl)
        assertEquals("Xuan-Xuann", result[1].name)
    }

    @Test
    fun `parseGitCodeJson maps github-like names and keeps localized display names`() {
        val json = """
            [
              {"name": "星河欲转", "contributions": 945},
              {"name": "Haooz", "contributions": 38}
            ]
        """.trimIndent()

        val result = RepoContributorsRepository.parseGitCodeJson(json)
        assertEquals(2, result.size)
        assertEquals("星河欲转", result[0].name)
        assertEquals("", result[0].avatarUrl)
        assertEquals("Haooz", result[1].name)
        assertEquals("https://avatars.githubusercontent.com/Haooz?s=120", result[1].avatarUrl)
    }

    @Test
    fun `deduplicate merges case-insensitive names and keeps highest contribution count`() {
        val merged = RepoContributorsRepository.deduplicate(
            listOf(
                RepoContributor("Haooz", "", "", 5),
                RepoContributor("haooz", "https://avatars.githubusercontent.com/Haooz?s=120", "https://github.com/Haooz", 38)
            )
        )
        assertEquals(1, merged.size)
        assertEquals("https://avatars.githubusercontent.com/Haooz?s=120", merged[0].avatarUrl)
        assertEquals(38, merged[0].contributions)
    }

    @Test
    fun `warehouseSchool contributorSummary deduplicates maintainers and ignores blanks`() {
        val school = WarehouseSchool(
            id = "HENU",
            name = "河南师范大学",
            initial = "H",
            adapters = listOf(
                SchoolAdapter("a1", "适配1", 2, "resources/HENU/a.js", "https://example.edu/1", "", " 星河欲转 "),
                SchoolAdapter("a2", "适配2", 2, "resources/HENU/b.js", "https://example.edu/2", "", "星河欲转"),
                SchoolAdapter("a3", "适配3", 3, "resources/HENU/c.js", "https://example.edu/3", "", "一颗"),
                SchoolAdapter("a4", "适配4", 2, "resources/HENU/d.js", "https://example.edu/4", "", "  ")
            )
        )
        assertEquals("星河欲转、一颗", school.contributorSummary())
    }

    @Test
    fun `acknowledgement catalog exposes unique ids and includes shiguang warehouse`() {
        val ids = AcknowledgementCatalog.repositories.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        val shiguang = AcknowledgementCatalog.findById("shiguang_warehouse")
        assertNotNull(shiguang)
        assertEquals("ShiGuangSchedule/shiguang_warehouse", shiguang!!.repoFullName)
        assertTrue(shiguang.communityNotice!!.contains("MIT"))
    }
}
