package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SearchSnippetBuilder] 检索片段生成与高亮区间单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：居中上下文、章首补右、章末补左、多命中下标列、相邻合并计数、
 * 跨段切分与段界标记、超字数截断保留命中块、超条数截断报丢弃、五类非法输入显式拒绝、
 * 确定性；每条用例标注「改坏哪条规则会让它红」。
 */
class SearchSnippetBuilderTest {

    /** 占位字库：造等长确定性正文，避免字面字符与命中词混淆。 */
    private val unit = "甲乙丙丁戊己庚辛壬癸"

    /** 造指定长度的等长占位正文。 */
    private fun pad(length: Int): String =
        unit.repeat((length / unit.length) + 1).take(length)

    /** 取 Built 分支片段列表；非 Built 态直接红，避免空断言。 */
    private fun builtSnippets(result: SnippetResult): List<Snippet> {
        assertTrue(result is SnippetResult.Built)
        return (result as SnippetResult.Built).snippets
    }

    @Test
    fun `居中片段两侧各带上下文且高亮下标逐字对齐`() {
        // 红点：窗口未围绕命中展开，或片段内下标映射错位，子串与原文对不上，本断言红。
        val body = pad(60)
        val result = SearchSnippetBuilder.build(body, "戊己", listOf(SnippetHitRange(25, 27)), contextChars = 10)
        val snippet = builtSnippets(result).single()
        assertEquals(body.substring(15, 37), snippet.text)
        val hl = snippet.highlights.single()
        assertEquals(10, hl.snippetStart)
        assertEquals(12, hl.snippetEnd)
        assertEquals(25, hl.originalStart)
        assertEquals(27, hl.originalEnd)
        assertEquals(1, hl.mergedCount)
        assertEquals(body.substring(25, 27), snippet.text.substring(hl.snippetStart, hl.snippetEnd))
    }

    @Test
    fun `章首命中左侧不足从右侧补足`() {
        // 红点：左侧贴边未补偿右侧，片段起点停在负数被截成短窗，右侧上下文缺失，本断言红。
        val body = pad(30)
        val result = SearchSnippetBuilder.build(body, "甲乙", listOf(SnippetHitRange(0, 2)), contextChars = 10)
        val snippet = builtSnippets(result).single()
        // 章首左侧贴边不足 10 字，缺额由右侧补足：右窗延至 22（与章末左侧补足对称，见 KDoc 口径）。
        assertEquals(body.substring(0, 22), snippet.text)
        assertEquals(0, snippet.highlights.single().snippetStart)
        assertTrue(!snippet.leadingEllipsis)
    }

    @Test
    fun `章末命中右侧不足从左侧补足`() {
        // 红点：右侧贴边未补偿左侧，片段终点停在超出处被截，左侧上下文缺失，本断言红。
        val body = pad(30)
        val result = SearchSnippetBuilder.build(body, "壬癸", listOf(SnippetHitRange(28, 30)), contextChars = 10)
        val snippet = builtSnippets(result).single()
        assertEquals(body.substring(8, 30), snippet.text)
        assertEquals(20, snippet.highlights.single().snippetStart)
        assertTrue(!snippet.trailingEllipsis)
    }

    @Test
    fun `多个不相邻命中各自成段并带下标列表`() {
        // 红点：两个命中被并进同一片段，或第二条高亮下标丢失 / 错位，本断言红。
        val body = pad(50)
        val hits = listOf(SnippetHitRange(10, 12), SnippetHitRange(30, 32))
        val snippets = builtSnippets(SearchSnippetBuilder.build(body, "甲乙", hits, contextChars = 5))
        assertEquals(2, snippets.size)
        val first = snippets[0].highlights.single()
        assertEquals(10, first.originalStart)
        assertEquals(5, first.snippetStart)
        val second = snippets[1].highlights.single()
        assertEquals(30, second.originalStart)
        assertEquals(5, second.snippetStart)
    }

