package io.legado.app.help

import io.legado.app.ui.highlight.BlendLayer
import io.legado.app.ui.highlight.CrossPageHighlightState
import io.legado.app.ui.highlight.CrossPageRejectReason
import io.legado.app.ui.highlight.HighlightBlendState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * W899 · 阅读页高亮接线桥纯 JVM 测试：跨页边界 / 单页 / 空白页 / 缺口页 /
 * 重叠高亮 / 混色叠加 / 拒绝回退各至少一例；不触 Android 运行时。
 */
class HighlightWireTest {

    @Test
    fun `cross-page boundary slices merge tail of first page with head of second`() {
        val state = HighlightWire.reconcile(
            listOf(
                HighlightWire.PageSlice(1, 3, 6, "江东去"),
                HighlightWire.PageSlice(2, 0, 4, "浪淘尽"),
            )
        )
        assertTrue(state is CrossPageHighlightState.Merged)
        val merged = state as CrossPageHighlightState.Merged
        assertEquals("江东去浪淘尽", merged.mergedText)
        assertEquals(1, merged.firstPage)
        assertEquals(2, merged.lastPage)
        assertEquals(2, merged.pageSpan)
    }

    @Test
    fun `single page slice merges to a one-page span`() {
        val state = HighlightWire.reconcile(
            listOf(HighlightWire.PageSlice(3, 1, 4, "故国"))
        )
        assertTrue(state is CrossPageHighlightState.Merged)
        assertEquals(1, (state as CrossPageHighlightState.Merged).pageSpan)
    }

    @Test
    fun `empty slice set rejects as blank page without fallback text`() {
        val state = HighlightWire.reconcile(emptyList())
        assertTrue(state is CrossPageHighlightState.Rejected)
        assertEquals(
            CrossPageRejectReason.EMPTY_FRAGMENTS,
            (state as CrossPageHighlightState.Rejected).reason
        )
    }

    @Test
    fun `non-continuous pages report the missing gap page`() {
        val state = HighlightWire.reconcile(
            listOf(
                HighlightWire.PageSlice(1, 0, 2, "大"),
                HighlightWire.PageSlice(3, 0, 2, "江"),
            )
        )
        assertTrue(state is CrossPageHighlightState.HasGap)
        assertEquals(listOf(2), (state as CrossPageHighlightState.HasGap).missingPages)
    }

    @Test
    fun `overlapping highlights resolve to one styled column keeping winner fill and merged deco`() {
        val hits = listOf(
            HighlightWire.HitStyle(
                HighlightStyle(fill = 0x112233),
                tierKey = "brand-gold",
                opacity = 1.0
            ),
            HighlightWire.HitStyle(
                HighlightStyle(textColor = 0x22, bold = true),
                tierKey = "text-tertiary",
                opacity = 1.0
            ),
        )
        val style = HighlightWire.resolveColumn(hits)
        assertTrue(style != null)
        assertEquals(0x112233, style?.fill)
        assertEquals(0x22, style?.textColor)
        assertEquals(true, style!!.bold)
    }

    @Test
    fun `two half-opacity layers composite to seventy-five percent and keep higher tier`() {
        val state = HighlightWire.blend(
            listOf(
                BlendLayer("brand-gold", 0.5),
                BlendLayer("text-tertiary", 0.5),
            )
        )
        assertTrue(state is HighlightBlendState.Composite)
        val composite = state as HighlightBlendState.Composite
        assertEquals(0.75, composite.compositeOpacity, 1e-9)
        assertEquals("brand-gold", composite.tierKey)
        assertEquals(2, composite.layerCount)
    }

    @Test
    fun `saturated layers report full opacity`() {
        val state = HighlightWire.blend(
            listOf(
                BlendLayer("text-accent", 1.0),
                BlendLayer("brand-gold", 1.0),
            )
        )
        assertTrue(state is HighlightBlendState.Saturated)
        assertEquals(1.0, (state as HighlightBlendState.Saturated).compositeOpacity, 1e-9)
    }

    @Test
    fun `rejected blend falls back to channel merge without inventing default color`() {
        val hits = listOf(
            HighlightWire.HitStyle(
                HighlightStyle(fill = 0x11),
                tierKey = "bogus-tier",
                opacity = 1.0
            ),
            HighlightWire.HitStyle(
                HighlightStyle(textColor = 0x22),
                tierKey = "text-tertiary",
                opacity = 1.0
            ),
        )
        val style = HighlightWire.resolveColumn(hits)
        assertTrue(style != null)
        assertEquals(0x11, style?.fill)
        assertEquals(0x22, style?.textColor)
    }

    @Test
    fun `no hits resolves to null`() {
        assertNull(HighlightWire.resolveColumn(emptyList()))
    }

    @Test
    fun `two cross-page groups in one window keep their own final states without overwrite`() {
        // W911: 同窗两条跨页高亮，先处理组的终态不得被后组覆盖；Map 按 Range 各存各态。
        val rangeA = HighlightMatcher.Range(0, 6, HighlightStyle())
        val rangeB = HighlightMatcher.Range(10, 16, HighlightStyle())
        val slices = listOf(
            rangeA to HighlightWire.PageSlice(1, 0, 3, "江东"),
            rangeA to HighlightWire.PageSlice(2, 0, 3, "去"),
            rangeB to HighlightWire.PageSlice(1, 0, 2, "大"),
            rangeB to HighlightWire.PageSlice(3, 0, 2, "江"),
        )
        val states = HighlightWire.reconcileGroups(slices)
        assertEquals(2, states.size)
        assertTrue(states[rangeA] is CrossPageHighlightState.Merged)
        assertTrue(states[rangeB] is CrossPageHighlightState.HasGap)
        assertEquals(listOf(2), (states[rangeB] as CrossPageHighlightState.HasGap).missingPages)
    }

    @Test
    fun `single cross-page group retains its merged state under its range`() {
        val range = HighlightMatcher.Range(0, 4, HighlightStyle())
        val states = HighlightWire.reconcileGroups(
            listOf(
                range to HighlightWire.PageSlice(1, 1, 3, "故国"),
                range to HighlightWire.PageSlice(2, 0, 2, "神游"),
            )
        )
        assertEquals(1, states.size)
        val state = states[range]
        assertTrue(state is CrossPageHighlightState.Merged)
        assertEquals("故国神游", (state as CrossPageHighlightState.Merged).mergedText)
    }

    @Test
    fun `single-slice groups do not enter the cross-page state map`() {
        val rangeA = HighlightMatcher.Range(0, 2, HighlightStyle())
        val rangeB = HighlightMatcher.Range(4, 6, HighlightStyle())
        val states = HighlightWire.reconcileGroups(
            listOf(
                rangeA to HighlightWire.PageSlice(1, 0, 2, "甲"),
                rangeB to HighlightWire.PageSlice(1, 4, 6, "乙"),
            )
        )
        assertEquals(emptyMap<HighlightMatcher.Range, CrossPageHighlightState>(), states)
    }
}
