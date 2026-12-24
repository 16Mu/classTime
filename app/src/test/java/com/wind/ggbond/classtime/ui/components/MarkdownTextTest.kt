package com.wind.ggbond.classtime.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownTextTest {
    @Test
    fun markdownSupportsBoldHeadingListAndLink() {
        val md = "# 标题\n- **重点**修复\n详情见 [发布页](https://gitee.com/ggbondpy/classTime)"
        val annotated = buildMarkdownAnnotatedString(md, Color(0xFF0066CC))
        val plain = annotated.text
        assertTrue(plain.contains("标题"))
        assertTrue(plain.contains("• 重点修复"))
        assertTrue(plain.contains("详情见 发布页"))
        assertTrue(!plain.contains("**"))
        val links = annotated.getLinkAnnotations(0, plain.length)
        assertTrue(links.any { (it.item as? LinkAnnotation.Url)?.url == "https://gitee.com/ggbondpy/classTime" })
    }
}
