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
 * [QuoteCitationMachine] 出处标注状态机回归 pin2 契约测试（决策表钉既有行为；纯 JVM，
 * 只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把出处拼装公开入口的分支行为逐条钉死；类名前缀
 * QuotePin2 与 WB200 的 QuoteExcerptPin / QuoteDedupPin / QuoteWindowPin 系列区分。每条断言
 * 注释标注被 pin 的源码文件与行号；模板 / 书名长度上限沿用源码当前取值，源码常量无注释处注明
 * 「沿用既有实现，不新增口径」。
 *
 * 〔既有覆盖（普通单测，本件不重复功能描述）〕缺章节 / 进度 / 作者降级留痕、重复占位符去重、
 * 中文标点保留、未闭合括号按字面、未引用空白字段不计缺失、纯空白视同缺失、多缺失按首现序等。
 *
 * 〔本件补钉〕校验顺序前置闸（超长 → 未知占位 → 书名空白）、模板长度等值边界、未知占位名回带、
 * 转义双括号落字面、书名软截断标记与长度、事件入口与直调一致、同输入确定性。
 */
class QuotePin2CitationContractTest {

    /** 默认夹具：四枚字段齐备；模板以书名号与间隔号连接。 */
    private fun fields(
        book: String = "红楼梦",
        chapter: String = "第三回",
        progress: String = "第3回 · 62%",
        author: String = "曹雪芹",
    ): CitationFields = CitationFields(book, chapter, progress, author)

    private val defaultTemplate: String = "《{book}》·{chapter}·{progress}·{author}"

    // ---- 正常路径：全字段拼装 ----

    /** 四字段齐备落 Assembled：成品串、已用字段按模板首现序、书名未截断。 */
    @Test
    fun pin_assembled_normalPath() {
        // QuoteCitationMachine.kt:71-76 missingFields 为空 → Assembled(text, usedFields, bookTruncated)
        // QuoteCitationMachine.kt:184-187 有值字段落串并记入 used
        val assembled = QuoteCitationMachine.assemble(defaultTemplate, fields()) as Assembled
        assertEquals("《红楼梦》·第三回·第3回 · 62%·曹雪芹", assembled.text)
        assertEquals(listOf(BOOK, CHAPTER, PROGRESS, AUTHOR), assembled.usedFields)
        assertFalse(assembled.bookTruncated)
    }

    // ---- 降级分支：可缺字段缺失 ----

    /** 章节空白落 Degraded：占位符从成品省略，模板顿号原样保留，缺失清单按首现序回带。 */
    @Test
    fun pin_degraded_missingChapterKeepsSeparators() {
        // QuoteCitationMachine.kt:77-82 有缺失 → Degraded(text, missingFields, bookTruncated)
        // QuoteCitationMachine.kt:182-183 空白字段记 missing 并省略占位符
        val degraded = QuoteCitationMachine.assemble(defaultTemplate, fields(chapter = "")) as Degraded
        assertEquals("《红楼梦》··第3回 · 62%·曹雪芹", degraded.text)
        assertEquals(listOf(CHAPTER), degraded.missingFields)
        assertFalse(degraded.bookTruncated)
    }

    // ---- 拒绝分支：模板超长（等值边界） ----

    /** 模板恰 120 码元放行；超 1 码元落 TEMPLATE_TOO_LONG，整段拒绝不做前缀截断。 */
    @Test
    fun pin_reject_templateTooLong_boundary() {
        // QuoteCitationState.kt:29 MAX_CITATION_TEMPLATE_LENGTH = 120（沿用既有摘录长度先例，不新增口径）
        assertEquals(120, MAX_CITATION_TEMPLATE_LENGTH)
        // QuoteCitationMachine.kt:42-48 template.length > MAX → Rejected(TEMPLATE_TOO_LONG)，等值不触发
        val equal = QuoteCitationMachine.assemble("x".repeat(MAX_CITATION_TEMPLATE_LENGTH), fields())
        assertTrue(equal is Assembled)
        val over = QuoteCitationMachine.assemble(
            "x".repeat(MAX_CITATION_TEMPLATE_LENGTH + 1),
            fields(),
        ) as Rejected
        assertEquals(TEMPLATE_TOO_LONG, over.reasonCode)
        assertTrue(over.reason.contains(MAX_CITATION_TEMPLATE_LENGTH.toString()))
    }

    // ---- 拒绝分支：未知占位符 ----

