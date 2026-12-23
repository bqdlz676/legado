package io.legado.app.core.typeset.spacing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 中西文间距数值层单测（纯 JVM，只用 org.junit）。
 * 覆盖：五类判定含全半角、相邻间距序列长度、小字号不加间距、间距上限夹取。
 */
class SpacingTypesetTest {

    private val fontSize = 100f

    // —— CharKind 五类判定 ——

    @Test
    fun `han character classifies cjk`() {
        assertEquals(Kind.CJK, CharKind.classify('汉'.code))
        assertTrue(CharKind.isFullWidth('汉'.code))
    }

    @Test
    fun `ascii letter classifies latin and half width`() {
        assertEquals(Kind.LATIN, CharKind.classify('a'.code))
        assertTrue(CharKind.isHalfWidth('a'.code))
    }

    @Test
    fun `ascii digit classifies digit`() {
        assertEquals(Kind.DIGIT, CharKind.classify('5'.code))
    }

    @Test
    fun `full width digit still digit`() {
        assertEquals(Kind.DIGIT, CharKind.classify(0xFF15)) // ５
        assertTrue(CharKind.isFullWidth(0xFF15))
    }

    @Test
    fun `full width letter still latin`() {
        assertEquals(Kind.LATIN, CharKind.classify(0xFF21)) // Ａ
    }

    @Test
    fun `spaces ascii and ideographic classify space`() {
        assertEquals(Kind.SPACE, CharKind.classify(0x20))
        assertEquals(Kind.SPACE, CharKind.classify(0x3000))
    }

    @Test
    fun `punctuation classifies punct`() {
        assertEquals(Kind.PUNCT, CharKind.classify(0xFF0C)) // ，
        assertEquals(Kind.PUNCT, CharKind.classify(0x3002)) // 。
    }

    // —— SpacingRule 取值 ——

    @Test
    fun `cjk latin gets quarter em space`() {
        val gap = SpacingRule.spacing(Kind.CJK, Kind.LATIN, fontSize, Tier.QUARTER)
        assertEquals(25f, gap, 1e-6f)
    }

    @Test
    fun `cjk digit gets eighth em space`() {
        val gap = SpacingRule.spacing(Kind.CJK, Kind.DIGIT, fontSize)
        assertEquals(12.5f, gap, 1e-6f)
    }

    @Test
    fun `punctuation side adds no spacing`() {
        assertEquals(0f, SpacingRule.spacing(Kind.CJK, Kind.PUNCT, fontSize), 1e-6f)
        assertEquals(0f, SpacingRule.spacing(Kind.PUNCT, Kind.LATIN, fontSize), 1e-6f)
        assertEquals(0f, SpacingRule.spacing(Kind.LATIN, Kind.DIGIT, fontSize), 1e-6f)
    }

    // —— SpacingApply 序列长度 ——

    @Test
    fun `sequence length is char count minus one`() {
        val seq = SpacingApply.sequence("汉a5", fontSize)
        assertEquals(2, seq.size)
        assertEquals(25f, seq[0], 1e-6f) // 汉-a
        assertEquals(0f, seq[1], 1e-6f) // a-5
    }

    @Test
    fun `empty and single char yield empty sequence`() {
        assertEquals(0, SpacingApply.sequence("", fontSize).size)
        assertEquals(0, SpacingApply.sequence("汉", fontSize).size)
    }

    @Test
    fun `space adjacent yields zero in sequence`() {
        val seq = SpacingApply.sequence("汉 a", fontSize)
        assertEquals(0f, seq[0], 1e-6f)
        assertEquals(0f, seq[1], 1e-6f)
    }

    // —— SpacingClamp 保护 ——

    @Test
    fun `too small font adds no spacing`() {
        assertEquals(0f, SpacingClamp.apply(25f, fontSize = 8f), 1e-6f)
        assertTrue(SpacingClamp.isFontTooSmall(8f))
    }

    @Test
    fun `spacing capped at quarter em`() {
        val clamped = SpacingClamp.apply(40f, fontSize)
        assertEquals(25f, clamped, 1e-6f)
    }
}
