package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FontFallbackChain] 字体回退链与字重 / 变体匹配单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：链序优先命中、主字体 / 回退1 / 回退N 层级、字重最近距离非严格相等、
 * 常规 / 斜体变体距离、多覆盖备选按链序、近似字替代标记、缺字方框不静默、替代字亦缺回落方框、
 * 空链 / 字重越界 / 覆盖表全缺 / 链长超上限 / 空串 NUL / 标识空白拒绝、确定性；每条用例标注
 * 「改坏哪条规则会红」。
 */
class FontFallbackChainTest {

    /** 取 Resolved 分支；非该态直接红，避免空断言。 */
    private fun resolved(result: FontFallbackResult): FontFallbackResult.Resolved {
        assertTrue(result is FontFallbackResult.Resolved)
        return result as FontFallbackResult.Resolved
    }

    /** 取 Substituted 分支；非该态直接红。 */
    private fun substituted(result: FontFallbackResult): FontFallbackResult.Substituted {
        assertTrue(result is FontFallbackResult.Substituted)
        return result as FontFallbackResult.Substituted
    }

    /** 取 Missing 分支；非该态直接红。 */
    private fun missing(result: FontFallbackResult): FontFallbackResult.Missing {
        assertTrue(result is FontFallbackResult.Missing)
        return result as FontFallbackResult.Missing
    }

    /** 取 InsufficientData 分支；非该态直接红。 */
    private fun insufficient(result: FontFallbackResult): FontFallbackResult.InsufficientData {
        assertTrue(result is FontFallbackResult.InsufficientData)
        return result as FontFallbackResult.InsufficientData
    }

    /** 造一个链上变体条目；覆盖字符由可变参传入，标识 / 字重 / 变体显式给出便于断言距离。 */
    private fun face(id: String, weight: Int, style: FontStyle, vararg chars: Char): FontFace =
        FontFace(fontId = id, weight = weight, style = style, coverage = chars.toSet())

    @Test
    fun `主字体命中返回主层级且备选为空`() {
        // 红点：链首覆盖者未被选中，或层级被判成回退，本断言红。
        val chain = listOf(face("serif-song", 400, FontStyle.Regular, '甲'))
        val result = resolved(FontFallbackChain.resolve('甲', 400, FontStyle.Regular, chain))
        assertEquals("serif-song", result.face.fontId)
        assertTrue(result.level is HitLevel.Primary)
        assertEquals("主字体", result.level.label)
        assertTrue(result.alternates.isEmpty())
        assertTrue(result.exactWeight)
        assertTrue(result.exactStyle)
        assertEquals(0, result.weightDelta)
        assertEquals(0, result.styleDelta)
    }

    @Test
    fun `主字体未覆盖回退一级命中`() {
        // 红点：主字体缺字时未落到链第 2 条，或层级名次判错，本断言红。
        val chain = listOf(
            face("serif-song", 400, FontStyle.Regular, '丁'),
            face("serif-hei", 700, FontStyle.Regular, '乙'),
        )
        val result = resolved(FontFallbackChain.resolve('乙', 400, FontStyle.Regular, chain))
        assertEquals("serif-hei", result.face.fontId)
        assertTrue(result.level is HitLevel.Fallback)
        assertEquals(1, (result.level as HitLevel.Fallback).rank)
        assertEquals("回退1", result.level.label)
    }

    @Test
    fun `回退 N 级命中记录对应名次`() {
        // 红点：第 3 条覆盖者的回退名次未记为 2，本断言红。
        val chain = listOf(
            face("f0", 400, FontStyle.Regular, '丁'),
            face("f1", 400, FontStyle.Regular, '戊'),
            face("f2", 400, FontStyle.Regular, '丙'),
        )
        val result = resolved(FontFallbackChain.resolve('丙', 400, FontStyle.Regular, chain))
        assertEquals("f2", result.face.fontId)
        assertTrue(result.level is HitLevel.Fallback)
        assertEquals(2, (result.level as HitLevel.Fallback).rank)
        assertEquals("回退2", result.level.label)
    }

    @Test
    fun `字重非精确仍承接并记录最近距离`() {
        // 红点：字重不等被拒绝成缺字 / 数据不足，或距离算成严格相等，本断言红。
        val chain = listOf(face("song", 400, FontStyle.Regular, '甲'))
        val result = resolved(FontFallbackChain.resolve('甲', 700, FontStyle.Regular, chain))
        assertEquals(300, result.weightDelta)
        assertFalse(result.exactWeight)
        assertEquals(0, result.styleDelta)
        assertTrue(result.exactStyle)
    }

