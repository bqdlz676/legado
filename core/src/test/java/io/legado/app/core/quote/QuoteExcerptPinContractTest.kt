package io.legado.app.core.quote

import io.legado.app.core.quote.ExcerptResult.Excerpted
import io.legado.app.core.quote.ExcerptResult.EmptySelection
import io.legado.app.core.quote.ExcerptResult.OutOfRange
import io.legado.app.core.quote.ExcerptResult.Rejected
import io.legado.app.core.quote.ExcerptResult.TooLong
import io.legado.app.core.quote.ReasonCode.INVALID_BOUNDS
import io.legado.app.core.quote.ReasonCode.SOURCE_INCOMPLETE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QuoteExcerptor] 引文摘取回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [QuoteExcerptor] / [QuoteExcerpt] 既有公开入口的
 * 分支行为逐条钉死：每条断言注释标注被 pin 的源码文件与行号；软上限 / 硬守卫上限沿用
 * [QuoteExcerptor] 当前取值，源码常量无注释处写「沿用既有实现，不新增口径」。
 *
 * 〔覆盖〕正常路径（单段摘取、出处回带）、边界值（硬守卫等值放行 / 超一字拒绝、软上限自定义档）、
 * 拒绝分支（出处缺失 / 几何非法 / 空选区 / 越界 / 纯空白标点）、校验顺序前置闸、空白归一、同输入幂等。
 */
class QuoteExcerptPinContractTest {

    /** 夹具：默认出处；书名非空即可通过身份闸。 */
    private fun source(bookTitle: String = "左传"): QuoteSourceInfo =
        QuoteSourceInfo(
            bookTitle = bookTitle,
            chapterTitle = "隐公元年",
            chapterIndex = 0,
            locator = "",
        )

    /** 夹具快捷摘取；选区默认覆盖全文。 */
    private fun excerpt(
        text: String,
        start: Int = 0,
        end: Int = text.length,
        src: QuoteSourceInfo = source(),
        maxChars: Int = QuoteExcerptor.MAX_EXCERPT_CHARS,
    ): ExcerptResult = QuoteExcerptor.excerpt(text, start, end, src, maxChars)

    // ---- 拒绝分支：校验顺序固定（QuoteExcerptor.kt:18-19 首个失败即返回） ----

    /** 书名为空白：身份闸先于几何闸拦下，落 Rejected(SOURCE_INCOMPLETE)。 */
    @Test
    fun pin_blankSource_rejectedSourceIncomplete() {
        // QuoteExcerptor.kt:68-73 source.bookTitle.isBlank() → Rejected(SOURCE_INCOMPLETE)
        val result = excerpt("缺书名正文", src = source(bookTitle = "   "))
        val rejected = result as Rejected
        assertEquals(SOURCE_INCOMPLETE, rejected.reasonCode)
        assertTrue(rejected.reason.isNotBlank())
    }

    /** 负偏移与起止倒挂：落 Rejected(INVALID_BOUNDS)，不静默归零 / 不倒序摘取。 */
    @Test
    fun pin_negativeAndInvertedBounds_rejectedInvalidBounds() {
        // QuoteExcerptor.kt:74-79 start<0 || end<0 || end<start → Rejected(INVALID_BOUNDS)
        val negative = excerpt("负偏移正文", start = -1, end = 5) as Rejected
        assertEquals(INVALID_BOUNDS, negative.reasonCode)
        val inverted = excerpt("逆序选区正文", start = 8, end = 2) as Rejected
        assertEquals(INVALID_BOUNDS, inverted.reasonCode)
    }

    /** 校验顺序：身份闸先于几何闸——书名空白且边界非法时仍落 SOURCE_INCOMPLETE。 */
    @Test
    fun pin_validationOrder_sourceCheckedBeforeBounds() {
        // QuoteExcerptor.kt:68 身份闸在 :74 几何闸之前；首个失败即返回，不走后续分支
        val result = excerpt("顺序校验正文", start = -3, end = 5, src = source(bookTitle = ""))
        val rejected = result as Rejected
        assertEquals(SOURCE_INCOMPLETE, rejected.reasonCode)
    }

    /** 起点等于终点：无选区长度，落 EmptySelection，不造空串成功片段。 */
    @Test
    fun pin_equalBounds_emptySelection() {
        // QuoteExcerptor.kt:80-82 end == start → EmptySelection
        val result = excerpt("任意正文", start = 5, end = 5)
        assertTrue(result is EmptySelection)
    }

