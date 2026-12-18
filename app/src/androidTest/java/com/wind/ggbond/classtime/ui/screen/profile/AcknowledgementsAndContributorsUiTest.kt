package com.wind.ggbond.classtime.ui.screen.profile

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.wind.ggbond.classtime.service.contributors.AcknowledgementCatalog
import com.wind.ggbond.classtime.service.contributors.RepoContributor
import com.wind.ggbond.classtime.ui.navigation.Screen
import com.wind.ggbond.classtime.ui.screen.scheduleimport.SchoolDirectoryRow
import com.wind.ggbond.classtime.ui.theme.CourseScheduleTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AcknowledgementsAndContributorsUiTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun schoolDirectoryRowDisplaysContributorBelowSchoolName() {
        compose.setContent {
            CourseScheduleTheme {
                SchoolDirectoryRow(
                    name = "重庆大学",
                    contributor = "茵符草",
                    showIndex = true,
                    letter = "C",
                    endsSection = false,
                    onClick = {}
                )
            }
        }
        compose.onNodeWithText("重庆大学").assertIsDisplayed()
        compose.onNodeWithText("贡献者：茵符草").assertIsDisplayed()
    }

    @Test
    fun acknowledgementsScreenNavigatesToSelectedRepository() {
        var openedRepoId: String? = null
        compose.setContent {
            CourseScheduleTheme {
                val nav = rememberNavController()
                NavHost(navController = nav, startDestination = Screen.Acknowledgements.route) {
                    composable(Screen.Acknowledgements.route) {
                        AcknowledgementsScreen(nav)
                    }
                    composable(Screen.RepoContributors.route) { entry ->
                        openedRepoId = entry.arguments?.getString("repoId")
                        val repo = AcknowledgementCatalog.findById(openedRepoId.orEmpty())!!
                        RepoContributorsContent(
                            repo = repo,
                            uiState = RepoContributorsViewModel.UiState.Ready(
                                contributors = listOf(
                                    RepoContributor("XingHeYuZhuan", "", "https://github.com/XingHeYuZhuan", 136),
                                    RepoContributor("HaoZai000", "", "https://github.com/HaoZai000", 44),
                                    RepoContributor("dezige131", "", "https://github.com/dezige131", 15),
                                    RepoContributor("xiaomanjun233", "", "https://github.com/xiaomanjun233", 14)
                                ),
                                source = "GitHub",
                                fromCache = false
                            ),
                            onBack = nav::navigateUp,
                            onRefresh = {},
                            onOpenRepo = {},
                            onContributorClick = {}
                        )
                    }
                }
            }
        }

        compose.onNodeWithText("开源致谢").assertIsDisplayed()
        compose.onNodeWithText("拾光课表适配仓库").assertIsDisplayed()
        compose.onNodeWithText("拾光课表适配仓库").performClick()

        compose.waitForIdle()
        assertEquals("shiguang_warehouse", openedRepoId)
        compose.onNodeWithText("共 4 位贡献者").assertIsDisplayed()
        compose.onNodeWithText("XingHeYuZhuan").assertIsDisplayed()
        compose.onNodeWithText("HaoZai000").assertIsDisplayed()
        compose.onNodeWithText("dezige131").assertIsDisplayed()
        compose.onNodeWithText("xiaomanjun233").assertIsDisplayed()
    }
}
