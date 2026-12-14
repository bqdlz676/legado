package io.legado.app.ui.book.read.typography

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 排版面板源码级契约断言：锁住六类设置各自的真实写入点、生产钳制区间、真实可拖控件与
 * 墨壳令牌口径。断言读源码文本，不跑 Compose 渲染；写入点必须回落到既有
 * ReadBookConfig / ReadBook 链路，不许新造存储。
 */
class TypographyPanelContractTest {

    @Test
    fun `six groups write original config chain and ranges match production`() {
        val panel = read("src/main/java/io/legado/app/ui/book/read/typography/TypographyPanel.kt")
        val rows = read("src/main/java/io/legado/app/ui/book/read/typography/TypographyStepper.kt")
        val range = read("src/main/java/io/legado/app/ui/book/read/typography/TypographyRange.kt")

        // 六类写入点：字号 / 行距 / 段距 / 四边距 / 字体族 / 翻页动画
        assertTrue(panel.contains("ReadBookConfig.textSize = textSize"))
        assertTrue(panel.contains("ReadBookConfig.lineSpacingExtra = lineSpacing"))
        assertTrue(panel.contains("ReadBookConfig.paragraphSpacing = paragraphSpacing"))
        assertTrue(panel.contains("ReadBookConfig.paddingTop = paddingTop"))
        assertTrue(panel.contains("ReadBookConfig.paddingBottom = paddingBottom"))
        assertTrue(panel.contains("ReadBookConfig.paddingLeft = paddingLeft"))
        assertTrue(panel.contains("ReadBookConfig.paddingRight = paddingRight"))
        assertTrue(panel.contains("ReadBookConfig.textFont = entry.path"))
        assertTrue(panel.contains("ReadBook.book?.setPageAnim(code)"))
        // 动画枚举五选 + 既有刷新通道（UP_CONFIG 13 = upPageAnim）
        assertTrue(panel.contains("InkPageAnim.entries.forEach"))
        assertTrue(panel.contains("DialogRadioOption("))
        assertTrue(panel.contains("postEvent(EventBus.UP_CONFIG, arrayListOf(13))"))

        // 生产钳制区间（不放宽 / 不另定量程）
        listOf(
            "TEXT_SIZE_MIN = 5" to range, "TEXT_SIZE_MAX = 100" to range,
            "LINE_SPACING_MIN = -10" to range, "LINE_SPACING_MAX = 40" to range,
            "PARAGRAPH_SPACING_MIN = 0" to range, "PARAGRAPH_SPACING_MAX = 20" to range,
            "PADDING_LR_MIN = 0" to range, "PADDING_LR_MAX = 100" to range,
            "PADDING_TB_MIN = 0" to range, "PADDING_TB_MAX = 400" to range,
        ).forEach { (needle, src) -> assertTrue(src.contains(needle)) }

        // 真实拖拽控件 + 触控下限
        assertTrue(rows.contains("TypoSliderRow("))
        assertTrue(rows.contains("detectHorizontalDragGestures"))
        assertTrue(rows.contains("detectTapGestures"))
        assertTrue(rows.contains("MIN_TOUCH_TARGET_DP"))

        // 墨壳口径：禁 material3、禁裸 hex
        val hex = Regex("#[0-9a-fA-F]{3,8}\\b")
        listOf(panel, rows, range).forEach {
            assertFalse(it.contains("material3"))
            assertFalse(hex.containsMatchIn(it))
        }
    }

    private fun read(pathInApp: String): String {
        val file = listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile } ?: error("Missing project file: $pathInApp")
        return file.readText().replace("\r\n", "\n")
    }
}