    /** 选区落在正文长度之外：落 OutOfRange，不静默裁剪到正文以内。 */
    @Test
    fun pin_outOfRange_keepsContext() {
        // QuoteExcerptor.kt:83-85 start>text.length || end>text.length → OutOfRange(start, end, textLength)
        val text = "四个字符"
        val result = excerpt(text, start = 4, end = 5) as OutOfRange
        assertEquals(4, result.start)
        assertEquals(5, result.end)
        assertEquals(text.length, result.textLength)
    }

    /** 纯空白与包裹标点剥离后为空：落 EmptySelection，不进成功态。 */
    @Test
    fun pin_strippedOnlyPunctuation_emptySelection() {
        // QuoteExcerptor.kt:97-100 cleanSegment 剥首尾 / 归一后 filter 为空 → EmptySelection
        val result = excerpt("   。。「」　 ")
        assertTrue(result is EmptySelection)
    }

    // ---- 上限触顶：硬守卫等值放行、超一字整段拒绝 ----

    /** 硬守卫边界：原始选区恰为 HARD_MAX 放行进入软截断；超一字落 TooLong 整段拒绝。 */
    @Test
    fun pin_hardGuardBoundary_equalAllowed_overRejected() {
        // QuoteExcerptor.kt:88-94 raw.length > HARD_MAX_SELECTION_CHARS → TooLong（等值不触发）
        val equal = excerpt("字".repeat(QuoteExcerptor.HARD_MAX_SELECTION_CHARS)) as Excerpted
        assertTrue(equal.excerpt.truncated)
        val over = excerpt("字".repeat(QuoteExcerptor.HARD_MAX_SELECTION_CHARS + 1)) as TooLong
        assertEquals(QuoteExcerptor.HARD_MAX_SELECTION_CHARS + 1, over.requested)
        assertEquals(QuoteExcerptor.HARD_MAX_SELECTION_CHARS, over.limit)
    }

    // ---- 正常路径与归一 ----

    /** 自定义软上限：归一文本超 maxChars 截断并显式标 truncated，截断后长度不超上限。 */
    @Test
    fun pin_softCapCustomMaxChars_truncatedFlag() {
        // QuoteExcerptor.kt:106-111 plainText.length > maxChars → truncated = true 后 truncateTo 切到上限
        val text = "甲".repeat(30)
        val result = excerpt(text, maxChars = 10) as Excerpted
        assertTrue(result.excerpt.truncated)
        assertEquals(10, result.excerpt.plainText.length)
    }

    /** 换页符 / 全角空格等段内连续空白归一为单个半角空格，句内文字原样保留。 */
    @Test
    fun pin_formFeedFoldedToSingleSpace() {
        // QuoteExcerptor.kt:42 WHITESPACE_CHARS 含 '\f'；:188-203 normalizeInnerWhitespace 连续空白压成单个半角空格
        val result = excerpt("a\u000Cb") as Excerpted
        assertEquals("a b", result.excerpt.plainText)
    }

    // ---- 幂等 / 确定序 ----

    /** 同输入两次摘取逐字段一致：分段数、直文本、跨段 / 截断标记均相同。 */
    @Test
    fun pin_idempotent_sameFields() {
        // QuoteExcerptor.kt:18-19 校验顺序固定、纯函数；:122 Excerpted 快照只读
        val text = "确定性第一句\n确定性第二句"
        val first = excerpt(text) as Excerpted
        val second = excerpt(text) as Excerpted
        assertEquals(first.excerpt.plainText, second.excerpt.plainText)
        assertEquals(first.excerpt.segments.size, second.excerpt.segments.size)
        assertEquals(first.excerpt.crossParagraph, second.excerpt.crossParagraph)
        assertEquals(first.excerpt.truncated, second.excerpt.truncated)
    }

    // ---- 冻结常量（沿用既有实现，不新增口径） ----

    /** 两项阈值钉当前取值防漂移；取值先例见生产件 KDoc，本件不另立数字。 */
    @Test
    fun pin_frozenConstants() {
        // QuoteExcerptor.kt:30 MAX_EXCERPT_CHARS = 120（对齐 AnnotationExport.kt:27 既有先例）
        assertEquals(120, QuoteExcerptor.MAX_EXCERPT_CHARS)
        // QuoteExcerptor.kt:39 HARD_MAX_SELECTION_CHARS = 2000（兜底对齐 AnomalyLexicon.kt:166 先例）
        assertEquals(2000, QuoteExcerptor.HARD_MAX_SELECTION_CHARS)
    }
}
