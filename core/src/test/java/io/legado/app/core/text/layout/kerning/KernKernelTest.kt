package io.legado.app.core.text.layout.kerning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字对间距查表与缩放内核单测（纯 JVM，只用 org.junit；不读资产、不联网、不依赖兄弟包）。
 *
 * 断言回源生产件口径：九类归类、未知归 OTHER、缺省 0 与注入覆盖、越界钳制、
 * 字号密度缩放、非法入参钳 1、超上限标 excess、CJK 同类缺省 0、负缝防叠字钳制、
 * 统计与输入一致。每条用例标注「改坏哪条规则会让它红」。本文件不改生产件，不跑本地编译。
 */
class KernKernelTest {

    private val em = 100.0

    /** ① 未知字符归 OTHER：符号落 OTHER，不抛异常；常见类各归其位。 */
    @Test
    fun `unknown characters fall back to other without throwing`() {
        // 红点：未知字被误判成汉字 / 标点，或分类抛异常，本用例红。
        listOf('#', '@', '§', '¥', '^').forEach { ch ->
            assertEquals(GlyphClass.OTHER, GlyphClass.classify(ch))
        }
        assertEquals(GlyphClass.CJK, GlyphClass.classify('中'))
        assertEquals(GlyphClass.LATIN, GlyphClass.classify('A'))
        assertEquals(GlyphClass.DIGIT, GlyphClass.classify('7'))
    }

    /** ② classifyAll 长度等于字数：混合串逐字出列，空串返空表。 */
    @Test
    fun `classify all list length equals char count`() {
        // 红点：类型列丢字 / 多字，或空串抛异常，本用例红。
        val text = "中A1（·—　"
        val classes = GlyphClass.classifyAll(text)
        assertEquals(text.length, classes.size)
        assertEquals(GlyphClass.MIDDLE_DOT, classes[4])
        assertEquals(GlyphClass.CONNECTOR, classes[5])
        assertEquals(GlyphClass.SPACE, classes[6])
        assertEquals(0, GlyphClass.classifyAll("").size)
    }

    /** ③ 表项比越界钳制并标 clamped：>0.5 钳 0.5，<-0.5 钳 -0.5。 */
    @Test
    fun `out of range ratio clamps and marks clamped`() {
        // 红点：越界比原样放行，或漏标 clamped，本用例红。
        val table = PairTable()
        table.put(GlyphClass.CJK, GlyphClass.LATIN, 1.0)
        val over = table[GlyphClass.CJK, GlyphClass.LATIN]
        assertTrue(over.clamped)
        assertEquals(0.5, over.ratio, 1e-9)

        table.put(GlyphClass.DIGIT, GlyphClass.CLOSE_BRACKET, -1.0)
        val under = table[GlyphClass.DIGIT, GlyphClass.CLOSE_BRACKET]
        assertTrue(under.clamped)
        assertEquals(-0.5, under.ratio, 1e-9)
    }

    /** ④ put 覆盖已有值：同一字对二次登记改写成新比，不残留旧值。 */
    @Test
    fun `put overwrites existing pair value`() {
        // 红点：重复 put 未覆盖，旧比仍在，本用例红。
        val table = PairTable()
        table.put(GlyphClass.CJK, GlyphClass.LATIN, 0.2)
        assertEquals(0.2, table[GlyphClass.CJK, GlyphClass.LATIN].ratio, 1e-9)
        table.put(GlyphClass.CJK, GlyphClass.LATIN, 0.3)
        val after = table[GlyphClass.CJK, GlyphClass.LATIN]
        assertEquals(0.3, after.ratio, 1e-9)
        assertFalse(after.fallback)
    }

    /** ⑤ 未登记字对返 0 标 fallback：缺省不加缝，clamped 不亮。 */
    @Test
    fun `unregistered pair returns zero marked fallback`() {
        // 红点：缺项猜了非零比，或漏标 fallback，本用例红。
        val table = PairTable()
        val missing = table[GlyphClass.LATIN, GlyphClass.DIGIT]
        assertTrue(missing.fallback)
        assertFalse(missing.clamped)
        assertEquals(0.0, missing.ratio, 1e-9)
    }

    /** ⑥ scaled 按字号与密度换算：比 × 字号 × 密度得像素缝，未超上限不钳。 */
    @Test
    fun `scaled converts ratio by size and density`() {
        // 红点：换算漏乘密度 / 字号，或把登记项标成 fallback，本用例红。
        val table = PairTable()
        table.put(GlyphClass.CJK, GlyphClass.LATIN, 0.2)
        val scaled = KernScale.scaled(table, charSizePx = em, densityScale = 2.0)
        assertEquals(em, scaled.charSizePx, 1e-9)
        assertEquals(2.0, scaled.densityScale, 1e-9)
        assertFalse(scaled.inputClamped)
        val entry = scaled.entries.single()
        assertEquals(40.0, entry.gapPx, 1e-9)
        assertFalse(entry.excess)
        assertFalse(entry.fallback)
    }

