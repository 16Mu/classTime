package com.wind.ggbond.classtime.ui.navigation

import androidx.activity.compose.setContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.wind.ggbond.classtime.MainActivity
import com.wind.ggbond.classtime.ui.theme.CourseScheduleTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CourseCardStyleEntryNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @OptIn(ExperimentalSharedTransitionApi::class)
    @Test
    fun profileOpensAppearanceDirectlyAndSectionSettingsOnlyManagesSchedule() {
        lateinit var navController: NavHostController
        // 从生产“我的”路由开始，避免依赖底导航的选中状态和首次引导。
        compose.runOnUiThread {
            compose.activity.setContent {
                navController = rememberNavController()
                CourseScheduleTheme(darkTheme = false) {
                    SharedTransitionLayout {
                        NavGraph(
                            navController = navController,
                            sharedTransitionScope = this,
                            startDestination = BottomNavItem.Profile.route,
                        )
                    }
                }
            }
        }

        compose.onNodeWithText("课表设置").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(Screen.SectionCountConfig.route, navController.currentDestination?.route)
        }
        compose.onNodeWithText("上午节次").assertIsDisplayed().performClick()
        compose.onNodeWithText("设置上午节次数").assertIsDisplayed()
        compose.onNodeWithText("取消").performClick()

        compose.onNodeWithText("课表外观").assertDoesNotExist()
        compose.onNodeWithText("下午节次").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("设置下午节次数").assertIsDisplayed()
        compose.onNodeWithText("取消").performClick()
         compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithText("课表外观").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(Screen.CourseCardStyle.route, navController.currentDestination?.route)
            assertEquals(BottomNavItem.Profile.route, navController.previousBackStackEntry?.destination?.route)
        }
        compose.onNodeWithContentDescription("返回").performClick()
        compose.runOnIdle { assertEquals(BottomNavItem.Profile.route, navController.currentDestination?.route) }
    }
}
