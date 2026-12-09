package io.legado.app.data.entities

import io.legado.app.utils.GSON
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HttpTtsCookieJarTest {

    @Test
    fun `auxiliary fields survive import export and editing`() {
        val jsLib = "function sign(text) { return java.md5Encode(text) }"
        val imported = HttpTTS.fromJson(
            """{"name":"test","url":"https://example.com","jsLib":"$jsLib","enabledCookieJar":true}"""
        ).getOrThrow()
        val legacy = HttpTTS.fromJson(
            """{"name":"test","url":"https://example.com"}"""
        ).getOrThrow()
        val roundTrip = HttpTTS.fromJson(GSON.toJson(imported)).getOrThrow()

        assertEquals(jsLib, imported.jsLib)
        assertTrue(imported.enabledCookieJar == true)
        assertNull(legacy.jsLib)
        assertEquals(false, legacy.enabledCookieJar)
        assertEquals(jsLib, roundTrip.jsLib)
        assertTrue(roundTrip.enabledCookieJar == true)

        // 旧 HttpTtsEditDialog 表单拆除；在线 TTS 编辑收口导入弹窗 + CodeDialog JSON 通道。
        // jsLib / enabledCookieJar 字段实体往返已由上面断言覆盖；表单直编为待 Compose 面板承接项（缺口）。
        val source = appFile("src/main/java/io/legado/app/ui/association/ImportHttpTtsDialog.kt")
            .readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val layout = appFile("src/main/res/layout/dialog_http_tts_edit.xml").readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(source.contains("CodeDialog("))
        assertTrue(source.contains("GSON.toJson(item)"))
        assertTrue(source.contains("HttpTTS.fromJson(code)"))
        assertTrue(layout.contains("android:id=\"@+id/tv_jsLib\""))
        assertTrue(layout.contains("android:id=\"@+id/cb_is_enable_cookie\""))
    }

    private fun appFile(path: String): File =
        listOf(File(path), File("app/$path")).first { it.isFile }
}
