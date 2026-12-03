package io.legado.app.core.text.layout.orphan

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 段末寡行判定单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑥段末下一页不足标 widow 且给需拉回行数；⑦上一页本段行数不够标 cannotPull。
 */
class WidowTailTest {

    private val spec = OrphanSpec.of(minHeadLines = 2, minTailLines = 2, pageLines = 20)

    @Test
    fun `段末残片不足下限标 widow 并给需拉回行数`() {
        // 改坏：缺口不算下限减残片，或上一页够数却判拉不动，即红。
        val widow = WidowTail.widowTail(
            Paragraph("p", totalLines = 6, prevPageLines = 4),
            linesOnNextPage = 1,
            spec,
        )
        assertEquals(TailStatus.WIDOW, widow.status)
        assertEquals(1, widow.linesToPull)

        val enough = WidowTail.widowTail(
            Paragraph("p", totalLines = 6, prevPageLines = 2),
            linesOnNextPage = 2,
            spec,
        )
        assertEquals(TailStatus.OK, enough.status)
        assertEquals(0, enough.linesToPull)
    }

    @Test
    fun `上一页本段行数不足缺口标 cannotPull`() {
        // 改坏：上一页没行可拉仍标 widow，或回拉行数超过上一页存量，即红。
        val cannot = WidowTail.widowTail(
            Paragraph("p", totalLines = 6, prevPageLines = 0),
            linesOnNextPage = 1,
            spec,
        )
        assertEquals(TailStatus.CANNOT_PULL, cannot.status)
        assertEquals(0, cannot.linesToPull)

        val partial = WidowTail.widowTail(
            Paragraph("p", totalLines = 6, prevPageLines = 1),
            linesOnNextPage = 1,
            spec,
        )
        assertEquals(TailStatus.CANNOT_PULL, partial.status)
        assertEquals(1, partial.linesToPull)
    }

    @Test
    fun `无残片或整段在下一页不构成寡行`() {
        // 改坏：把零残片 / 整段下一页误判成寡行回拉，即红。
        val none = WidowTail.widowTail(Paragraph("p", totalLines = 6, prevPageLines = 6), 0, spec)
        assertEquals(TailStatus.OK, none.status)

        val whole = WidowTail.widowTail(Paragraph("p", totalLines = 6, prevPageLines = 0), 6, spec)
        assertEquals(TailStatus.OK, whole.status)
    }
}
