package io.legado.app.core.quote

import io.legado.app.core.quote.QuoteWindowResult.FullText
import io.legado.app.core.quote.QuoteWindowResult.Rejected
import io.legado.app.core.quote.QuoteWindowResult.TooLong
import io.legado.app.core.quote.QuoteWindowResult.Window
import io.legado.app.core.quote.WindowReason.EMPTY_INTERVAL
import io.legado.app.core.quote.WindowReason.INVALID_CAP
import io.legado.app.core.quote.WindowReason.INVERTED_BOUNDS
import io.legado.app.core.quote.WindowReason.OUT_OF_RANGE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QuoteWindowCutter] 引文窗口截取回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [QuoteWindowCutter] / [QuoteWindowState] 既有公开入口的
 * 分支行为逐条钉死：每条断言注释标注被 pin 的源码文件与行号；窗口上限 / 硬守卫沿用
 * [QuoteWindowCutter] 当前取值，源码常量无注释处写「沿用既有实现，不新增口径」。
 *
 * 〔覆盖〕正常路径（全文可容、居中双省略、贴尾单侧省略、句读边界回退）、边界值（上限等值放行 /
 * 超顶拒绝）、拒绝分支（上限非法 / 起止倒挂 / 空区间 / 越界）、超长守卫、同输入确定性。
 */
class QuoteWindowPinContractTest {

    /** 夹具快捷截取；上限默认 [QuoteWindowCutter.DEFAULT_WINDOW_CHARS]。 */
    private fun cut(
        text: String,
        hitStart: Int,
        hitEnd: Int,
        maxChars: Int = QuoteWindowCutter.DEFAULT_WINDOW_CHARS,
    ): QuoteWindowResult = QuoteWindowCutter.cut(text, hitStart, hitEnd, maxChars)

    // ---- 拒绝分支：校验顺序固定（QuoteWindowCutter.kt:30-31 首个失败即返回） ----

    /** 窗口上限为 0：落 Rejected(INVALID_CAP)，不静默兜底成默认档位。 */
    @Test
    fun pin_invalidCap_zero_rejected() {
        // QuoteWindowCutter.kt:76-81 maxChars <= 0 → Rejected(INVALID_CAP)
        val result = cut("任意正文", hitStart = 2, hitEnd = 4, maxChars = 0)
        val rejected = result as Rejected
        assertEquals(INVALID_CAP, rejected.reasonCode)
        assertTrue(rejected.reason.isNotBlank())
    }

    /** 窗口上限超硬守卫：落 Rejected(INVALID_CAP)，不按上限裁剪。 */
    @Test
    fun pin_invalidCap_overHard_rejected() {
        // QuoteWindowCutter.kt:76 maxChars > HARD_MAX_WINDOW_CHARS → Rejected(INVALID_CAP)
        // QuoteWindowCutter.kt:51 HARD_MAX_WINDOW_CHARS = 2000（兜底对齐 AnomalyLexicon.kt:166 先例）
        val result = cut("任意正文", hitStart = 2, hitEnd = 4, maxChars = 2001)
        val rejected = result as Rejected
        assertEquals(INVALID_CAP, rejected.reasonCode)
    }

    /** 上限等值硬守卫不触发拒绝：maxChars == 2000 走正常截取路径。 */
    @Test
    fun pin_invalidCap_equalHardAllowed_fullText() {
        // QuoteWindowCutter.kt:76 判定为 maxChars > HARD_MAX_WINDOW_CHARS（等值不触发）
        val text = "短文内容"
        val result = cut(text, hitStart = 2, hitEnd = 4, maxChars = QuoteWindowCutter.HARD_MAX_WINDOW_CHARS)
        assertTrue("等值硬守卫应放行，实得 $result", result is FullText)
    }

    /** 起止倒挂与负偏移：落 Rejected(INVERTED_BOUNDS)，区别于空区间 / 越界。 */
    @Test
    fun pin_invertedAndNegativeBounds_rejected() {
        // QuoteWindowCutter.kt:82-87 hitStart<0 || hitEnd<0 || hitEnd<hitStart → Rejected(INVERTED_BOUNDS)
        val inverted = cut("逆序命中正文", hitStart = 8, hitEnd = 2) as Rejected
        assertEquals(INVERTED_BOUNDS, inverted.reasonCode)
        val negative = cut("负偏移正文", hitStart = -1, hitEnd = 3) as Rejected
        assertEquals(INVERTED_BOUNDS, negative.reasonCode)
    }

    /** 命中起点等于终点：落 Rejected(EMPTY_INTERVAL)，无命中片段可居中。 */
    @Test
    fun pin_emptyInterval_rejected() {
        // QuoteWindowCutter.kt:88-93 hitStart == hitEnd → Rejected(EMPTY_INTERVAL)
        val result = cut("任意正文", hitStart = 5, hitEnd = 5) as Rejected
        assertEquals(EMPTY_INTERVAL, result.reasonCode)
    }

    /** 命中区间落在正文长度之外：落 Rejected(OUT_OF_RANGE)，不静默裁到章长以内。 */
    @Test
    fun pin_outOfRange_rejected() {
        // QuoteWindowCutter.kt:94-99 hitStart>text.length || hitEnd>text.length → Rejected(OUT_OF_RANGE)
        val result = cut("十个字正文", hitStart = 300, hitEnd = 301) as Rejected
        assertEquals(OUT_OF_RANGE, result.reasonCode)
    }

