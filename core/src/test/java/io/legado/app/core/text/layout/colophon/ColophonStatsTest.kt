package io.legado.app.core.text.layout.colophon

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 落款记账单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑪统计口径与输入一致：五类次数、落款字数、列数、落款区高、印章越界次数逐项对齐。
 */
class ColophonStatsTest {

    @Test
    fun `统计快照与各笔输入一致`() {
        // 改坏：任一计数漏记 / 多记，或末次字数、列数、区高回写错位，即红。
        val stats = ColophonStats()

        // 规格钳制一笔：clamped +1。
        val badSpec = ColophonSpec.of(charSizePx = -1, lineGapPx = 4, topWhitespaceRatio = 0.5, sealSizePx = 32)
        stats.record(badSpec)

        // 正常落款五字单柱：非截断、非空。
        val block = SignatureBlock.layout("松风入耳来", badSpec, pageW = 400, pageH = 800)
        stats.record(block)

        // 正常贴位：无钳制、无让位、无越界。
        val anchor = SealAnchor.anchor(block, badSpec, pageW = 400, pageH = 800)
        stats.record(anchor)

        // 正常三段：无塌陷。
        val split = Whitespace.split(pageW = 400, pageH = 800, spec = badSpec)
        stats.record(split)

        val snap = stats.snapshot()
        assertEquals(1, snap.clamped)
        assertEquals(0, snap.truncated)
        assertEquals(0, snap.empty)
        assertEquals(0, snap.collapsed)
        assertEquals(0, snap.shifted)
        assertEquals(0, snap.sealOutOfBounds)
        assertEquals(5, snap.charCount)
        assertEquals(1, snap.columns)
        assertEquals(156, snap.signatureAreaPx)
    }

    @Test
    fun `多笔记录次数累加末次尺寸回写`() {
        // 改坏：次数不累加，或末次值被首笔覆盖，即红。
        val stats = ColophonStats()
        val goodSpec = ColophonSpec.of(charSizePx = 16, lineGapPx = 4, topWhitespaceRatio = 0.5, sealSizePx = 32)

        stats.record(SignatureBlock.layout("   ", goodSpec, 400, 800))
        stats.record(SignatureBlock.layout("松风入耳来", goodSpec, 400, 16))
        val tinyBlock = SignatureBlock.layout("松", goodSpec, 400, 800)
        stats.record(SealAnchor.anchor(tinyBlock, goodSpec, 20, 800))
        stats.record(Whitespace.split(400, 10, goodSpec))

        val snap = stats.snapshot()
        assertEquals(1, snap.empty)
        assertEquals(1, snap.truncated)
        assertEquals(1, snap.collapsed)
        assertEquals(1, snap.sealOutOfBounds)
        // 尺寸只由落款块回执回写：anchor 回执不写字数 / 列数；末次块为 pageH16 两列截断件，
        // 单柱容量 1、双列容量 2，落格 2 字、2 列。
        assertEquals(2, snap.charCount)
        assertEquals(2, snap.columns)
    }
}