    @Test
    fun `相邻命中首尾相接合并为一个高亮区间并记次数`() {
        // 红点：相邻区间被拆成两段高亮，或并入条数记成 1，本断言红。
        val body = pad(30)
        val hits = listOf(SnippetHitRange(4, 6), SnippetHitRange(6, 8))
        val result = SearchSnippetBuilder.build(body, "甲乙", hits, contextChars = 10)
        assertTrue(result is SnippetResult.Merged)
        val merged = result as SnippetResult.Merged
        assertEquals(1, merged.merged)
        val hl = merged.snippets.single().highlights.single()
        assertEquals(2, hl.mergedCount)
        assertEquals(4, hl.snippetStart)
        assertEquals(8, hl.snippetEnd)
        assertEquals(body.substring(4, 8), merged.snippets.single().text.substring(hl.snippetStart, hl.snippetEnd))
    }

    @Test
    fun `跨段片段按段切分并记段落数`() {
        // 红点：跨段窗口被压成一段、段落数记成 1，或段间内容粘连，本断言红。
        val body = "一二三四五六七八九十\n甲乙丙丁戊己庚辛壬癸"
        val result = SearchSnippetBuilder.build(body, "七八", listOf(SnippetHitRange(7, 9)), contextChars = 5)
        val snippet = builtSnippets(result).single()
        assertEquals(2, snippet.paragraphCount)
        assertTrue(snippet.text.contains(SearchSnippetBuilder.PARAGRAPH_MARKER))
        val hl = snippet.highlights.single()
        assertEquals(body.substring(7, 9), snippet.text.substring(hl.snippetStart, hl.snippetEnd))
    }

    @Test
    fun `段界标记保留在拼接文本且第二段下标计入标记长度`() {
        // 红点：第二段命中下标未把段界标记长度计入偏移，高亮子串错位，本断言红。
        val body = "一二三四五六七八九十\n甲乙丙丁戊己庚辛壬癸"
        val result = SearchSnippetBuilder.build(body, "丁戊", listOf(SnippetHitRange(15, 17)), contextChars = 5)
        val snippet = builtSnippets(result).single()
        val markerAt = snippet.text.indexOf(SearchSnippetBuilder.PARAGRAPH_MARKER)
        assertTrue(markerAt > 0)
        val hl = snippet.highlights.single()
        // 第一段在窗内只留「十」一字，标记占 1 字，第二段偏移 = 标记后游标 + (命中 - 段首)。
        assertEquals(markerAt + 1 + (15 - 11), hl.snippetStart)
        assertEquals(body.substring(15, 17), snippet.text.substring(hl.snippetStart, hl.snippetEnd))
    }

    @Test
    fun `超字数上限截断保留命中块并标省略`() {
        // 红点：截断把命中词切掉，或省略标志未置位，本断言红。
        val body = pad(60)
        val result = SearchSnippetBuilder.build(
            body = body, query = "戊己", hits = listOf(SnippetHitRange(25, 27)),
            contextChars = 20, maxSnippetChars = 12,
        )
        assertTrue(result is SnippetResult.Truncated)
        val truncated = result as SnippetResult.Truncated
        val snippet = truncated.snippets.single()
        assertTrue(snippet.text.length <= 12)
        val hl = snippet.highlights.single()
        assertTrue(hl.snippetStart >= 0 && hl.snippetEnd <= snippet.text.length)
        assertEquals(body.substring(25, 27), snippet.text.substring(hl.snippetStart, hl.snippetEnd))
        assertTrue(snippet.leadingEllipsis || snippet.trailingEllipsis)
        assertTrue(truncated.reason.contains("字数"))
    }

    @Test
    fun `正文空返回 InsufficientData 不切片段`() {
        // 红点：空正文被静默兜底出空片段 Built，上层收不到数据不足分支，本断言红。
        val result = SearchSnippetBuilder.build("", "甲乙", listOf(SnippetHitRange(0, 1)))
        assertTrue(result is SnippetResult.InsufficientData)
        assertTrue((result as SnippetResult.InsufficientData).reason.contains("正文"))
    }

