package io.legado.app.core.quote

import io.legado.app.core.quote.QuoteCitationMarkerRejectReason.BOTH_MISSING
import io.legado.app.core.quote.QuoteCitationMarkerRejectReason.CHAPTER_NUMBER_INVALID
import io.legado.app.core.quote.QuoteCitationMarkerRejectReason.MARKER_TOO_LONG
import io.legado.app.core.quote.QuoteCitationMarkerRejectReason.PAGE_INVALID
import io.legado.app.core.quote.QuoteCitationMarkerRejectReason.TOO_MANY_MARKERS
import io.legado.app.core.quote.QuoteCitationMarkerResult.Formatted
import io.legado.app.core.quote.QuoteCitationMarkerResult.Rejected
import io.legado.app.core.quote.QuoteCitationSegmentKind.CHAPTER_NUMBER
import io.legado.app.core.quote.QuoteCitationSegmentKind.CHAPTER_TITLE
import io.legado.app.core.quote.QuoteCitationSegmentKind.PAGE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QuoteCitationFormatter] 引文页码与章节标记格式化状态机单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：全分段落串；无页码 / 无章节名按确定序省略；页码、章节序号非正
 * 封闭拒绝；定位双缺失拒绝；条数超上限拒绝；章节名超长拒绝；重复标记按首现序去重并计数；
 * 同输入幂等；事件入口与直调一致；多段按输入序稳定输出；分段顺序固定；空集落空成品清单；
 * 归一后逐字相同判重。每条用例标注「改坏哪条生产规则会让它红」。
 */
class QuoteCitationFormatterTest {

    /** 默认夹具：页码 12、章节序号 3、章节名「第三回」齐备。 */
    private fun marker(
        page: Int? = 12,
        chapterNumber: Int? = 3,
        chapterTitle: String = "第三回",
    ): QuoteCitationMarker = QuoteCitationMarker(page, chapterNumber, chapterTitle)

    @Test
    fun `全分段落完整标记串`() {
        // 红点：任一前缀 / 分段顺序 / 连接符落错，成品串或分段清单断言会红。
        val result = QuoteCitationFormatter.format(listOf(marker()))
        val formatted = result as Formatted
        assertEquals(1, formatted.markers.size)
        assertEquals("p.12 · 第3章 · 第三回", formatted.markers[0].text)
        assertEquals(listOf(PAGE, CHAPTER_NUMBER, CHAPTER_TITLE), formatted.markers[0].segments)
        assertEquals(0, formatted.duplicateCount)
        assertEquals(0, formatted.omittedTitles)
    }

    @Test
    fun `无页码省略页码段`() {
        // 红点：缺页码被补占位段或落空前缀，成品串 / 分段清单断言会红。
        val result = QuoteCitationFormatter.format(listOf(marker(page = null)))
        val formatted = result as Formatted
        assertEquals("第3章 · 第三回", formatted.markers[0].text)
        assertFalse(formatted.markers[0].segments.contains(PAGE))
    }

    @Test
    fun `无章节仅留页码段`() {
        // 红点：章节缺失被补「第0章」或空段，成品串断言会红。
        val result = QuoteCitationFormatter.format(
            listOf(marker(chapterNumber = null, chapterTitle = "")),
        )
        val formatted = result as Formatted
        assertEquals("p.12", formatted.markers[0].text)
        assertEquals(listOf(PAGE), formatted.markers[0].segments)
    }

    @Test
    fun `页码为零拒绝`() {
        // 红点：页码 0 被按首页兜底落串，拒绝态 / 原因码断言会红。
        val result = QuoteCitationFormatter.format(listOf(marker(page = 0)))
        val rejected = result as Rejected
        assertEquals(PAGE_INVALID, rejected.reasonCode)
        assertEquals(0, rejected.offendingIndex)
        assertTrue(rejected.reason.contains("页码"))
    }

