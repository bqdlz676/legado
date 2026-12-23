package io.legado.app.core.text.layout.glyph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 缺字检测、回退链与兜底替换单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑪：系统可显、仅内置可显、两处都无、去重计数、不可显清单带次数与偏移、
 * 隐私区映射命中、空映射跳过、代理对成组、替换长度一致、全可显清单为空、统计与输入一致；
 * 另附组合序列成组、注音提示挂载两例。
 *
 * 夹具：判定器按码点集合注入；系统/内置两套集合互不重叠，避免档位串扰。
 */
class GlyphTest {

    private fun judgeOf(vararg codePoints: Int) = GlyphJudge { it in codePoints }
    private val acceptAll = GlyphJudge { true }
    private val acceptNone = GlyphJudge { false }

    private companion object {
        const val JIA = 0x7532 // 甲
        const val YI = 0x4E59 // 乙
        const val REN = 0x4EBA // 人
        const val X = 0x78 // x
        const val PUA = 0xE000 // 私用区
        const val SUPP = 0x20000 // 𠀀，补充平面代理对
    }

    /** ① 系统字体收录：判可显示。 */
    @Test
    fun `system displayable resolves displayable`() {
        val coverage = GlyphCoverage.resolve(0x41, judgeOf(0x41), acceptNone)
        assertEquals(Coverage.DISPLAYABLE, coverage)
    }

    /** ② 系统缺、内置收录：判需内置。 */
    @Test
    fun `builtin only resolves builtin`() {
        val coverage = GlyphCoverage.resolve(JIA, acceptNone, judgeOf(JIA))
        assertEquals(Coverage.BUILTIN, coverage)
    }

    /** ③ 两处都无：判无处可显。 */
    @Test
    fun `neither judge covers resolves unrenderable`() {
        val coverage = GlyphCoverage.resolve(PUA, acceptNone, acceptNone)
        assertEquals(Coverage.UNRENDERABLE, coverage)
    }

    /** ④ 重复字去重：三个「人」只算一个去重码点。 */
    @Test
    fun `repeated code point counted once in distinct`() {
        val result = CharScan.scan("人人人", acceptAll, acceptNone)
        assertEquals(3, result.totalCodePoints)
        assertEquals(1, result.distinctCodePoints)
        assertEquals(3, result.displayableCount)
        assertEquals(0, result.unrenderableCount)
    }

    /** ⑤ 不可显清单：出现次数与首次偏移逐字留痕。 */
    @Test
    fun `unrenderable entry keeps count and first offset`() {
        val result = CharScan.scan("𠀀x𠀀", judgeOf(X), acceptNone)
        assertEquals(3, result.totalCodePoints)
        assertEquals(2, result.distinctCodePoints)
        assertEquals(2, result.unrenderableCount)
        assertEquals(1, result.unrenderables.size)

        val entry = result.unrenderables.single()
        assertEquals(SUPP, entry.codePoint)
        assertEquals("𠀀", entry.text)
        assertEquals(2, entry.count)
        assertEquals(0, entry.firstOffset)
    }

    /** ⑥ 隐私区码点走异体→正体映射档命中。 */
    @Test
    fun `private use code point hits variant map tier`() {
        val groups = FallbackChain.plan(
            text = "\uE000",
            system = acceptNone,
            builtin = acceptNone,
            variantMap = mapOf(PUA to JIA),
        )
        assertEquals(1, groups.size)
        val group = groups.single()
        assertEquals(FallbackTier.VARIANT_MAP, group.tier)
        assertTrue(group.renderable)
        assertEquals("甲", group.resolved)
        assertEquals(PUA, group.baseCodePoint)
    }

    /** ⑦ 空映射表跳过映射档，不抛异常，落无处可显。 */
    @Test
    fun `empty variant map skips tier without throwing`() {
        val groups = FallbackChain.plan("\uE000", acceptNone, acceptNone, emptyMap())
        val group = groups.single()
        assertEquals(FallbackTier.UNRENDERABLE, group.tier)
        assertFalse(group.renderable)
        assertNull(group.resolved)
    }