    @Test
    fun `命中词空白返回 InsufficientData`() {
        // 红点：空白查询被当成有效词出片段，本断言拿到 Built 即红。
        val result = SearchSnippetBuilder.build(pad(10), "   ", listOf(SnippetHitRange(0, 2)))
        assertTrue(result is SnippetResult.InsufficientData)
        assertTrue((result as SnippetResult.InsufficientData).reason.contains("命中词"))
    }

    @Test
    fun `上下文长度为 0 显式拒绝`() {
        // 红点：contextChars=0 被静默按默认长度出片段，本断言拿到 Built 即红。
        val result = SearchSnippetBuilder.build(pad(20), "甲乙", listOf(SnippetHitRange(5, 7)), contextChars = 0)
        assertTrue(result is SnippetResult.InsufficientData)
        assertTrue((result as SnippetResult.InsufficientData).reason.contains("上下文"))
    }

    @Test
    fun `命中下标越界返回 InsufficientData 并带定位原因`() {
        // 红点：越界下标被静默截断进片段，本断言拿到 Built / Merged 即红。
        val result = SearchSnippetBuilder.build(pad(10), "甲乙", listOf(SnippetHitRange(0, 11)))
        assertTrue(result is SnippetResult.InsufficientData)
        val reason = (result as SnippetResult.InsufficientData).reason
        assertTrue(reason.contains("超出正文长度"))
        assertTrue(reason.contains("11"))
    }

    @Test
    fun `相同输入两次调用结果一致确定性`() {
        // 红点：聚类 / 合并依赖哈希遍历序或可变状态，两次调用片段顺序或下标不一致，本断言红。
        val body = pad(50)
        val hits = listOf(SnippetHitRange(8, 10), SnippetHitRange(20, 22), SnippetHitRange(35, 37))
        val first = SearchSnippetBuilder.build(body, "甲乙", hits, contextChars = 6)
        val second = SearchSnippetBuilder.build(body, "甲乙", hits, contextChars = 6)
        assertEquals(first, second)
    }

    @Test
    fun `片段条数上限为 0 显式拒绝`() {
        // 红点：maxSnippets=0 被静默按默认上限出片段，本断言拿到 Built 即红。
        val result = SearchSnippetBuilder.build(pad(20), "甲乙", listOf(SnippetHitRange(5, 7)), maxSnippets = 0)
        assertTrue(result is SnippetResult.InsufficientData)
        assertTrue((result as SnippetResult.InsufficientData).reason.contains("条数上限"))
    }

    @Test
    fun `片段字数上限为 0 显式拒绝`() {
        // 红点：maxSnippetChars=0 被静默按默认字数出片段，本断言拿到 Built 即红。
        val result = SearchSnippetBuilder.build(pad(20), "甲乙", listOf(SnippetHitRange(5, 7)), maxSnippetChars = 0)
        assertTrue(result is SnippetResult.InsufficientData)
        assertTrue((result as SnippetResult.InsufficientData).reason.contains("字数上限"))
    }

    @Test
    fun `片段条数超上限截断并报出丢弃条数`() {
        // 红点：超上限静默截断不报丢弃条数，或保留条数不等于上限，本断言红。
        val body = pad(80)
        val hits = listOf(
            SnippetHitRange(5, 7), SnippetHitRange(25, 27),
            SnippetHitRange(45, 47), SnippetHitRange(65, 67),
        )
        val result = SearchSnippetBuilder.build(body, "甲乙", hits, contextChars = 3, maxSnippets = 2)
        assertTrue(result is SnippetResult.Truncated)
        val truncated = result as SnippetResult.Truncated
        assertEquals(2, truncated.snippets.size)
        assertTrue(truncated.reason.contains("丢弃 2"))
    }
}
