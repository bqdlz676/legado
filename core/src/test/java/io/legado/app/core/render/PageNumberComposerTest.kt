package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PageNumberComposer] 页脚页码样式 / 位置合成单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：纯数字直出、比式成文、比式缺总页数拒绝、罗马 1 / 4 / 9 / 40 / 1994 标准减法式、
 * 罗马上限内 3999 可表示、罗马超上限拒绝、左中右三位置、页码 0 / 负数拒绝、位置未知拒绝、
 * 样式未知拒绝、模板空 / 超长 / 非法记号拒绝、幂等、单页文档、总页数小于页码拒绝、页码未就绪
 * 占位、大样本抽样合法域、事件序列确定序与收尾、阈值常量锚定。单测只写不跑，留 B 段云端 CI 执行。
 */
class PageNumberComposerTest {

    /** 构造一次请求；缺省纯数字、右落位、当前页 1、模板只含页码占位符。 */
    private fun request(
        style: PageNumberStyle? = PageNumberStyle.PLAIN,
        position: PageNumberPosition? = PageNumberPosition.RIGHT,
        page: Int? = 1,
        totalPages: Int? = null,
        template: String = PageNumberThresholds.TOKEN_PAGE,
    ): PageNumberRequest = PageNumberRequest(
        style = style,
        position = position,
        page = page,
        totalPages = totalPages,
        template = template,
    )

    /** 取已生成分支；类型不符即失败，等价类型断言。 */
    private fun rendered(state: PageNumberState): PageNumberState.Rendered =
        state as PageNumberState.Rendered

    /** 取已占位分支；类型不符即失败。 */
    private fun pending(state: PageNumberState): PageNumberState.Pending =
        state as PageNumberState.Pending

    /** 取拒绝分支；类型不符即失败。 */
    private fun rejected(state: PageNumberState): PageNumberState.Rejected =
        state as PageNumberState.Rejected

    @Test
    fun `纯数字样式页码直出阿拉伯数字`() {
        val state = PageNumberComposer.compose(request(page = 12))
        val rendered = rendered(state)
        assertEquals("12", rendered.text)
        assertEquals(PageNumberStyle.PLAIN, rendered.style)
        assertEquals(PageNumberPosition.RIGHT, rendered.position)
    }

    @Test
    fun `比式样式生成当前页斜杠总页数`() {
        val state = PageNumberComposer.compose(
            request(
                style = PageNumberStyle.RATIO,
                page = 7,
                totalPages = 30,
                template = "${PageNumberThresholds.TOKEN_PAGE}/${PageNumberThresholds.TOKEN_TOTAL}",
            ),
        )
        val rendered = rendered(state)
        assertEquals("7/30", rendered.text)
        assertEquals(PageNumberStyle.RATIO, rendered.style)
    }

    @Test
    fun `比式缺总页数拒绝`() {
        val state = PageNumberComposer.compose(
            request(
                style = PageNumberStyle.RATIO,
                page = 7,
                totalPages = null,
                template = "${PageNumberThresholds.TOKEN_PAGE}/${PageNumberThresholds.TOKEN_TOTAL}",
            ),
        )
        val rejected = rejected(state)
        assertEquals(PageNumberRejectReason.TOTAL_MISSING, rejected.reasonCode)
        assertTrue(rejected.reason.isNotEmpty())
    }

    @Test
    fun `罗马1为I`() {
        val state = PageNumberComposer.compose(request(style = PageNumberStyle.ROMAN, page = 1))
        assertEquals("I", rendered(state).text)
    }

    @Test
    fun `罗马4为IV减法式`() {
        val state = PageNumberComposer.compose(request(style = PageNumberStyle.ROMAN, page = 4))
        assertEquals("IV", rendered(state).text)
    }

    @Test
    fun `罗马9为IX减法式`() {
        val state = PageNumberComposer.compose(request(style = PageNumberStyle.ROMAN, page = 9))
        assertEquals("IX", rendered(state).text)
    }

    @Test
    fun `罗马40为XL减法式`() {
        val state = PageNumberComposer.compose(request(style = PageNumberStyle.ROMAN, page = 40))
        assertEquals("XL", rendered(state).text)
    }

    @Test
    fun `罗马1994为MCMXCIV标准写法`() {
        val state = PageNumberComposer.compose(request(style = PageNumberStyle.ROMAN, page = 1994))
        assertEquals("MCMXCIV", rendered(state).text)
    }

    @Test
    fun `罗马上限内3999可表示为MMMCMXCIX`() {
        val state = PageNumberComposer.compose(request(style = PageNumberStyle.ROMAN, page = 3999))
        assertEquals("MMMCMXCIX", rendered(state).text)
    }

    @Test
    fun `罗马超上限4000拒绝`() {
        val state = PageNumberComposer.compose(request(style = PageNumberStyle.ROMAN, page = 4000))
        val rejected = rejected(state)
        assertEquals(PageNumberRejectReason.ROMAN_OUT_OF_RANGE, rejected.reasonCode)
    }

    @Test
    fun `左中右三位置分别落位`() {
        for (position in PageNumberPosition.entries) {
            val state = PageNumberComposer.compose(request(position = position, page = 5))
            assertEquals(position, rendered(state).position)
        }
    }

