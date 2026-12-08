package io.legado.app.core.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [HitSnippetCutter] 切窗与高亮裁决单测（纯 JVM，只用 org.junit，不引平台 / ui 类型）。 */
class HitSnippetCutterTest {

    private fun built(result: SnippetCutResult): SnippetCutResult.Built {
        assertEquals(true, result is SnippetCutResult.Built)
        return result as SnippetCutResult.Built
    }

    /** 长文夹具：无段界、无软标点，便于硬切口径断言。 */
    private fun longPlainBody(prefix: Int, hit: String, suffix: Int): String =
        "甲".repeat(prefix) + hit + "乙".repeat(suffix)

    @Test
    fun `空正文落不可受理`() {
        val result = HitSnippetCutter.cut(body = "", hits = listOf(HitOffset(0, 1)))
        assertEquals(true, result is SnippetCutResult.Unacceptable)
    }

    @Test
    fun `null 正文落不可受理`() {
        val result = HitSnippetCutter.cut(body = null, hits = listOf(HitOffset(0, 1)))
        assertEquals(true, result is SnippetCutResult.Unacceptable)
    }

    @Test
    fun `命中列表为空落 EmptyHits`() {
        val result = HitSnippetCutter.cut(body = "一段足够长的正文内容用于测试检索切窗", hits = emptyList())
        assertEquals(true, result is SnippetCutResult.EmptyHits)
    }

    @Test
    fun `窗宽为 0 落不可受理`() {
        val result = HitSnippetCutter.cut(
            body = "正文内容",
            hits = listOf(HitOffset(0, 2)),
            windowChars = 0,
        )
        assertEquals(true, result is SnippetCutResult.Unacceptable)
    }

    @Test
    fun `窗宽为负落不可受理`() {
        val result = HitSnippetCutter.cut(
            body = "正文内容",
            hits = listOf(HitOffset(0, 2)),
            windowChars = -3,
        )
        assertEquals(true, result is SnippetCutResult.Unacceptable)
    }

    @Test
    fun `合并阈值为负落不可受理`() {
        val result = HitSnippetCutter.cut(
            body = "正文内容",
            hits = listOf(HitOffset(0, 2)),
            mergeGapChars = -1,
        )
        assertEquals(true, result is SnippetCutResult.Unacceptable)
    }

    @Test
    fun `起始偏移为负落越界态`() {
        val result = HitSnippetCutter.cut(body = "正文内容甲乙丙", hits = listOf(HitOffset(-1, 2)))
        assertEquals(true, result is SnippetCutResult.OffsetOutOfRange)
        assertEquals(-1, (result as SnippetCutResult.OffsetOutOfRange).bad.start)
    }

    @Test
    fun `结束偏移超出正文长度落越界态`() {
        val result = HitSnippetCutter.cut(body = "正文内容", hits = listOf(HitOffset(2, 9)))
        assertEquals(true, result is SnippetCutResult.OffsetOutOfRange)
    }

    @Test
    fun `起止倒置落越界态`() {
        val result = HitSnippetCutter.cut(body = "正文内容甲乙丙", hits = listOf(HitOffset(5, 3)))
        assertEquals(true, result is SnippetCutResult.OffsetOutOfRange)
    }

    @Test
    fun `命中贴文首不给前省略号`() {
        val body = "命中词在开头后面跟着足够长的上下文内容用于填满测试窗口宽度"
        val hit = HitOffset(0, 3)
        val snippet = built(HitSnippetCutter.cut(body = body, hits = listOf(hit))).snippets.single()
        assertEquals(false, snippet.leadingEllipsis)
        assertEquals(0, snippet.sourceStart)
    }

    @Test
    fun `命中贴文末不给后省略号`() {
        val body = longPlainBody(40, "命中词", 0)
        val hitStart = body.length - 3
        val snippet = built(
            HitSnippetCutter.cut(body = body, hits = listOf(HitOffset(hitStart, body.length))),
        ).snippets.single()
        assertEquals(false, snippet.trailingEllipsis)
        assertEquals(body.length, snippet.sourceEnd)
    }

    @Test
    fun `居中窗口片段含命中词且高亮对齐`() {
        val body = longPlainBody(30, "命中词", 30)
        val hitStart = body.indexOf("命中词")
        val snippet = built(
            HitSnippetCutter.cut(body = body, hits = listOf(HitOffset(hitStart, hitStart + 3))),
        ).snippets.single()
        assertTrue(snippet.text.contains("命中词"))
        assertEquals(1, snippet.highlights.size)
        val hl = snippet.highlights.single()
        assertEquals(hitStart, hl.sourceStart)
        assertEquals(hitStart + 3, hl.sourceEnd)
        assertEquals(hl.sourceStart - snippet.sourceStart, hl.start)
        assertEquals(hl.sourceEnd - snippet.sourceStart, hl.end)
    }

