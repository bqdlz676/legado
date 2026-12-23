package io.legado.app.ui2.settingspage

import io.legado.app.ui2.settingspage.state.SettingGroup
import io.legado.app.ui2.settingspage.state.SettingItem
import io.legado.app.ui2.settingspage.state.SettingKind
import io.legado.app.ui2.settingspage.state.search
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 检索：空关键词、标题命中、副标题命中、大小写不敏感、无结果与平铺顺序。
 */
class SettingsSearchTest {

    private fun groups() = listOf(
        SettingGroup(
            id = "g1",
            title = "阅读",
            items = listOf(
                SettingItem("toggle-line", "行距开关", "行距随章节调整", SettingKind.Toggle(false)),
                SettingItem("slider-size", "字号大小", "pt 步进", SettingKind.Slider(12f, 8f, 20f, 1f)),
                SettingItem("choice-font", "正文字体", "宋体楷体仿宋", SettingKind.Choice(listOf("宋体"), 0)),
            ),
        ),
        SettingGroup(
            id = "g2",
            title = "外观",
            items = listOf(
                SettingItem("plain-theme", "主题版本", "RicePaperPure 内置", SettingKind.Plain("1.0")),
            ),
        ),
    )

    @Test
    fun `empty keyword returns empty`() {
        assertTrue(search(groups(), "").isEmpty())
    }

    @Test
    fun `blank whitespace keyword returns empty`() {
        assertTrue(search(groups(), "   ").isEmpty())
    }

    @Test
    fun `title hit returns item`() {
        val result = search(groups(), "字号")
        assertEquals(1, result.size)
        assertEquals("slider-size", result.first().id)
    }

    @Test
    fun `subtitle hit returns item`() {
        val result = search(groups(), "章节")
        assertEquals(1, result.size)
        assertEquals("toggle-line", result.first().id)
    }

    @Test
    fun `title match is case insensitive`() {
        val result = search(groups(), "ricepaperpure")
        assertEquals(1, result.size)
        assertEquals("plain-theme", result.first().id)
    }

    @Test
    fun `subtitle match is case insensitive`() {
        val result = search(groups(), "PT")
        assertEquals(1, result.size)
        assertEquals("slider-size", result.first().id)
    }

    @Test
    fun `no match returns empty`() {
        assertTrue(search(groups(), "网络代理").isEmpty())
    }

    @Test
    fun `results follow flat group order`() {
        val result = search(groups(), "体")
        // plain-theme 标题为「主题版本」（含「题」），副标题不含「体」，子串检索不命中；仅 choice-font 命中。
        assertEquals(listOf("choice-font"), result.map { it.id })
    }

    @Test
    fun `partial substring title match`() {
        val result = search(groups(), "距")
        assertEquals(1, result.size)
        assertEquals("行距开关", result.first().title)
    }

    @Test
    fun `choice item matches on subtitle`() {
        val result = search(groups(), "仿宋")
        assertEquals(1, result.size)
        assertEquals("choice-font", result.first().id)
    }

    @Test
    fun `matched item keeps original title`() {
        val result = search(groups(), "大小")
        assertEquals("字号大小", result.first().title)
    }

    @Test
    fun `multiple matches keep group order across groups`() {
        val result = search(groups(), "宋体")
        assertEquals(listOf("choice-font"), result.map { it.id })
    }
}
