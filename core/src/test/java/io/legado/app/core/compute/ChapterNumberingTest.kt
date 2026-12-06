package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ChapterNumbering] 标题层级与编号归一单测（纯 JVM，只用 org.junit，不引 Android / ui）。
 * 覆盖中文 / 阿拉伯 / 罗马 / 无编号、混合拆父子、断号不重排、序 / 跋 / 外传归位、四级映射、
 * 同序并列、空白拒绝、深度越界、解析失败、空表、确定性；每条用例标注改坏哪条规则会红。
 */
class ChapterNumberingTest {

    /** 取 Parsed 分支；非 Parsed 态直接红，避免空断言。 */
    private fun asParsed(r: ChapterNumbering.ChapterNumberingResult): ChapterNumbering.ChapterNumberingResult.Parsed {
        assertTrue(r is ChapterNumbering.ChapterNumberingResult.Parsed)
        return r as ChapterNumbering.ChapterNumberingResult.Parsed
    }

    /** 取 Gapped 分支；非 Gapped 态直接红。 */
    private fun asGapped(r: ChapterNumbering.ChapterNumberingResult): ChapterNumbering.ChapterNumberingResult.Gapped {
        assertTrue(r is ChapterNumbering.ChapterNumberingResult.Gapped)
        return r as ChapterNumbering.ChapterNumberingResult.Gapped
    }

    /** 取 Ambiguous 分支；非歧义态直接红。 */
    private fun asAmbiguous(r: ChapterNumbering.ChapterNumberingResult): ChapterNumbering.ChapterNumberingResult.Ambiguous {
        assertTrue(r is ChapterNumbering.ChapterNumberingResult.Ambiguous)
        return r as ChapterNumbering.ChapterNumberingResult.Ambiguous
    }

    /** 取 InsufficientData 分支；非数据不足态直接红。 */
    private fun asInsufficient(r: ChapterNumbering.ChapterNumberingResult): ChapterNumbering.ChapterNumberingResult.InsufficientData {
        assertTrue(r is ChapterNumbering.ChapterNumberingResult.InsufficientData)
        return r as ChapterNumbering.ChapterNumberingResult.InsufficientData
    }

    @Test
    fun `中文数字序号识别为中文记法并归一层级`() {
        // 红点：记法判成阿拉伯 / 罗马，或序号解析错值，scheme 与 ordinal 断言红。
        val result = asParsed(ChapterNumbering.parse(listOf("第一章", "第二回", "第三卷")))
        assertEquals(ChapterNumbering.NumberingScheme.CHINESE_NUMERAL, result.scheme)
        assertEquals(listOf(1, 2, 3), result.titles.map { it.ordinal })
        assertEquals(ChapterNumbering.TitleKind.CHAPTER, result.titles[0].kind)
        assertEquals(ChapterNumbering.TitleKind.VOLUME, result.titles[2].kind)
        assertEquals(0, result.titles[2].level)
    }

    @Test
    fun `阿拉伯数字序号识别为阿拉伯记法`() {
        // 红点：纯数字被当中文数字，或序号截断，scheme / ordinal 断言红。
        // 3 → 12 跨缺号段，按 KDoc「断号留痕」落 Gapped；记法与序号在 titles 上对账。
        val result = asGapped(ChapterNumbering.parse(listOf("第3章", "第12回")))
        assertEquals(ChapterNumbering.NumberingScheme.ARABIC_NUMERAL, result.titles.first().scheme)
        assertEquals(listOf(3, 12), result.titles.map { it.ordinal })
    }

    @Test
    fun `罗马数字序号识别为罗马记法含减位写法`() {
        // 红点：IV 按直加算成 6，或记法判错，ordinal / scheme 断言红。
        val result = asParsed(ChapterNumbering.parse(listOf("第III回", "第IV章")))
        assertEquals(ChapterNumbering.NumberingScheme.ROMAN_NUMERAL, result.scheme)
        assertEquals(listOf(3, 4), result.titles.map { it.ordinal })
    }

    @Test
    fun `无编号标题归为纯文本且序号为空`() {
        // 红点：纯文本被硬塞序号或层级，ordinal / scheme / kind 断言红。
        val result = asParsed(ChapterNumbering.parse(listOf("大观园试才题对额", "葬花吟")))
        assertEquals(ChapterNumbering.NumberingScheme.NONE, result.scheme)
        assertTrue(result.titles.all { it.ordinal == null })
        assertTrue(result.titles.all { it.kind == ChapterNumbering.TitleKind.PLAIN })
        assertEquals(ChapterNumbering.NON_NUMBERED_LEVEL, result.titles[0].level)
    }

    @Test
    fun `卷一·第3章混合编号拆出父序号与子序号`() {
        // 红点：父子序号没拆开、父级记法丢失，parentOrdinal / parentScheme 断言红。
        val result = asParsed(ChapterNumbering.parse(listOf("卷一·第3章")))
        val title = result.titles.single()
        assertEquals(ChapterNumbering.TitleKind.CHAPTER, title.kind)
        assertEquals(3, title.ordinal)
        assertEquals(ChapterNumbering.NumberingScheme.ARABIC_NUMERAL, title.scheme)
        assertEquals(1, title.parentOrdinal)
        assertEquals(ChapterNumbering.NumberingScheme.CHINESE_NUMERAL, title.parentScheme)
    }