    @Test
    fun `页码0拒绝`() {
        val state = PageNumberComposer.compose(request(page = 0))
        val rejected = rejected(state)
        assertEquals(PageNumberRejectReason.PAGE_NOT_POSITIVE, rejected.reasonCode)
    }

    @Test
    fun `负页码拒绝`() {
        val state = PageNumberComposer.compose(request(page = -3))
        assertEquals(PageNumberRejectReason.PAGE_NOT_POSITIVE, rejected(state).reasonCode)
    }

    @Test
    fun `位置未知拒绝`() {
        val state = PageNumberComposer.compose(request(position = null))
        val rejected = rejected(state)
        assertEquals(PageNumberRejectReason.POSITION_UNKNOWN, rejected.reasonCode)
    }

    @Test
    fun `样式未知拒绝`() {
        val state = PageNumberComposer.compose(request(style = null))
        val rejected = rejected(state)
        assertEquals(PageNumberRejectReason.STYLE_UNKNOWN, rejected.reasonCode)
    }

    @Test
    fun `模板空拒绝`() {
        val state = PageNumberComposer.compose(request(template = ""))
        val rejected = rejected(state)
        assertEquals(PageNumberRejectReason.TEMPLATE_EMPTY, rejected.reasonCode)
    }

    @Test
    fun `模板超长拒绝`() {
        val longTemplate = PageNumberThresholds.TOKEN_PAGE + "章节标题前缀".repeat(4)
        val state = PageNumberComposer.compose(request(template = longTemplate))
        val rejected = rejected(state)
        assertEquals(PageNumberRejectReason.TEMPLATE_TOO_LONG, rejected.reasonCode)
    }

    @Test
    fun `模板非法占位符拒绝`() {
        val state = PageNumberComposer.compose(request(template = "{章节}"))
        val rejected = rejected(state)
        assertEquals(PageNumberRejectReason.TEMPLATE_MALFORMED, rejected.reasonCode)
    }

    @Test
    fun `幂等重复合成状态与事件逐项相等`() {
        val req = request(
            style = PageNumberStyle.RATIO,
            page = 12,
            totalPages = 48,
            template = "${PageNumberThresholds.TOKEN_PAGE}/${PageNumberThresholds.TOKEN_TOTAL}",
        )
        val first = PageNumberComposer.composeWithEvents(req)
        val second = PageNumberComposer.composeWithEvents(req)
        assertEquals(first.state, second.state)
        assertEquals(first.events, second.events)
    }

    @Test
    fun `单页文档比式1斜杠1`() {
        val state = PageNumberComposer.compose(
            request(
                style = PageNumberStyle.RATIO,
                page = 1,
                totalPages = 1,
                template = "${PageNumberThresholds.TOKEN_PAGE}/${PageNumberThresholds.TOKEN_TOTAL}",
            ),
        )
        assertEquals("1/1", rendered(state).text)
    }

    @Test
    fun `总页数小于页码拒绝`() {
        val state = PageNumberComposer.compose(
            request(
                style = PageNumberStyle.RATIO,
                page = 10,
                totalPages = 8,
                template = "${PageNumberThresholds.TOKEN_PAGE}/${PageNumberThresholds.TOKEN_TOTAL}",
            ),
        )
        val rejected = rejected(state)
        assertEquals(PageNumberRejectReason.TOTAL_LESS_THAN_PAGE, rejected.reasonCode)
    }

    @Test
    fun `页码未就绪落占位分支携带占位符`() {
        val state = PageNumberComposer.compose(request(page = null, position = PageNumberPosition.CENTER))
        val pending = pending(state)
        assertEquals(PageNumberThresholds.PENDING_PLACEHOLDER, pending.placeholder)
        assertEquals(PageNumberPosition.CENTER, pending.position)
    }

    @Test
    fun `大样本抽样合法域文本确定`() {
        for (page in 1..200) {
            val plain = PageNumberComposer.compose(request(page = page))
            assertEquals(page.toString(), rendered(plain).text)
        }
        val romanSamples = mapOf(5 to "V", 50 to "L", 100 to "C", 500 to "D", 1000 to "M")
        for ((page, expected) in romanSamples) {
            val roman = PageNumberComposer.compose(request(style = PageNumberStyle.ROMAN, page = page))
            assertEquals(expected, rendered(roman).text)
        }
    }

    @Test
    fun `事件序列确定序末条为结论落定`() {
        val outcome = PageNumberComposer.composeWithEvents(request(page = 9))
        assertFalse(outcome.events.isEmpty())
        val last = outcome.events.last()
        assertTrue(last is PageNumberEvent.DecisionRecorded)
        assertEquals(outcome.state, (last as PageNumberEvent.DecisionRecorded).state)
        val again = PageNumberComposer.composeWithEvents(request(page = 9))
        assertEquals(outcome.events.map { it::class }, again.events.map { it::class })
    }

    @Test
    fun `阈值常量锚定`() {
        assertEquals(3999, PageNumberThresholds.ROMAN_MAX)
        assertEquals(24, PageNumberThresholds.MAX_TEMPLATE_CHARS)
        assertEquals("{页码}", PageNumberThresholds.TOKEN_PAGE)
        assertEquals("{总页数}", PageNumberThresholds.TOKEN_TOTAL)
    }
}