    @Test
    fun `字重距离按绝对值取最近档`() {
        // 红点：距离带符号 / 取错方向，请求 600 对 400 应得 200，本断言红。
        val chain = listOf(face("song", 400, FontStyle.Regular, '甲'))
        val result = resolved(FontFallbackChain.resolve('甲', 600, FontStyle.Regular, chain))
        assertEquals(200, result.weightDelta)
        val heavy = resolved(FontFallbackChain.resolve('甲', 900, FontStyle.Regular, chain))
        assertEquals(500, heavy.weightDelta)
    }

    @Test
    fun `斜体请求由常规变体承接记变体差不拒绝`() {
        // 红点：跨变体被当成缺字，或变体差记成 0，本断言红。
        val chain = listOf(face("song", 400, FontStyle.Regular, '甲'))
        val result = resolved(FontFallbackChain.resolve('甲', 400, FontStyle.Italic, chain))
        assertEquals(1, result.styleDelta)
        assertFalse(result.exactStyle)
        assertEquals(0, result.weightDelta)
    }

    @Test
    fun `斜体精确变体命中记零变体差`() {
        // 红点：同变体被记成跨变体差，本断言红。
        val chain = listOf(face("song-italic", 400, FontStyle.Italic, '甲'))
        val result = resolved(FontFallbackChain.resolve('甲', 400, FontStyle.Italic, chain))
        assertEquals(0, result.styleDelta)
        assertTrue(result.exactStyle)
    }

    @Test
    fun `多字体覆盖按链序优先`() {
        // 红点：后位覆盖者压过链首，本断言红。
        val chain = listOf(
            face("first", 400, FontStyle.Regular, '甲'),
            face("second", 700, FontStyle.Regular, '甲'),
        )
        val result = resolved(FontFallbackChain.resolve('甲', 400, FontStyle.Regular, chain))
        assertEquals("first", result.face.fontId)
    }

    @Test
    fun `其余覆盖者按原链序记入备选清单`() {
        // 红点：备选丢失 / 次序被打乱，本断言红。
        val chain = listOf(
            face("first", 400, FontStyle.Regular, '甲'),
            face("second", 400, FontStyle.Regular, '甲'),
            face("third", 400, FontStyle.Regular, '甲'),
        )
        val result = resolved(FontFallbackChain.resolve('甲', 400, FontStyle.Regular, chain))
        assertEquals(listOf("second", "third"), result.alternates.map { it.fontId })
    }

    @Test
    fun `缺字走近似字替代并带替代标记`() {
        // 红点：替代字未被采用，或替代结果未标兜底层级 / 未记录替代落点，本断言红。
        val chain = listOf(
            face("first", 400, FontStyle.Regular, '丁'),
            face("second", 400, FontStyle.Regular, '乙'),
        )
        val result = substituted(
            FontFallbackChain.resolve('甲', 400, FontStyle.Regular, chain, substitutions = mapOf('甲' to '乙')),
        )
        assertEquals('乙', result.replacement)
        assertEquals("second", result.face?.fontId)
        assertTrue(result.level is HitLevel.LastResort)
        assertEquals("兜底", result.level.label)
        assertTrue(result.hostLevel is HitLevel.Fallback)
        assertTrue(result.reason.contains("替代"))
    }

    @Test
    fun `无替代字缺字返回方框标记不静默`() {
        // 红点：缺字被返回成空命中 / null，或方框标记丢失，本断言红。
        val chain = listOf(face("song", 400, FontStyle.Regular, '丁'))
        val result = missing(FontFallbackChain.resolve('甲', 400, FontStyle.Regular, chain))
        assertEquals('甲', result.ch)
        assertEquals(FontFallbackChain.TOFU_MARK, result.tofu)
        assertTrue(result.reason.isNotBlank())
        assertTrue(result.reason.contains("缺字"))
    }

    @Test
    fun `替代字亦未覆盖回落缺字方框`() {
        // 红点：替代字缺字被静默吞掉，或未回落方框分支，本断言红。
        val chain = listOf(face("song", 400, FontStyle.Regular, '丁'))
        val result = missing(
            FontFallbackChain.resolve('甲', 400, FontStyle.Regular, chain, substitutions = mapOf('甲' to '乙')),
        )
        assertEquals('甲', result.ch)
        assertEquals(FontFallbackChain.TOFU_MARK, result.tofu)
        assertTrue(result.reason.contains("近似字"))
    }