    /** 四枚合法占位符之外的 `{translator}` 落 UNKNOWN_PLACEHOLDER，占位符名随结果回带。 */
    @Test
    fun pin_reject_unknownPlaceholderNameCarried() {
        // QuoteCitationMachine.kt:51-60 ParseOutcome.Unknown → Rejected(UNKNOWN_PLACEHOLDER, unknownPlaceholder)
        val rejected = QuoteCitationMachine.assemble("{book} · {translator}", fields()) as Rejected
        assertEquals(UNKNOWN_PLACEHOLDER, rejected.reasonCode)
        assertEquals("translator", rejected.unknownPlaceholder)
        assertTrue(rejected.reason.contains("translator"))
    }

    // ---- 拒绝分支：书名空白 + 校验顺序 ----

    /** 书名空白落 EMPTY_BOOK；校验顺序上未知占位闸先于身份闸，双问题仍落未知占位符。 */
    @Test
    fun pin_reject_emptyBookAndValidationOrder() {
        // QuoteCitationMachine.kt:62-67 fields.bookTitle.isBlank() → Rejected(EMPTY_BOOK)
        val rejected = QuoteCitationMachine.assemble(defaultTemplate, fields(book = "")) as Rejected
        assertEquals(EMPTY_BOOK, rejected.reasonCode)
        assertTrue(rejected.reason.contains("书名"))
        // QuoteCitationMachine.kt:51 未知占位闸在 :62 书名闸之前；首个失败即返回
        val bothBad = QuoteCitationMachine.assemble(
            "{book} · {translator}",
            fields(book = ""),
        ) as Rejected
        assertEquals(UNKNOWN_PLACEHOLDER, bothBad.reasonCode)
    }

    // ---- 转义大括号 ----

    /** 连续双写 `{{` / `}}` 落字面单括号，不参与占位符解析，已用字段为空。 */
    @Test
    fun pin_escapedBraces_renderLiteral() {
        // QuoteCitationMachine.kt:120-124 ESCAPED_OPEN → Literal('{')；:125-129 ESCAPED_CLOSE → Literal('}')
        val assembled = QuoteCitationMachine.assemble("作品：{{book}}", fields()) as Assembled
        assertEquals("作品：{book}", assembled.text)
        assertTrue(assembled.usedFields.isEmpty())
    }

    // ---- 书名软截断 ----

    /** 超长书名软截断到 24 码元并附省略号，截断标记随结果回带；不越上限、不静默丢尾。 */
    @Test
    fun pin_bookTitle_truncatedWithEllipsis() {
        // QuoteCitationState.kt:38 MAX_CITATION_BOOK_TITLE_LENGTH = 24；:41 CITATION_ELLIPSIS = "…"
        assertEquals(24, MAX_CITATION_BOOK_TITLE_LENGTH)
        // QuoteCitationMachine.kt:217-225 超长截到 room = 24 - 1 后附省略号，bookTruncated = true
        val assembled = QuoteCitationMachine.assemble(
            "{book}",
            fields(book = "甲".repeat(30)),
        ) as Assembled
        assertTrue(assembled.bookTruncated)
        assertEquals(MAX_CITATION_BOOK_TITLE_LENGTH, assembled.text.length)
        assertTrue(assembled.text.endsWith(CITATION_ELLIPSIS))
        assertEquals(
            "甲".repeat(MAX_CITATION_BOOK_TITLE_LENGTH - 1),
            assembled.text.removeSuffix(CITATION_ELLIPSIS),
        )
    }

    // ---- 事件入口与确定性 ----

    /** 事件入口与直调入口同口径，逐字段一致。 */
    @Test
    fun pin_eventEntry_matchesDirectCall() {
        // QuoteCitationMachine.kt:87-88 assembleEvent 拆给 assemble，复用同一校验与替换口径
        val event = CitationEvent.Assemble(defaultTemplate, fields())
        assertEquals(
            QuoteCitationMachine.assemble(defaultTemplate, fields()),
            QuoteCitationMachine.assembleEvent(event),
        )
    }

    /** 同输入两次拼装逐字段一致；纯函数，结果不依赖字段枚举序或哈希序。 */
    @Test
    fun pin_idempotent_sameResult() {
        // QuoteCitationMachine.kt:19 结果顺序只跟模板首现序有关；同输入两次调用逐字一致
        assertEquals(
            QuoteCitationMachine.assemble(defaultTemplate, fields()),
            QuoteCitationMachine.assemble(defaultTemplate, fields()),
        )
    }
}