    /** ⑦ 字号 / 密度 ≤0 钳 1 标 clamped：非法入参不抛，留痕 inputClamped。 */
    @Test
    fun `non positive size and density clamp to one marked clamped`() {
        // 红点：≤0 入参原样放行出负宽，或漏标 inputClamped，本用例红。
        val table = PairTable()
        table.put(GlyphClass.CJK, GlyphClass.LATIN, 0.2)
        val scaled = KernScale.scaled(table, charSizePx = 0.0, densityScale = -3.0)
        assertTrue(scaled.inputClamped)
        assertEquals(1.0, scaled.charSizePx, 1e-9)
        assertEquals(1.0, scaled.densityScale, 1e-9)
        assertEquals(0.2, scaled.entries.single().gapPx, 1e-9)
    }

    /** ⑧ 换算超上限钳制标 excess：raw 100 超半格上限 50，钳到 50。 */
    @Test
    fun `converted gap over cap clamps marked excess`() {
        // 红点：超限缝原样放行，或漏标 excess，本用例红。
        val table = PairTable()
        table.put(GlyphClass.CJK, GlyphClass.LATIN, 0.5)
        val scaled = KernScale.scaled(table, charSizePx = em, densityScale = 2.0)
        val entry = scaled.entries.single()
        assertTrue(entry.excess)
        assertEquals(50.0, entry.gapPx, 1e-9)
    }

    /** ⑨ CJK-CJK 同类缺省 0：未登记不加缝，标 fallback。 */
    @Test
    fun `cjk to cjk defaults to zero`() {
        // 红点：同类相邻被默认收紧 / 放宽，本用例红。
        val classes = GlyphClass.classifyAll("中国")
        val result = Apply().apply(classes, PairTable(), em)
        assertEquals(1, result.gaps.size)
        val gap = result.gaps.single()
        assertEquals(0.0, gap.gapPx, 1e-9)
        assertTrue(gap.fallback)
        assertFalse(gap.overlap)
    }

    /** ⑩ 负间隙过大钳到 −1/4 宽标 overlap：-0.5 比 ×100 = -50，钳到 -25。 */
    @Test
    fun `overly negative gap clamps to quarter width marked overlap`() {
        // 红点：负缝放行到叠字，或漏标 overlap / 钳界算错，本用例红。
        val table = PairTable()
        table.put(GlyphClass.CJK, GlyphClass.OPEN_BRACKET, -0.5)
        val classes = listOf(GlyphClass.CJK, GlyphClass.OPEN_BRACKET)
        val result = Apply().apply(classes, table, em)
        val gap = result.gaps.single()
        assertTrue(gap.overlap)
        assertEquals(-25.0, gap.gapPx, 1e-9)
    }

    /** ⑪ 统计与输入一致：字数 / 对数 / fallback / 总缝 / 均值 / 正负极值逐项对账。 */
    @Test
    fun `stats match the input run`() {
        // 红点：统计计数与条目实际标记对不上，或均值 / 极值算错，本用例红。
        val table = PairTable()
        table.put(GlyphClass.CJK, GlyphClass.LATIN, 0.2)
        val classes = GlyphClass.classifyAll("中A（")
        val result = Apply().apply(classes, table, em)
        val scaled = KernScale.scaled(table, charSizePx = em, densityScale = 1.0)
        val stats = KernStats.assemble(result, scaled)

        assertEquals(3, stats.charCount)
        assertEquals(2, stats.pairCount)
        assertEquals(1, stats.fallbackCount)
        assertEquals(0, stats.overlapCount)
        assertEquals(0, stats.clampedCount)
        assertEquals(0, stats.excessCount)
        assertEquals(20.0, stats.totalGapPx, 1e-9)
        assertEquals(10.0, stats.avgGapPx, 1e-9)
        assertEquals(20.0, stats.maxPositiveGapPx, 1e-9)
        assertEquals(0.0, stats.maxNegativeGapPx, 1e-9)
    }

    /** 附：空行与单字不崩，统计归零；scaled 空表返空快照。 */
    @Test
    fun `empty line and single char stay safe`() {
        // 红点：空行 / 单字抛异常，或空统计出非零值，本用例红。
        val empty = Apply().apply(emptyList(), PairTable(), em)
        assertEquals(0, empty.charCount)
        assertEquals(0, empty.gaps.size)
        val single = Apply().apply(listOf(GlyphClass.CJK), PairTable(), em)
        assertEquals(1, single.charCount)
        assertEquals(0, single.gaps.size)

        val emptyStats = KernStats.assemble(empty, null)
        assertEquals(0.0, emptyStats.totalGapPx, 1e-9)
        assertEquals(0.0, emptyStats.avgGapPx, 1e-9)
        assertEquals(0.0, emptyStats.maxPositiveGapPx, 1e-9)
        assertEquals(0.0, emptyStats.maxNegativeGapPx, 1e-9)

        val emptyScaled = KernScale.scaled(PairTable(), em, 1.0)
        assertTrue(emptyScaled.entries.isEmpty())
    }
}