    @Test
    fun `层级标签覆盖主字体回退N兜底三档`() {
        // 红点：任一层级标签拼错 / 兜底档缺失，本断言红。
        assertEquals("主字体", HitLevel.Primary.label)
        assertEquals("回退1", HitLevel.Fallback(rank = 1).label)
        assertEquals("回退2", HitLevel.Fallback(rank = 2).label)
        assertEquals("兜底", HitLevel.LastResort.label)
    }

    @Test
    fun `字体链为空被显式拒绝`() {
        // 红点：空链被静默兜底成默认字体，本断言红。
        val result = insufficient(FontFallbackChain.resolve('甲', 400, FontStyle.Regular, emptyList()))
        assertTrue(result.reason.contains("链为空"))
    }

    @Test
    fun `字重越界被显式拒绝`() {
        // 红点：负字重 / 超 900 字重未在入口拦截，本断言红。
        val chain = listOf(face("song", 400, FontStyle.Regular, '甲'))
        val low = insufficient(FontFallbackChain.resolve('甲', 50, FontStyle.Regular, chain))
        assertTrue(low.reason.contains("越界"))
        val high = insufficient(FontFallbackChain.resolve('甲', 950, FontStyle.Regular, chain))
        assertTrue(high.reason.contains("越界"))
    }

    @Test
    fun `覆盖表全缺被显式拒绝`() {
        // 红点：全空覆盖集被猜成谁承接，本断言红。
        val chain = listOf(face("song", 400, FontStyle.Regular), face("hei", 700, FontStyle.Regular))
        val result = insufficient(FontFallbackChain.resolve('甲', 400, FontStyle.Regular, chain))
        assertTrue(result.reason.contains("覆盖表缺失"))
    }

    @Test
    fun `链长超上限被显式拒绝`() {
        // 红点：超长链被截断后静默取用，本断言红。
        val chain = (0..FontFallbackChain.MAX_CHAIN_LENGTH).map { index ->
            face("f$index", 400, FontStyle.Regular, '丁')
        }
        val result = insufficient(FontFallbackChain.resolve('甲', 400, FontStyle.Regular, chain))
        assertTrue(result.reason.contains("超上限"))
    }

    @Test
    fun `空串纯空白与 NUL 字符被显式拒绝`() {
        // 红点：空输入被造空白态 / NUL 被当成有效字符，本断言红。
        val chain = listOf(face("song", 400, FontStyle.Regular, '甲'))
        val empty = insufficient(FontFallbackChain.resolve("", 400, FontStyle.Regular, chain))
        assertTrue(empty.reason.contains("字符为空"))
        val blank = insufficient(FontFallbackChain.resolve("   \t\n", 400, FontStyle.Regular, chain))
        assertTrue(blank.reason.contains("字符为空"))
        val nul = insufficient(FontFallbackChain.resolve('\u0000', 400, FontStyle.Regular, chain))
        assertTrue(nul.reason.contains("字符为空"))
    }

    @Test
    fun `链条目标识空白被显式拒绝`() {
        // 红点：空白标识字体被放行参与承接，本断言红。
        val chain = listOf(face("   ", 400, FontStyle.Regular, '甲'))
        val result = insufficient(FontFallbackChain.resolve('甲', 400, FontStyle.Regular, chain))
        assertTrue(result.reason.contains("标识为空白"))
    }

    @Test
    fun `两次调用结论一致确定性`() {
        // 红点：命中层级 / 备选次序 / 距离受外部状态或遍历序影响，两次调用不一致即红。
        val chain = listOf(
            face("first", 400, FontStyle.Regular, '甲'),
            face("second", 700, FontStyle.Italic, '甲'),
        )
        val first = FontFallbackChain.resolve('甲', 500, FontStyle.Regular, chain)
        val second = FontFallbackChain.resolve('甲', 500, FontStyle.Regular, chain)
        assertEquals(first.toString(), second.toString())
        val missingFirst = FontFallbackChain.resolve('癸', 400, FontStyle.Regular, chain)
        val missingSecond = FontFallbackChain.resolve('癸', 400, FontStyle.Regular, chain)
        assertEquals(missingFirst.toString(), missingSecond.toString())
    }
}
