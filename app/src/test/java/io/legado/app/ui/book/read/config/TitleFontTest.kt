package io.legado.app.ui.book.read.config

import io.legado.app.help.config.ReadBookConfig
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TitleFontTest {

    @Test
    fun `legacy config inherits the text font`() {
        val config = GSON.fromJsonObject<ReadBookConfig.Config>(
            """{"textFont":"body.ttf"}"""
        ).getOrThrow()

        assertEquals("", config.titleFont)
        assertEquals("", config.toMap()["titleFont"])
    }

    @Test
    fun `title font survives json round trip`() {
        val config = ReadBookConfig.Config(
            textFont = "body.ttf",
            titleFont = "title.ttf",
        )
        val restored = GSON.fromJsonObject<ReadBookConfig.Config>(
            GSON.toJson(config)
        ).getOrThrow()

        assertEquals("title.ttf", restored.titleFont)
        assertEquals("title.ttf", restored.toMap()["titleFont"])
    }

    // 已退役：原断言锁旧 TipConfigDialog.kt + dialog_tip_config.xml 标题字体行
    // （FontSelectDialog.CallBack、selectSystemTypefaceOnDefault=false、ReadBookConfig.titleFont=path）；
    // 旧对话框随 08fd6668b 删除，新壳无字体选择器入口（缺口 A-标题/正文字体选择面板）。

    @Test
    fun `renderer and config transfer keep title and body fonts separate`() {
        val config = readProjectFile(
            "src/main/java/io/legado/app/help/config/ReadBookConfig.kt"
        )
        val provider = readProjectFile(
            "src/main/java/io/legado/app/ui/book/read/page/provider/ChapterProvider.kt"
        )

        assertTrue(config.contains("config.titleFont.ifEmpty { config.textFont }"))
        assertTrue(config.contains("exportConfig.titleFont = shareConfig.titleFont"))
        assertTrue(config.contains("config.titleFont = importFont(config.titleFont)"))
        assertTrue(provider.contains("getPaints(titleTypeface, typeface)"))
        assertTrue(provider.contains("ReadBookConfig.titleFont = \"\""))
        // 旧 BgTextConfigDialog 标题/正文路径比较的对话框接线随 08fd6668b 删除；
        // 字体选择面板入口待补（缺口 A-字体选择器继承默认）。
    }

    private fun readProjectFile(pathInApp: String): String = projectFile(pathInApp).readText()

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp")).first { it.isFile }
    }
}