    @Test
    fun `片段原文起止偏移可回身子串`() {
        val body = longPlainBody(40, "命中词", 40)
        val hitStart = body.indexOf("命中词")
        val snippet = built(
            HitSnippetCutter.cut(body = body, hits = listOf(HitOffset(hitStart, hitStart + 3))),
        ).snippets.single()
        assertTrue(snippet.sourceStart >= 0)
        assertTrue(snippet.sourceEnd <= body.length)
        assertEquals(body.substring(snippet.sourceStart, snippet.sourceEnd), snippet.text)
    }

    @Test
    fun `短段整段取走无省略无截断`() {
        val body = "短段内容藏着命中词就此结束"
        val hitStart = body.indexOf("藏着命中词")
        val snippet = built(
            HitSnippetCutter.cut(body = body, hits = listOf(HitOffset(hitStart, hitStart + 5))),
        ).snippets.single()
        assertEquals(true, snippet.wholeParagraph)
        assertEquals(false, snippet.leadingEllipsis)
        assertEquals(false, snippet.trailingEllipsis)
        assertEquals(false, snippet.truncatedByWindow)
        assertEquals(body, snippet.text)
    }

    @Test
    fun `长段硬切留截断痕并补省略号`() {
        val body = longPlainBody(100, "命中词", 100)
        val hitStart = body.indexOf("命中词")
        val snippet = built(
            HitSnippetCutter.cut(
                body = body,
                hits = listOf(HitOffset(hitStart, hitStart + 3)),
                windowChars = 30,
            ),
        ).snippets.single()
        assertEquals(true, snippet.truncatedByWindow)
        assertTrue(snippet.leadingEllipsis || snippet.trailingEllipsis)
        assertTrue(snippet.text.length <= 30)
    }

    @Test
    fun `同段相邻命中并成一条多段高亮`() {
        val body = "前文铺垫命中词一接着命中词二后面再补足够长的收尾内容撑过窗口宽度"
        val h1 = HitOffset(body.indexOf("命中词一"), body.indexOf("命中词一") + 4)
        val h2 = HitOffset(body.indexOf("命中词二"), body.indexOf("命中词二") + 4)
        val result = built(HitSnippetCutter.cut(body = body, hits = listOf(h1, h2)))
        assertEquals(1, result.snippets.size)
        val snippet = result.snippets.single()
        assertEquals(2, snippet.highlights.size)
        assertEquals(2, snippet.mergedHitCount)
    }

    @Test
    fun `跨段命中永不合并`() {
        val body = "第一段里藏着命中词一。\n第二段里藏着命中词二。"
        val h1 = HitOffset(body.indexOf("命中词一"), body.indexOf("命中词一") + 4)
        val h2 = HitOffset(body.indexOf("命中词二"), body.indexOf("命中词二") + 4)
        val result = built(HitSnippetCutter.cut(body = body, hits = listOf(h1, h2)))
        assertEquals(2, result.snippets.size)
        assertTrue(result.snippets.all { it.mergedHitCount == 1 })
    }

    @Test
    fun `句号软段界落刀在句号之后`() {
        val body = "铺垫句子。".repeat(12) + "这一句里藏着命中词往后再说几句收尾。" + "尾巴内容。".repeat(12)
        val hitStart = body.indexOf("藏着命中词")
        val lastPeriod = body.lastIndexOf("。", hitStart - 1)
        val snippet = built(
            HitSnippetCutter.cut(body = body, hits = listOf(HitOffset(hitStart, hitStart + 5))),
        ).snippets.single()
        assertEquals(lastPeriod + 1, snippet.sourceStart)
    }

    @Test
    fun `窗宽大于正文时整段取走`() {
        val body = "不长的一段正文藏着命中词收尾"
        val hitStart = body.indexOf("藏着命中词")
        val snippet = built(
            HitSnippetCutter.cut(
                body = body,
                hits = listOf(HitOffset(hitStart, hitStart + 5)),
                windowChars = 999,
            ),
        ).snippets.single()
        assertEquals(true, snippet.wholeParagraph)
        assertEquals(body, snippet.text)
    }

    @Test
    fun `重叠命中并成单个不重叠高亮`() {
        val body = "前文铺垫甲乙丙丁命中片段后续补足够长的收尾内容撑过测试窗口宽度"
        val h1 = HitOffset(6, 10)
        val h2 = HitOffset(8, 12)
        val snippet = built(
            HitSnippetCutter.cut(body = body, hits = listOf(h1, h2)),
        ).snippets.single()
        assertEquals(1, snippet.highlights.size)
        assertEquals(2, snippet.mergedHitCount)
        val hl = snippet.highlights.single()
        assertEquals(6, hl.sourceStart)
        assertEquals(12, hl.sourceEnd)
    }

    @Test
    fun `emoji 代理对不被刀口切开`() {
        val body = "前后铺垫内容😀中段藏着命中词后续铺垫文字补足窗口宽度余量"
        val emojiIndex = body.indexOf("😀")
        val hitStart = body.indexOf("藏着命中词")
        val snippet = built(
            HitSnippetCutter.cut(body = body, hits = listOf(HitOffset(hitStart, hitStart + 5))),
        ).snippets.single()
        assertTrue(snippet.text.contains("😀"))
        // 刀口不得落在高代理 emojiIndex 与低代理 emojiIndex+1 之间。
        assertFalse(snippet.sourceStart == emojiIndex + 1 && snippet.sourceEnd > emojiIndex)
        assertFalse(snippet.sourceStart <= emojiIndex && snippet.sourceEnd == emojiIndex + 1)
    }