    /** 命中区间超长：落 TooLong 整段拒绝，留痕 requested / limit，不做前缀裁剪。 */
    @Test
    fun pin_tooLong_rejectedWithContext() {
        // QuoteWindowCutter.kt:102-108 hitLen > HARD_MAX_WINDOW_CHARS → TooLong(requested, limit, reason)
        val text = "字".repeat(QuoteWindowCutter.HARD_MAX_WINDOW_CHARS + 100)
        val result = cut(text, hitStart = 0, hitEnd = QuoteWindowCutter.HARD_MAX_WINDOW_CHARS + 1) as TooLong
        assertEquals(QuoteWindowCutter.HARD_MAX_WINDOW_CHARS + 1, result.requested)
        assertEquals(QuoteWindowCutter.HARD_MAX_WINDOW_CHARS, result.limit)
    }

    // ---- 正常路径 ----

    /** 全文可容：整段返回，前后均无省略号，回退量为 0。 */
    @Test
    fun pin_fullText_short_noEllipsis() {
        // QuoteWindowCutter.kt:110-120 text.length <= maxChars → FullText(无省略, fallbackChars=0)
        val text = "君子曰：颍考叔纯孝"
        val result = cut(text, hitStart = 2, hitEnd = 4) as FullText
        assertEquals(0, result.model.start)
        assertEquals(text.length, result.model.end)
        assertFalse(result.model.leadingEllipsis)
        assertFalse(result.model.trailingEllipsis)
        assertEquals(0, result.model.fallbackChars)
    }

    /** 长文本居中：窗口命中居中展开，前后双省略，窗口长度不超上限。 */
    @Test
    fun pin_centeredWindow_doubleEllipsisLengthCap() {
        // QuoteWindowCutter.kt:122-125 slack 两侧均分；:127-138 居中夹取；:148-149 双省略标志
        val text = "文".repeat(300)
        val result = cut(text, hitStart = 150, hitEnd = 151) as Window
        assertTrue(result.model.leadingEllipsis)
        assertTrue(result.model.trailingEllipsis)
        assertEquals(91, result.model.start)
        assertEquals(211, result.model.end)
        assertEquals(QuoteWindowCutter.DEFAULT_WINDOW_CHARS, result.model.length)
    }

    /** 命中贴近全文末：右侧余量不足时把让给左侧，终点收到全文末、后置省略关闭。 */
    @Test
    fun pin_hitNearEnd_trailingEllipsisOff_endAtTextEnd() {
        // QuoteWindowCutter.kt:133-136 end>text.length → start 左移、end 收到 text.length；:149 后置省略
        val text = "文".repeat(300)
        val result = cut(text, hitStart = 280, hitEnd = 290) as Window
        assertTrue(result.model.leadingEllipsis)
        assertFalse(result.model.trailingEllipsis)
        assertEquals(300, result.model.end)
    }

    /** 句读边界优先：左边界向内退到逗号之后落刀，回退量 > 0 并留痕。 */
    @Test
    fun pin_retreatToSentenceBreak_fallbackRecorded() {
        // QuoteWindowCutter.kt:140-143 retreatLeft / retreatRight；:159-167 左退到最近 ANY_BREAK 之后
        // QuoteWindowCutter.kt:54 SENTENCE_BREAK 含 '，'
        val text = "丁".repeat(30) + "，" + "丙".repeat(200)
        val result = cut(text, hitStart = 40, hitEnd = 41, maxChars = 30) as Window
        assertEquals(31, result.model.start)
        assertEquals('，', text[30])
        assertTrue(result.model.fallbackChars > 0)
    }

    // ---- 确定性 ----

    /** 同输入两次截取逐字段一致：起止、双省略标志、回退量均相同。 */
    @Test
    fun pin_idempotent_deterministicFields() {
        // QuoteWindowCutter.kt:30-31 校验顺序固定、纯函数；:145-151 model 只读封装
        val text = "确定性第一句，确定性第二句；确定性第三句。" + "甲".repeat(120)
        val first = cut(text, hitStart = 30, hitEnd = 32) as Window
        val second = cut(text, hitStart = 30, hitEnd = 32) as Window
        assertEquals(first.model.start, second.model.start)
        assertEquals(first.model.end, second.model.end)
        assertEquals(first.model.leadingEllipsis, second.model.leadingEllipsis)
        assertEquals(first.model.trailingEllipsis, second.model.trailingEllipsis)
        assertEquals(first.model.fallbackChars, second.model.fallbackChars)
    }

    // ---- 冻结常量（沿用既有实现，不新增口径） ----

    /** 两项阈值钉当前取值防漂移；取值先例见生产件 KDoc，本件不另立数字。 */
    @Test
    fun pin_frozenConstants() {
        // QuoteWindowCutter.kt:42 DEFAULT_WINDOW_CHARS = 120（对齐 AnnotationExport.kt:27 先例）
        assertEquals(120, QuoteWindowCutter.DEFAULT_WINDOW_CHARS)
        // QuoteWindowCutter.kt:51 HARD_MAX_WINDOW_CHARS = 2000（兜底对齐 AnomalyLexicon.kt:166 先例）
        assertEquals(2000, QuoteWindowCutter.HARD_MAX_WINDOW_CHARS)
    }
}