    @Test
    fun `页码为负拒绝`() {
        // 红点：负页码被静默按 0 处理，拒绝态断言会红。
        val result = QuoteCitationFormatter.format(listOf(marker(page = -4)))
        val rejected = result as Rejected
        assertEquals(PAGE_INVALID, rejected.reasonCode)
        assertEquals(0, rejected.offendingIndex)
    }

    @Test
    fun `章节序号为负拒绝`() {
        // 红点：负章节序号被按首章兜底，拒绝态 / 原因码断言会红。
        val result = QuoteCitationFormatter.format(listOf(marker(chapterNumber = -1)))
        val rejected = result as Rejected
        assertEquals(CHAPTER_NUMBER_INVALID, rejected.reasonCode)
        assertTrue(rejected.reason.contains("章节序号"))
    }

    @Test
    fun `章节序号为零拒绝`() {
        // 红点：序号 0 被当成合法序号落「第0章」，拒绝态断言会红。
        val result = QuoteCitationFormatter.format(listOf(marker(chapterNumber = 0)))
        val rejected = result as Rejected
        assertEquals(CHAPTER_NUMBER_INVALID, rejected.reasonCode)
        assertEquals(0, rejected.offendingIndex)
    }

    @Test
    fun `章节名空白省略标题段并留痕`() {
        // 红点：空白章节名被补空段或不留痕，成品串 / 省略计数断言会红。
        val result = QuoteCitationFormatter.format(
            listOf(marker(chapterTitle = "　 ")),
        )
        val formatted = result as Formatted
        assertEquals("p.12 · 第3章", formatted.markers[0].text)
        assertFalse(formatted.markers[0].segments.contains(CHAPTER_TITLE))
        assertEquals(1, formatted.omittedTitles)
    }

    @Test
    fun `标记数超上限拒绝`() {
        // 红点：超条数被静默截断放行，拒绝态 / 上限断言会红。
        val tooMany = List(MAX_CITATION_MARKER_COUNT + 1) { marker() }
        val result = QuoteCitationFormatter.format(tooMany)
        val rejected = result as Rejected
        assertEquals(TOO_MANY_MARKERS, rejected.reasonCode)
        assertTrue(rejected.reason.contains(MAX_CITATION_MARKER_COUNT.toString()))
        assertEquals(null, rejected.offendingIndex)
    }

    @Test
    fun `重复标记去重保留首现序并计数`() {
        // 红点：重复条目重复落串或顺序跟随遍历序，清单条数 / 顺序 / 计数断言会红。
        val first = marker(page = 12, chapterNumber = 3, chapterTitle = "第三回")
        val second = marker(page = 20, chapterNumber = 5, chapterTitle = "第五回")
        val result = QuoteCitationFormatter.format(listOf(first, second, first))
        val formatted = result as Formatted
        assertEquals(2, formatted.markers.size)
        assertEquals(1, formatted.duplicateCount)
        assertEquals("p.12 · 第3章 · 第三回", formatted.markers[0].text)
        assertEquals("p.20 · 第5章 · 第五回", formatted.markers[1].text)
    }

    @Test
    fun `页码章节双缺失拒绝`() {
        // 红点：双缺失被放行落空串，拒绝态 / 原因码断言会红。
        val result = QuoteCitationFormatter.format(
            listOf(marker(page = null, chapterNumber = null, chapterTitle = "")),
        )
        val rejected = result as Rejected
        assertEquals(BOTH_MISSING, rejected.reasonCode)
        assertTrue(rejected.reason.contains("缺失"))
    }

    @Test
    fun `章节名超长拒绝`() {
        // 红点：超长章节名被前缀截断放行，拒绝态 / 上限断言会红。
        val longTitle = "甲".repeat(MAX_CITATION_MARKER_TEXT_LENGTH + 1)
        val result = QuoteCitationFormatter.format(listOf(marker(chapterTitle = longTitle)))
        val rejected = result as Rejected
        assertEquals(MARKER_TOO_LONG, rejected.reasonCode)
        assertTrue(rejected.reason.contains(MAX_CITATION_MARKER_TEXT_LENGTH.toString()))
    }

