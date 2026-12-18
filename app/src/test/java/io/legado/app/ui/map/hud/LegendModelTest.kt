package io.legado.app.ui.map.hud

import io.legado.app.ui.main.TerrainFactionPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 图例纯 JVM 模型单测：条目来自色表且数量 / 标签 / 色值一致，展开收起条数裁决与切换状态。
 * 断言打在 [LegendModel] 真实输出上，无 assume 跳过。
 */
class LegendModelTest {

    private fun sources() = listOf(
        FactionSource("macedon", "马其顿"),
        FactionSource("persia", "波斯"),
        FactionSource("mongol", "蒙古"),
        FactionSource("carthage", "迦太基"),
        FactionSource("crusader", "十字军"),
        FactionSource("viking", "维京"),
        FactionSource("spain", "西班牙"),
        FactionSource("arab", "阿拉伯"),
        FactionSource("ottoman", "奥斯曼"),
    )

    @Test
    fun `build keeps source ids and labels in order`() {
        val entries = LegendModel.build(sources())
        assertEquals(9, entries.size)
        assertEquals("macedon", entries[0].id)
        assertEquals("马其顿", entries[0].label)
        assertEquals("ottoman", entries[8].id)
        assertEquals("奥斯曼", entries[8].label)
    }

    @Test
    fun `entry colors resolve from faction palette`() {
        val sources = sources()
        val entries = LegendModel.build(sources)
        sources.forEachIndexed { index, source ->
            val expected = TerrainFactionPalette.colorOf(source.id, index).value
            assertEquals(expected, entries[index].argb)
        }
    }

    @Test
    fun `unknown faction resolves through palette cycle without throwing`() {
        val unknown = listOf(FactionSource("unregistered-house", "未知势力"))
        val entries = LegendModel.build(unknown)
        assertEquals(1, entries.size)
        // 未登记势力由色表轮换口径取色，本层不另造色号。
        assertEquals(
            TerrainFactionPalette.colorOf("unregistered-house", 0).value,
            entries[0].argb,
        )
    }

    @Test
    fun `visible count collapsed keeps summary and expanded caps at max`() {
        val total = 9
        assertEquals(LegendModel.MIN_VISIBLE, LegendModel.visibleCount(expanded = false, total = total))
        assertEquals(
            LegendModel.DEFAULT_MAX_VISIBLE,
            LegendModel.visibleCount(expanded = true, total = total),
        )
        // 条目少于上限时展开态不补虚条目。
        assertEquals(3, LegendModel.visibleCount(expanded = true, total = 3, maxVisible = 8))
    }

    @Test
    fun `visible count empty table is zero`() {
        assertEquals(0, LegendModel.visibleCount(expanded = true, total = 0))
        assertEquals(0, LegendModel.visibleCount(expanded = false, total = 0))
    }

    @Test
    fun `toggle flips expanded state`() {
        assertEquals(true, LegendModel.toggle(false))
        assertEquals(false, LegendModel.toggle(true))
    }

    @Test
    fun `safe build returns entries on normal input and empty on empty source`() {
        val entries = LegendModel.buildSafe(sources())
        assertEquals(9, entries.size)
        assertTrue(LegendModel.buildSafe(emptyList()).isEmpty())
    }
}
