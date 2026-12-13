package io.legado.app.ui.rss.source.edit

import io.legado.app.ui.rss.source.edit.ink.RssSourceEditLayoutContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * RSS 源编辑页布局契约单测（纯 JVM，只用 org.junit + Kotlin 原生值类型，不引 Compose / Android）。
 *
 * 对账口径：旧 `activity_rss_source_edit.xml` 逐槽位 —— 选项卡 background_card/圆角 16dp（R66；旧 XML 8dp）/
 * elevation 0/不可点；表头 minHeight=48dp/clickable/focusable/摘要单行 end 省略 12sp
 * secondaryText/箭头 40dp tint secondaryText/importantForAccessibility=no；内容初始
 * 收起、Flexbox 换行起始对齐、四开关 48dp；类型选择器在卡片外、序位在后，绑定
 * `type` / `articleStyle`。
 */
class RssSourceEditLayoutContractTest {

    private val contract = RssSourceEditLayoutContract.CURRENT

    @Test
    fun `选项卡卡面色圆角elevation与不可点口径对齐旧XML`() {
        val card = contract.optionsCard
        assertEquals(16, card.cornerRadiusDp)
        assertEquals(0, card.elevationDp)
        assertFalse(card.clickable)
        assertEquals("background_card", card.backgroundToken)
    }

    @Test
    fun `表头可点可聚焦48dp摘要省略箭头tint与无障碍口径对齐旧XML`() {
        val header = contract.optionsHeader
        assertEquals(48, header.minHeightDp)
        assertTrue(header.clickable)
        assertTrue(header.focusable)
        assertEquals("setting", header.title)
        assertEquals("options_header", header.contentDescription)
        val summary = header.summary
        assertTrue(summary.singleLine)
        assertEquals("end", summary.ellipsize)
        assertEquals(12, summary.textSizeSp)
        assertEquals("secondaryText", summary.colorToken)
        val arrow = header.expandArrow
        assertEquals(40, arrow.sizeDp)
        assertEquals("secondaryText", arrow.tintToken)
        assertEquals("no", arrow.importantForAccessibility)
    }

    @Test
    fun `选项内容初始收起换行四开关48dp实体字段口径对齐旧XML`() {
        val content = contract.optionsContent
        assertTrue(content.initiallyCollapsed)
        assertTrue(content.wraps)
        assertEquals("flex_start", content.arrangement)
        assertEquals(4, contract.switches.size)
        assertEquals(
            listOf("enabled", "singleUrl", "enabledCookieJar", "preload"),
            contract.switches.map { it.entityField },
        )
        assertEquals(
            listOf(true, false, true, false),
            contract.switches.map { it.defaultValue },
        )
        assertTrue(contract.switches.all { it.minHeightDp == 48 })
        assertEquals("EnabledToggle", contract.switches[0].renderedBy)
        assertTrue(contract.switches.drop(1).all { it.renderedBy == "OptionSwitch" })
    }

    @Test
    fun `类型选择器在卡片外序位在后实体字段条目口径对齐旧XML`() {
        val selectors = contract.typeSelectors
        assertTrue(selectors.outsideOptionsCard)
        assertTrue(selectors.afterCardInDocumentOrder)
        assertEquals(2, selectors.slots.size)
        val type = selectors.slots[0]
        assertEquals("type", type.entityField)
        assertEquals("book_type", type.label)
        assertEquals(listOf("网页", "图片", "视频"), type.entries)
        val style = selectors.slots[1]
        assertEquals("articleStyle", style.entityField)
        assertEquals("layout_type", style.label)
        assertEquals(listOf("列表", "单列", "双列", "瀑布", "三列"), style.entries)
    }
}