    @Test
    fun `同输入两次格式化幂等一致`() {
        // 红点：结果依赖哈希序或内部可变状态，两次结果逐字段不等会红。
        val input = listOf(marker(), marker(page = 20, chapterNumber = 5, chapterTitle = "第五回"))
        assertEquals(QuoteCitationFormatter.format(input), QuoteCitationFormatter.format(input))
    }

    @Test
    fun `事件入口与直调入口结果一致`() {
        // 红点：事件路径与直调路径口径分叉，相等断言会红。
        val input = listOf(marker())
        val event = QuoteCitationMarkerEvent.Format(input)
        assertEquals(QuoteCitationFormatter.format(input), QuoteCitationFormatter.formatEvent(event))
    }

    @Test
    fun `多段标记按输入序稳定输出`() {
        // 红点：输出顺序跟随枚举序或哈希序，清单顺序断言会红。
        val a = marker(page = 1, chapterNumber = 1, chapterTitle = "第一回")
        val b = marker(page = 9, chapterNumber = 9, chapterTitle = "第九回")
        val c = marker(page = 5, chapterNumber = 5, chapterTitle = "第五回")
        val result = QuoteCitationFormatter.format(listOf(a, b, c))
        val formatted = result as Formatted
        assertEquals(listOf("p.1 · 第1章 · 第一回", "p.9 · 第9章 · 第九回", "p.5 · 第5章 · 第五回"),
            formatted.markers.map { it.text })
    }

    @Test
    fun `章节名恰好上限长度放行`() {
        // 红点：边界长度被误判超长拒绝，成品态断言会红。
        val title = "甲".repeat(MAX_CITATION_MARKER_TEXT_LENGTH)
        val result = QuoteCitationFormatter.format(listOf(marker(chapterTitle = title)))
        val formatted = result as Formatted
        assertEquals(MAX_CITATION_MARKER_TEXT_LENGTH, formatted.markers[0].chapterTitle.length)
    }

    @Test
    fun `拒绝回带触发下标`() {
        // 红点：拒绝分支不带出错下标，定位断言会红。
        val good = marker()
        val bad = marker(page = -1)
        val result = QuoteCitationFormatter.format(listOf(good, bad))
        val rejected = result as Rejected
        assertEquals(PAGE_INVALID, rejected.reasonCode)
        assertEquals(1, rejected.offendingIndex)
    }

    @Test
    fun `分段顺序页码先于章节序号先于章节名`() {
        // 红点：分段顺序被调换，分段清单断言会红。
        val result = QuoteCitationFormatter.format(listOf(marker()))
        val formatted = result as Formatted
        assertEquals(
            listOf(PAGE, CHAPTER_NUMBER, CHAPTER_TITLE),
            formatted.markers[0].segments,
        )
    }

    @Test
    fun `空标记集落空成品清单`() {
        // 红点：空集被误判拒绝或带空串成品，成品清单 / 计数断言会红。
        val result = QuoteCitationFormatter.format(emptyList())
        val formatted = result as Formatted
        assertTrue(formatted.markers.isEmpty())
        assertEquals(0, formatted.duplicateCount)
        assertEquals(0, formatted.omittedTitles)
    }

    @Test
    fun `首尾空白归一后逐字相同判重`() {
        // 红点：首尾空白未归一导致同一标记重复落串，去重计数 / 清单条数断言会红。
        val raw = marker(chapterTitle = " 第三回 ")
        val normalized = marker(chapterTitle = "第三回")
        val result = QuoteCitationFormatter.format(listOf(raw, normalized))
        val formatted = result as Formatted
        assertEquals(1, formatted.markers.size)
        assertEquals(1, formatted.duplicateCount)
    }
}
