package io.legado.app.core.quote

import io.legado.app.core.quote.CitationField.AUTHOR
import io.legado.app.core.quote.CitationField.BOOK
import io.legado.app.core.quote.CitationField.CHAPTER
import io.legado.app.core.quote.CitationField.PROGRESS
import io.legado.app.core.quote.CitationRejectReason.EMPTY_BOOK
import io.legado.app.core.quote.CitationRejectReason.TEMPLATE_TOO_LONG
import io.legado.app.core.quote.CitationRejectReason.UNKNOWN_PLACEHOLDER
import io.legado.app.core.quote.CitationResult.Assembled
import io.legado.app.core.quote.CitationResult.Degraded
import io.legado.app.core.quote.CitationResult.Rejected
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QuoteCitationMachine] 引文出处标注状态机单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：全字段拼装；缺章节 / 进度 / 作者降级并逐项留痕；书名空白、
 * 未知占位符、模板超长封闭拒绝；同输入幂等；无占位符模板原样落串；重复占位符全部替换且
 * 已用字段去重；转义大括号落字面；中文标点原样保留；单字符书名可用；超长书名软截断；
 * 多缺失按模板首现序回报；事件入口与直调一致；未闭合括号按字面保留；未引用的空白字段
 * 不计缺失；纯空白视同缺失。每条用例标注「改坏哪条生产规则会让它红」。
 */
class QuoteCitationMachineTest {

    /** 默认夹具：四枚字段齐备，模板以顿号 / 间隔号连接。 */
    private fun fields(
        book: String = "红楼梦",
        chapter: String = "第三回",
        progress: String = "第3回 · 62%",
        author: String = "曹雪芹",
    ): CitationFields = CitationFields(book, chapter, progress, author)

    private val defaultTemplate: String = "《{book}》·{chapter}·{progress}·{author}"

    @Test
    fun `全字段拼装落完整出处串`() {
        // 红点：任一占位符未替换 / 落串顺序错位，成品串断言会红。
        val result = QuoteCitationMachine.assemble(defaultTemplate, fields())
        val assembled = result as Assembled
        assertEquals("《红楼梦》·第三回·第3回 · 62%·曹雪芹", assembled.text)
        assertEquals(listOf(BOOK, CHAPTER, PROGRESS, AUTHOR), assembled.usedFields)
        assertFalse(assembled.bookTruncated)
    }

    @Test
    fun `缺章节降级并回报缺失清单`() {
        // 红点：章节被静默留空且缺失清单为空，降级态 / 缺失断言会红。
        val result = QuoteCitationMachine.assemble(
            defaultTemplate,
            fields(chapter = ""),
        )
        val degraded = result as Degraded
        assertEquals("《红楼梦》··第3回 · 62%·曹雪芹", degraded.text)
        assertEquals(listOf(CHAPTER), degraded.missingFields)
    }

    @Test
    fun `缺进度降级并回报缺失清单`() {
        // 红点：进度缺失未进清单，成品串或缺失断言会红。
        val result = QuoteCitationMachine.assemble(
            defaultTemplate,
            fields(progress = ""),
        )
        val degraded = result as Degraded
        assertEquals("《红楼梦》·第三回··曹雪芹", degraded.text)
        assertEquals(listOf(PROGRESS), degraded.missingFields)
    }

    @Test
    fun `缺作者降级并回报缺失清单`() {
        // 红点：作者可选字段被当成成品态，降级断言会红。
        val result = QuoteCitationMachine.assemble(
            defaultTemplate,
            fields(author = ""),
        )
        val degraded = result as Degraded
        assertEquals("《红楼梦》·第三回·第3回 · 62%·", degraded.text)
        assertEquals(listOf(AUTHOR), degraded.missingFields)
    }

    @Test
    fun `书名空白拒绝`() {
        // 红点：空白书名被放行落串，拒绝态 / 原因码断言会红。
        val result = QuoteCitationMachine.assemble(defaultTemplate, fields(book = ""))
        val rejected = result as Rejected
        assertEquals(EMPTY_BOOK, rejected.reasonCode)
        assertTrue(rejected.reason.contains("书名"))
    }

    @Test
    fun `未知占位符拒绝并带回占位符名`() {
        // 红点：未知占位符被当成字面放行，拒绝态 / 占位符名断言会红。
        val result = QuoteCitationMachine.assemble("{book} · {translator}", fields())
        val rejected = result as Rejected
        assertEquals(UNKNOWN_PLACEHOLDER, rejected.reasonCode)
        assertEquals("translator", rejected.unknownPlaceholder)
        assertTrue(rejected.reason.contains("translator"))
    }

    @Test
    fun `模板超长拒绝`() {
        // 红点：超长模板被截断放行，拒绝态 / 上限断言会红。
        val longTemplate = "x".repeat(MAX_CITATION_TEMPLATE_LENGTH + 1)
        val result = QuoteCitationMachine.assemble(longTemplate, fields())
        val rejected = result as Rejected
        assertEquals(TEMPLATE_TOO_LONG, rejected.reasonCode)
        assertTrue(rejected.reason.contains(MAX_CITATION_TEMPLATE_LENGTH.toString()))
    }

