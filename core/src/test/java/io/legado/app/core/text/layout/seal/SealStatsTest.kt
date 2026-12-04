package io.legado.app.core.text.layout.seal

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 印章版式统计单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑪统计口径与输入一致：四类标记次数、末次字数 / 字格边长、磨损格数、填墨格数。
 */
class SealStatsTest {

    @Test
    fun `各计数与末次值与输入逐项对齐`() {
        // 改坏：计数器漏加、末次值被上一笔覆盖或取错字段，即红。
        val stats = SealStats()

        val clampedSpec = SealSpec.of(sizePx = 0, borderPx = 30, style = SealStyle.ZHU_WEN)
        val invalidSpec = SealSpec.of(sizePx = 2, borderPx = 1, style = SealStyle.ZHU_WEN)
        stats.record(clampedSpec)
        stats.record(invalidSpec)

        val layout = SealLayout.layout("松风入耳来", clampedSpec)
        stats.record(layout)

        val mask = SealMask.mask(clampedSpec, seed = 9L, wearStrength = 1.0)
        stats.record(mask)

        val invert = SealInvert.invert(layout.cells, SealStyle.ZHU_WEN)
        stats.record(invert)

        val snapshot = stats.snapshot()
        assertEquals(1, snapshot.clamped)
        assertEquals(1, snapshot.invalid)
        assertEquals(1, snapshot.truncated)
        assertEquals(0, snapshot.empty)
        assertEquals(4, snapshot.charCount)
        assertEquals(layout.cellSizePx, snapshot.cellSizePx)
        assertEquals(mask.entries.count { it.missing }, snapshot.wornCount)
        assertEquals(4, snapshot.inkCount)
    }

    @Test
    fun `空统计快照各口径归零`() {
        // 改坏：空快照残留非零默认值，即红。
        val snapshot = SealStats.Empty
        assertEquals(0, snapshot.charCount)
        assertEquals(0, snapshot.clamped)
        assertEquals(0, snapshot.invalid)
        assertEquals(0, snapshot.truncated)
        assertEquals(0, snapshot.empty)
        assertEquals(0, snapshot.cellSizePx)
        assertEquals(0, snapshot.wornCount)
        assertEquals(0, snapshot.inkCount)
    }
}
