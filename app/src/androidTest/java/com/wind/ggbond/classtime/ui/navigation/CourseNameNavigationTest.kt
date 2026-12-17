package com.wind.ggbond.classtime.ui.navigation

import androidx.activity.compose.setContent
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.wind.ggbond.classtime.MainActivity
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CourseNameNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private lateinit var navController: NavHostController

    @Test
    fun navigationComposeDecodesCourseNameArgumentsExactlyOnce() {
        val names = listOf("C++", "线性代数 空间", "百分比 50%", "统计&概率", "数据/结构", "字面 %2B")

        compose.runOnUiThread {
            compose.activity.setContent {
                navController = rememberNavController()
                NavHost(navController = navController, startDestination = "course-name-route-test") {
                    composable("course-name-route-test") { Text("route-test-ready") }
                    composable(
                        route = Screen.CourseEdit.route,
                        arguments = listOf(
                            navArgument("courseId") {
                                type = NavType.LongType
                                defaultValue = 0L
                            },
                            navArgument("dayOfWeek") {
                                type = NavType.IntType
                                defaultValue = 0
                            },
                            navArgument("startSection") {
                                type = NavType.IntType
                                defaultValue = 0
                            },
                            navArgument("sectionCount") {
                                type = NavType.IntType
                                defaultValue = 0
                            },
                            navArgument("weekNumber") {
                                type = NavType.IntType
                                defaultValue = 0
                            },
                            navArgument("courseName") {
                                type = NavType.StringType
                                defaultValue = ""
                                nullable = true
                            },
                        ),
                    ) { entry ->
                        Text("edit:${entry.arguments?.getString("courseName").orEmpty()}")
                    }
                    composable(
                        route = Screen.CourseColorPicker.route,
                        arguments = listOf(navArgument("courseName") { type = NavType.StringType }),
                    ) { entry ->
                        Text("color:${entry.arguments?.getString("courseName").orEmpty()}")
                    }
                }
            }
        }
        compose.onNodeWithText("route-test-ready").assertIsDisplayed()

        names.forEach { name ->
            compose.runOnUiThread { navController.navigate(Screen.CourseEdit.createRoute(courseName = name)) }
            compose.onNodeWithText("edit:$name").assertIsDisplayed()
            compose.runOnUiThread { assertTrue(navController.popBackStack()) }

            compose.runOnUiThread { navController.navigate(Screen.CourseColorPicker.createRoute(name)) }
            compose.onNodeWithText("color:$name").assertIsDisplayed()
            compose.runOnUiThread { assertTrue(navController.popBackStack()) }
        }
    }
}