    @Test
    fun `同一输入两次拼装结果幂等一致`() {
        // 红点：结果依赖哈希序或内部可变状态，两次结果逐字段不等会红。
        val first = QuoteCitationMachine.assemble(defaultTemplate, fields())
        val second = QuoteCitationMachine.assemble(defaultTemplate, fields())
        assertEquals(first, second)
    }

    @Test
    fun `模板无占位符原样输出`() {
        // 红点：纯字面模板被改动，成品串断言会红。
        val result = QuoteCitationMachine.assemble("此处无占位符", fields())
        val assembled = result as Assembled
        assertEquals("此处无占位符", assembled.text)
        assertTrue(assembled.usedFields.isEmpty())
    }

    @Test
    fun `占位符重复出现已用字段去重`() {
        // 红点：重复字段在已用清单里重复计数，清单断言会红。
        val result = QuoteCitationMachine.assemble("{book}《{book}》", fields())
        val assembled = result as Assembled
        assertEquals("红楼梦《红楼梦》", assembled.text)
        assertEquals(listOf(BOOK), assembled.usedFields)
    }

    @Test
    fun `转义双大括号落字面括号`() {
        // 红点：`{{` / `}}` 被当成占位符边界解析，字面串断言会红。
        val result = QuoteCitationMachine.assemble("作品：{{book}}", fields())
        val assembled = result as Assembled
        assertEquals("作品：{book}", assembled.text)
        assertTrue(assembled.usedFields.isEmpty())
    }

    @Test
    fun `中文顿号括号按模板原样保留`() {
        // 红点：分隔符被内核剥离或归一，标点断言会红。
        val result = QuoteCitationMachine.assemble(
            "【{book}】（{chapter}，{progress}）",
            fields(),
        )
        val assembled = result as Assembled
        assertEquals("【红楼梦】（第三回，第3回 · 62%）", assembled.text)
    }

    @Test
    fun `单字符书名照常拼装`() {
        // 红点：单字书名被误判空白或截断，成品串断言会红。
        val result = QuoteCitationMachine.assemble("{book}", fields(book = "易"))
        val assembled = result as Assembled
        assertEquals("易", assembled.text)
    }

    @Test
    fun `超长书名软截断并附省略号`() {
        // 红点：超长书名被静默丢尾无标记，或截断后越上限，长度 / 标记断言会红。
        val longBook = "甲".repeat(30)
        val result = QuoteCitationMachine.assemble("{book}", fields(book = longBook))
        val assembled = result as Assembled
        assertTrue(assembled.bookTruncated)
        assertEquals(MAX_CITATION_BOOK_TITLE_LENGTH, assembled.text.length)
        assertTrue(assembled.text.endsWith(CITATION_ELLIPSIS))
        assertEquals("甲".repeat(MAX_CITATION_BOOK_TITLE_LENGTH - 1), assembled.text.removeSuffix(CITATION_ELLIPSIS))
    }

    @Test
    fun `章节进度双缺失按模板首现序回报`() {
        // 红点：缺失清单顺序跟随枚举序而非模板序，清单断言会红。
        val result = QuoteCitationMachine.assemble(
            "{book}·{chapter}·{progress}·{author}",
            fields(chapter = "", progress = ""),
        )
        val degraded = result as Degraded
        assertEquals(listOf(CHAPTER, PROGRESS), degraded.missingFields)
        assertEquals("红楼梦···曹雪芹", degraded.text)
    }

    @Test
    fun `同一占位符多次出现全部替换不留残括号`() {
        // 红点：重复占位符有一处未替换，成品串残留花括号会红。
        val result = QuoteCitationMachine.assemble(
            "{book}摘录自{book}，见{chapter}",
            fields(),
        )
        val assembled = result as Assembled
        assertFalse(assembled.text.contains("{"))
        assertFalse(assembled.text.contains("}"))
        assertEquals("红楼梦摘录自红楼梦，见第三回", assembled.text)
    }

    @Test
    fun `事件入口与直调入口结果一致`() {
        // 红点：事件路径与直调路径口径分叉，相等断言会红。
        val event = CitationEvent.Assemble(defaultTemplate, fields())
        assertEquals(
            QuoteCitationMachine.assemble(defaultTemplate, fields()),
            QuoteCitationMachine.assembleEvent(event),
        )
    }

    @Test
    fun `未闭合大括号按字面保留不拒绝`() {
        // 红点：未闭合括号被误判未知占位符拒绝，成品态断言会红。
        val result = QuoteCitationMachine.assemble("残段 {book 结尾", fields())
        val assembled = result as Assembled
        assertEquals("残段 {book 结尾", assembled.text)
    }

    @Test
    fun `未被模板引用的空白作者不计缺失`() {
        // 红点：模板未引用的字段被塞进缺失清单，降级态断言会红。
        val result = QuoteCitationMachine.assemble(
            "{book}《{chapter}》",
            fields(author = ""),
        )
        val assembled = result as Assembled
        assertEquals("红楼梦《第三回》", assembled.text)
        assertTrue(assembled.usedFields.contains(BOOK))
    }

    @Test
    fun `纯空白章节视同缺失降级`() {
        // 红点：全角 / 半角空白章节被当成有值，降级断言会红。
        val result = QuoteCitationMachine.assemble(
            defaultTemplate,
            fields(chapter = "　 "),
        )
        val degraded = result as Degraded
        assertEquals(listOf(CHAPTER), degraded.missingFields)
    }
}