    @Test
    fun `扩展区生僻字代理对完整保留`() {
        val body = "铺垫文字𠀀中段藏着命中词后续补足足够长的上下文内容撑过窗口"
        val rareIndex = body.indexOf("𠀀")
        val hitStart = body.indexOf("藏着命中词")
        val snippet = built(
            HitSnippetCutter.cut(body = body, hits = listOf(HitOffset(hitStart, hitStart + 5))),
        ).snippets.single()
        assertTrue(snippet.text.contains("𠀀"))
        assertFalse(snippet.sourceStart == rareIndex + 1 && snippet.sourceEnd > rareIndex)
    }

    @Test
    fun `全角标点原样保留在片段内`() {
        val body = "铺垫，转折；再起。藏着命中词：收尾、结束。"
        val hitStart = body.indexOf("藏着命中词")
        val snippet = built(
            HitSnippetCutter.cut(body = body, hits = listOf(HitOffset(hitStart, hitStart + 5))),
        ).snippets.single()
        assertTrue(snippet.text.contains("；"))
        assertTrue(snippet.text.contains("："))
    }

    @Test
    fun `CRLF 分段两段各成片段且片段不含回车`() {
        val body = "第一段铺垫内容藏着命中词一。\r\n第二段铺垫内容藏着命中词二。"
        val h1 = HitOffset(body.indexOf("命中词一"), body.indexOf("命中词一") + 4)
        val h2 = HitOffset(body.indexOf("命中词二"), body.indexOf("命中词二") + 4)
        val result = built(HitSnippetCutter.cut(body = body, hits = listOf(h1, h2)))
        assertEquals(2, result.snippets.size)
        assertTrue(result.snippets.none { it.text.contains('\r') })
    }

    @Test
    fun `靠前偏向命中在片段内更靠左`() {
        val body = longPlainBody(50, "命中词", 50)
        val hitStart = body.indexOf("命中词")
        val center = built(
            HitSnippetCutter.cut(
                body = body,
                hits = listOf(HitOffset(hitStart, hitStart + 3)),
                bias = HitBias.CENTER,
            ),
        ).snippets.single()
        val leading = built(
            HitSnippetCutter.cut(
                body = body,
                hits = listOf(HitOffset(hitStart, hitStart + 3)),
                bias = HitBias.LEADING,
            ),
        ).snippets.single()
        assertTrue(leading.highlights.single().start <= center.highlights.single().start)
    }

    @Test
    fun `百处连续命中全部高亮在界内`() {
        val filler = "文".repeat(300)
        val hits = (0 until 100).map { i ->
            val start = 2 + i * 2
            HitOffset(start, start + 1)
        }
        val result = built(HitSnippetCutter.cut(body = filler, hits = hits, windowChars = 60))
        assertTrue(result.snippets.isNotEmpty())
        result.snippets.forEach { snippet ->
            snippet.highlights.forEach { hl ->
                assertTrue(hl.start >= 0)
                assertTrue(hl.end > hl.start)
                assertTrue(hl.end <= snippet.text.length)
                assertTrue(hl.sourceStart >= 0)
                assertTrue(hl.sourceEnd <= filler.length)
            }
        }
    }

    @Test
    fun `同输入两次调用结果逐字段一致`() {
        val body = longPlainBody(40, "命中词", 40)
        val hitStart = body.indexOf("命中词")
        val hits = listOf(HitOffset(hitStart, hitStart + 3))
        val first = built(HitSnippetCutter.cut(body = body, hits = hits)).snippets.single()
        val second = built(HitSnippetCutter.cut(body = body, hits = hits)).snippets.single()
        assertEquals(first.text, second.text)
        assertEquals(first.sourceStart, second.sourceStart)
        assertEquals(first.sourceEnd, second.sourceEnd)
        assertEquals(first.highlights, second.highlights)
    }

    @Test
    fun `所有高亮区间互不重叠`() {
        val body = "前文命中词一中段命中词二尾段命中词三后面补足足够长的收尾上下文内容"
        val hits = listOf(
            HitOffset(body.indexOf("命中词一"), body.indexOf("命中词一") + 4),
            HitOffset(body.indexOf("命中词二"), body.indexOf("命中词二") + 4),
            HitOffset(body.indexOf("命中词三"), body.indexOf("命中词三") + 4),
        )
        val result = built(HitSnippetCutter.cut(body = body, hits = hits))
        result.snippets.forEach { snippet ->
            val ordered = snippet.highlights.sortedBy { it.start }
            ordered.zipWithNext().forEach { (a, b) ->
                assertTrue(a.end <= b.start)
            }
        }
    }
}