    @Test
    fun `同级断号标记缺号段且原序号不重排`() {
        // 红点：断号被顺延重排成 1、2，或缺号段漏记，ordinal / missingOrdinals 断言红。
        val result = asGapped(ChapterNumbering.parse(listOf("第一章", "第三章")))
        assertEquals(listOf(1, 3), result.titles.map { it.ordinal })
        val gap = result.gaps.single()
        // KDoc：afterOrdinal 为「之后缺号」的在册上一条序号；1 之后缺 2，故 afterOrdinal=1。
        assertEquals(1, gap.afterOrdinal)
        assertEquals(listOf(2), gap.missingOrdinals)
    }

    @Test
    fun `楔子与序言归为开篇非编号体裁`() {
        // 红点：序类被归成章目序号序列，kind / level / genreTag 断言红。
        val result = asParsed(ChapterNumbering.parse(listOf("楔子", "序言")))
        assertTrue(result.titles.all { it.kind == ChapterNumbering.TitleKind.PREFACE })
        assertTrue(result.titles.all { it.level == ChapterNumbering.NON_NUMBERED_LEVEL })
        assertEquals("楔子", result.titles[0].genreTag)
        assertEquals("序言", result.titles[1].genreTag)
        assertNull(result.titles[0].ordinal)
    }

    @Test
    fun `跋与后记归为收尾非编号体裁`() {
        // 红点：跋类被混进正文序号序列，kind / genreTag 断言红。
        val result = asParsed(ChapterNumbering.parse(listOf("跋", "后记")))
        assertTrue(result.titles.all { it.kind == ChapterNumbering.TitleKind.EPILOGUE })
        assertEquals("跋", result.titles[0].genreTag)
        assertEquals("后记", result.titles[1].genreTag)
    }

    @Test
    fun `外传归为旁支非编号体裁`() {
        // 红点：外传被当作正文章目参与序号序列，kind 断言红。
        val result = asParsed(ChapterNumbering.parse(listOf("外传 薛宝钗")))
        assertEquals(ChapterNumbering.TitleKind.SIDE, result.titles.single().kind)
        assertEquals("外传", result.titles.single().genreTag)
    }

    @Test
    fun `卷部章节四级层级依次映射标准层级`() {
        // 红点：层级挂错档（部 / 章 / 节错位），level / kind 断言红。
        val result = asParsed(ChapterNumbering.parse(listOf("卷一", "第一部", "第二章", "第三节")))
        assertEquals(
            listOf(ChapterNumbering.TitleKind.VOLUME, ChapterNumbering.TitleKind.PART,
                ChapterNumbering.TitleKind.CHAPTER, ChapterNumbering.TitleKind.SECTION),
            result.titles.map { it.kind },
        )
        assertEquals(listOf(0, 1, 2, 3), result.titles.map { it.level })
    }

    @Test
    fun `同序号两条并列保留并标记冲突`() {
        // 红点：并列第二条被丢弃、未标 parallel，或直接建成无冲突；kept 数 / parallel 断言红。
        val result = asAmbiguous(ChapterNumbering.parse(listOf("第二章 甄士隐", "第二章 贾雨村")))
        assertEquals(2, result.titles.size)
        assertTrue(result.titles[1].parallel)
        assertEquals(1, result.conflicts.size)
        assertTrue(result.conflicts.single().reason.contains("并列"))
    }

    @Test
    fun `空白标题整表拒绝落入数据不足`() {
        // 红点：空白行被静默跳过或兜底成纯文本，分支类型断言红。
        val result = asInsufficient(ChapterNumbering.parse(listOf("第一章", "   ")))
        assertTrue(result.reason.contains("空白"))
    }

    @Test
    fun `三段前缀链判层级深度越界落歧义`() {
        // 红点：三段前缀被截成两段静默默认，或落纯文本；分支与原因断言红。
        val result = asAmbiguous(ChapterNumbering.parse(listOf("卷一·部二·第三章")))
        assertEquals(1, result.conflicts.size)
        assertTrue(result.conflicts.single().reason.contains("层级深度越界"))
    }

    @Test
    fun `序号溢出整数范围解析失败落歧义`() {
        // 红点：溢出序号被截断兜底成某个整数，分支与原因断言红。
        val result = asAmbiguous(ChapterNumbering.parse(listOf("第999999999999章")))
        assertTrue(result.conflicts.single().reason.contains("解析失败"))
    }

    @Test
    fun `空标题表落入数据不足`() {
        // 红点：空表被当成建成空结果，分支类型断言红。
        val result = asInsufficient(ChapterNumbering.parse(emptyList()))
        assertTrue(result.reason.contains("为空"))
    }

    @Test
    fun `同输入两次解析结果确定性一致`() {
        // 红点：解析依赖顺序外的随机态 / 可变共享状态，两次结果不等。
        val input = listOf("卷一·第3章", "第二章 宝玉", "楔子", "跋")
        assertEquals(ChapterNumbering.parse(input), ChapterNumbering.parse(input))
    }
}
