package com.wind.ggbond.classtime.util

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Base64

class GiteeFileLoaderTest {
    @Test
    fun mimeBase64WithLineBreaksDecodesUtf8() {
        val raw = "{\"title\":\"时课有新版本了\"}"
        val encoded = Base64.getEncoder().encodeToString(raw.toByteArray(Charsets.UTF_8))
        val wrapped = encoded.chunked(60).joinToString("\n")
        assertEquals(raw, GiteeFileLoader.decodeBase64Text(wrapped))
    }
}