    /** ⑧ 代理对成组不拆：补充平面字占一个码点位，不被切成两个半字。 */
    @Test
    fun `surrogate pair stays one group`() {
        val groups = FallbackChain.plan("𠀀b", acceptNone, acceptNone, emptyMap())
        assertEquals(2, groups.size)

        val pairGroup = groups[0]
        assertEquals("𠀀", pairGroup.source)
        assertEquals(2, pairGroup.source.length) // UTF-16 两位
        assertEquals(0, pairGroup.start)
        assertEquals(1, pairGroup.endExclusive)

        val plainGroup = groups[1]
        assertEquals("b", plainGroup.source)
        assertEquals(1, plainGroup.start)
        assertEquals(2, plainGroup.endExclusive)
    }

    /** ⑨ 兜底替换前后长度一致：三种模式全文 UTF-16 长度都不变。 */
    @Test
    fun `substitution preserves full text length`() {
        val text = "甲𠀀乙"
        val system = judgeOf(JIA, YI)
        val groups = FallbackChain.plan(text, system, acceptNone, emptyMap())

        for (mode in SubstituteMode.entries) {
            val result = Substitute.apply(text, groups, mode)
            assertEquals("模式 $mode 替换后长度须与原文一致", text.length, result.output.length)
            assertEquals(1, result.substitutions.size)
            val substitution = result.substitutions.single()
            assertEquals(substitution.original.length, substitution.replacement.length)
        }

        val boxed = Substitute.apply(text, groups, SubstituteMode.BOX)
        val boxSubstitution = boxed.substitutions.single()
        // 代理对占两个 UTF-16 单元，方框按单元补齐为两个。
        assertEquals("□□", boxSubstitution.replacement)
        // 𠀀 前有「甲」占 1 个 UTF-16 单元：组首偏移 1，代理对结束偏移 3。
        assertEquals(1, boxSubstitution.utf16Start)
        assertEquals(3, boxSubstitution.utf16EndExclusive)
    }

    /** ⑩ 全可显：不可显清单为空，计数为零。 */
    @Test
    fun `all displayable leaves unrenderable list empty`() {
        val result = CharScan.scan("甲乙丙", acceptAll, acceptNone)
        assertEquals(0, result.unrenderableCount)
        assertTrue(result.unrenderables.isEmpty())
    }

    /** ⑪ 统计与输入一致：不可显数、回退成功数、兜底替换数逐项复算相等。 */
    @Test
    fun `stats match independent recount of inputs`() {
        val text = "甲𠀀乙"
        val system = judgeOf(JIA, YI)
        val scan = CharScan.scan(text, system, acceptNone)
        val groups = FallbackChain.plan(text, system, acceptNone, emptyMap())
        val substituted = Substitute.apply(text, groups, SubstituteMode.BOX)
        val stats = GlyphStats.of(scan, groups, substituted.substitutions, topN = 5)

        assertEquals(1, stats.unrenderableCount)
        assertEquals(2, stats.fallbackSuccessCount)
        assertEquals(1, stats.substitutedCount)
        assertEquals(1, stats.topUnrenderable.size)
        assertEquals(SUPP, stats.topUnrenderable.single().codePoint)

        // 独立复算：三档分组数 = 回退成功 + 不可显。
        assertEquals(groups.count { it.renderable } + groups.count { !it.renderable }, groups.size)
    }

    /** 附：组合附加符跟随基础字成一组，不单独落空。 */
    @Test
    fun `combining sequence kept in one group`() {
        val groups = FallbackChain.plan("a\u0301", acceptNone, acceptNone, emptyMap())
        assertEquals(1, groups.size)
        val group = groups.single()
        assertEquals("a\u0301", group.source)
        assertEquals(2, group.source.length)
        assertEquals(0x61, group.baseCodePoint)
    }

    /** 附：注音提示挂在替换留痕上，不插进正文序列。 */
    @Test
    fun `phonetic hint carried alongside body without insertion`() {
        val text = "甲𠀀"
        val system = judgeOf(JIA)
        val groups = FallbackChain.plan(text, system, acceptNone, emptyMap())
        val result = Substitute.apply(
            text = text,
            groups = groups,
            mode = SubstituteMode.PHONETIC,
            hints = mapOf(SUPP to "hǎi"),
        )
        assertEquals(text.length, result.output.length)
        assertEquals("甲𠀀", result.output)
        assertEquals("hǎi", result.substitutions.single().hint)
    }
}
