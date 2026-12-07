package io.legado.app.core.cardpost

import io.legado.app.core.cardpost.colophon.ColophonBuilder
import io.legado.app.core.cardpost.colophon.ColophonInput
import io.legado.app.core.cardpost.colophon.ColophonResult
import io.legado.app.core.cardpost.colophon.ColophonRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ColophonBuilder] 落款拼接单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：三段拼接顺序、缺项跳过不留空档、空白折叠、日期反解
 * （含偏移跨日）、偏移越界分支、确定性；每条用例标注「改坏哪条规则会让它红」。
 */
class ColophonTest {

    companion object {
        /** 纪元零点：1970-01-01 00:00:00 UTC，作日期反解锚点。 */
        private const val EPOCH_MS: Long = 0L
    }

    private fun build(
        book: String = "红楼梦",
        chapter: String = "第一回",
        nowMs: Long = EPOCH_MS,
        offsetSeconds: Int = 0,
    ) = ColophonBuilder.build(ColophonInput(book, chapter), nowMs, offsetSeconds)

    private fun composed(result: ColophonResult): ColophonResult.Composed =
        result as ColophonResult.Composed

    @Test
    fun `三段齐全按书名章节日期顺序拼接`() {
        // 红点：段序颠倒或缺段，整串与角色列表断言会红。
        val result = build()
        assertTrue(result is ColophonResult.Composed)
        val composed = composed(result)
        assertEquals(3, composed.segments.size)
        assertEquals(ColophonRole.BOOK, composed.segments[0].role)
        assertEquals(ColophonRole.CHAPTER, composed.segments[1].role)
        assertEquals(ColophonRole.DATE, composed.segments[2].role)
        assertEquals("红楼梦 · 第一回 · 1970年1月1日", composed.text)
    }

    @Test
    fun `缺章节跳过不留空档不留悬空分隔符`() {
        // 红点：缺章节留空槽，整串出现双分隔符或尾部分隔符，文本断言会红。
        val composed = composed(build(chapter = ""))
        assertEquals(2, composed.segments.size)
        assertEquals("红楼梦 · 1970年1月1日", composed.text)
    }

    @Test
    fun `缺书名跳过章节与日期照常落列`() {
        // 红点：缺书名导致整段落款落空，段数与文本断言会红。
        val composed = composed(build(book = ""))
        assertEquals(2, composed.segments.size)
        assertEquals("第一回 · 1970年1月1日", composed.text)
    }

    @Test
    fun `书名章节皆空只保留日期段`() {
        // 红点：缺输入仍拼出空书名段，段数断言会红。
        val composed = composed(build(book = "", chapter = ""))
        assertEquals(1, composed.segments.size)
        assertEquals(ColophonRole.DATE, composed.segments[0].role)
        assertEquals("1970年1月1日", composed.text)
    }

    @Test
    fun `纯空白章节视同缺项跳过`() {
        // 红点：空白章节被当成有效段入列，段数断言会红。
        val composed = composed(build(chapter = "   \t "))
        assertEquals(2, composed.segments.size)
        assertTrue(composed.segments.none { it.role == ColophonRole.CHAPTER })
    }

    @Test
    fun `纪元零点零偏移反解为一九七零年一月一日`() {
        // 红点：日期反解偏移一日或月日错位，年月日断言会红。
        val composed = composed(build())
        assertEquals("1970年1月1日", composed.segments.last().text)
    }

    @Test
    fun `负偏移十二小时跨日落到一九六九年十二月三十一日`() {
        // 红点：偏移未参与日界折算，跨日断言会红。
        val composed = composed(build(offsetSeconds = -43_200))
        assertEquals("1969年12月31日", composed.segments.last().text)
    }

    @Test
    fun `正偏移十二小时仍落同一日本日`() {
        // 红点：正偏移被误判跨日，日期断言会红。
        val composed = composed(build(offsetSeconds = 43_200))
        assertEquals("1970年1月1日", composed.segments.last().text)
    }

    @Test
    fun `次日毫秒戳反解为一月二日`() {
        // 红点：日界整除错位，日期断言会红。
        val composed = composed(build(nowMs = 86_400_000L))
        assertEquals("1970年1月2日", composed.segments.last().text)
    }

    @Test
    fun `日期段恒为末段`() {
        // 红点：日期被插到书名 / 章节之前，末段角色断言会红。
        val composed = composed(build())
        assertEquals(ColophonRole.DATE, composed.segments.last().role)
    }

    @Test
    fun `偏移越界走数据不足分支不落半成品`() {
        // 红点：越界偏移被钳到默认时区硬拼，分支断言会红。
        val result = build(offsetSeconds = 999_999)
        assertTrue(result is ColophonResult.InsufficientData)
    }

    @Test
    fun `书名章节两端空白折叠后入列`() {
        // 红点：空白被带进落款文案，文本含前后空格，断言会红。
        val composed = composed(build(book = "  红楼梦  ", chapter = "  第一回 "))
        assertEquals("红楼梦", composed.segments[0].text)
        assertEquals("第一回", composed.segments[1].text)
    }

    @Test
    fun `同输入两次拼接逐位一致确定性可复现`() {
        // 红点：落款混入当前系统钟或随机顺序导致两次结果发散，相等断言会红。
        val input = ColophonInput("红楼梦", "第一回")
        assertEquals(
            ColophonBuilder.build(input, EPOCH_MS, 0),
            ColophonBuilder.build(input, EPOCH_MS, 0),
        )
    }
}
