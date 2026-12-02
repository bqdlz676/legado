package io.legado.app.ui.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卡片令牌绑定与尺寸判定单测（纯 JVM，不拉起 Compose 运行时）。
 *
 * 覆盖：12 类卡片各一例容纳态；标题两行截断、描述三行截断、出处一行截断；
 * 自然高超下限抬到下限；可用宽为零 / 为负；未知类型；全文为空；缺标题；
 * 版心宽非法；极端窄宽下字号档折算不崩；超该类最大高判溢出并留截断位置。
 * 样例全部为合成串，无语料种子依赖、无网络、无真实史实条目。
 */
class CardFitVerdictTest {

    private val generousWidth = 360f
    private val generousHeight = 400f

    // ─────────────────────────── 12 类卡片各一例容纳态 ───────────────────────────

    @Test
    fun `book card fits within generous viewport`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "bookshelf-book",
            title = "秋日琐记",
            desc = "作者小传",
            source = "十二万字",
            availableWidthDp = generousWidth,
            availableHeightDp = generousHeight,
        )
        assertTrue(verdict is CardFitVerdict.Fit)
        assertEquals("bookshelf-book", (verdict as CardFitVerdict.Fit).layout.binding.kind.specKey)
    }

    @Test
    fun `battle card fits within generous viewport`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "campaign-featured-row",
            title = "四渡赤水",
            desc = "一句战役概述",
            source = "战役副标题",
            availableWidthDp = generousWidth,
            availableHeightDp = generousHeight,
        )
        assertTrue(verdict is CardFitVerdict.Fit)
        assertEquals("campaign-featured-row", (verdict as CardFitVerdict.Fit).layout.binding.kind.specKey)
    }

    @Test
    fun `classic card fits within generous viewport`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "classic-vertical",
            title = "资治通鉴",
            desc = "北宋",
            source = "三百卷",
            availableWidthDp = generousWidth,
            availableHeightDp = generousHeight,
        )
        assertTrue(verdict is CardFitVerdict.Fit)
        assertEquals("classic-vertical", (verdict as CardFitVerdict.Fit).layout.binding.kind.specKey)
    }

    @Test
    fun `topic card fits within generous viewport`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "topic-bar",
            title = "长征典故",
            desc = "预览条目串",
            source = "",
            availableWidthDp = generousWidth,
            availableHeightDp = generousHeight,
        )
        assertTrue(verdict is CardFitVerdict.Fit)
        assertEquals("topic-bar", (verdict as CardFitVerdict.Fit).layout.binding.kind.specKey)
    }

    @Test
    fun `marx party card fits within generous viewport`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "marx-party-history",
            title = "马克思生平",
            desc = "副标题一行",
            source = "",
            availableWidthDp = generousWidth,
            availableHeightDp = generousHeight,
        )
        assertTrue(verdict is CardFitVerdict.Fit)
        assertEquals("marx-party-history", (verdict as CardFitVerdict.Fit).layout.binding.kind.specKey)
    }

    @Test
    fun `search result card fits within generous viewport`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "search-result",
            title = "检索命中书名",
            desc = "作者 · 年份",
            source = "本地来源",
            availableWidthDp = generousWidth,
            availableHeightDp = generousHeight,
        )
        assertTrue(verdict is CardFitVerdict.Fit)
        assertEquals("search-result", (verdict as CardFitVerdict.Fit).layout.binding.kind.specKey)
    }

    @Test
    fun `object index card fits within generous viewport`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "object-index-entry",
            title = "兵器名物",
            desc = "干将 · 莫邪 · 赤霄",
            source = "十二类",
            availableWidthDp = generousWidth,
            availableHeightDp = generousHeight,
        )
        assertTrue(verdict is CardFitVerdict.Fit)
        assertEquals("object-index-entry", (verdict as CardFitVerdict.Fit).layout.binding.kind.specKey)
    }

    @Test
    fun `object entry card fits within generous viewport`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "object-entry",
            title = "赤霄剑",
            desc = "一句话描述名物",
            source = "史记 · 高祖本纪",
            availableWidthDp = generousWidth,
            availableHeightDp = generousHeight,
        )
        assertTrue(verdict is CardFitVerdict.Fit)
        assertEquals("object-entry", (verdict as CardFitVerdict.Fit).layout.binding.kind.specKey)
    }

    @Test
    fun `relation node card fits within generous viewport`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "relation-node",
            title = "毛泽东",
            desc = "战友关系",
            source = "相关引文一句",
            availableWidthDp = generousWidth,
            availableHeightDp = generousHeight,
        )
        assertTrue(verdict is CardFitVerdict.Fit)
        assertEquals("relation-node", (verdict as CardFitVerdict.Fit).layout.binding.kind.specKey)
    }

    @Test
    fun `share card fits within generous viewport`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "share-excerpt",
            title = "选中文段一段",
            desc = "",
            source = "书名 · 日期",
            availableWidthDp = generousWidth,
            availableHeightDp = generousHeight,
        )
        assertTrue(verdict is CardFitVerdict.Fit)
        assertEquals("share-excerpt", (verdict as CardFitVerdict.Fit).layout.binding.kind.specKey)
    }

    @Test
    fun `empty state card fits within generous viewport`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "empty-state",
            title = "还没有书",
            desc = "去发现页看看",
            source = "",
            availableWidthDp = generousWidth,
            availableHeightDp = generousHeight,
        )
        assertTrue(verdict is CardFitVerdict.Fit)
        assertEquals("empty-state", (verdict as CardFitVerdict.Fit).layout.binding.kind.specKey)
    }

    @Test
    fun `setting row card fits within generous viewport`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "setting-row",
            title = "音效反馈",
            desc = "开启",
            source = "",
            availableWidthDp = generousWidth,
            availableHeightDp = generousHeight,
        )
        assertTrue(verdict is CardFitVerdict.Fit)
        assertEquals("setting-row", (verdict as CardFitVerdict.Fit).layout.binding.kind.specKey)
    }

    // ─────────────────────────── 行数截断：标题两行 / 描述三行 / 出处一行 ───────────────────────────

    @Test
    fun `title longer than two lines is capped at two shown lines`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "bookshelf-book",
            title = "一二三四五六",
            desc = "作者小传",
            source = "字数标注",
            availableWidthDp = 60f,
            availableHeightDp = generousHeight,
        )
        val fit = verdict as CardFitVerdict.Fit
        assertTrue(fit.layout.title.truncated)
        assertEquals(2, fit.layout.title.shownLines)
        assertEquals(2, fit.layout.title.shownChars)
        assertEquals(4, fit.layout.title.truncatedChars)
        assertFalse(fit.layout.desc.truncated)
        assertFalse(fit.layout.source.truncated)
    }

    @Test
    fun `description longer than three lines is capped at three shown lines`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "bookshelf-book",
            title = "书名",
            desc = "一二三四五六七八九十十一十二",
            source = "字数标注",
            availableWidthDp = 60f,
            availableHeightDp = generousHeight,
        )
        val fit = verdict as CardFitVerdict.Fit
        assertTrue(fit.layout.desc.truncated)
        assertEquals(3, fit.layout.desc.shownLines)
        assertEquals(9, fit.layout.desc.shownChars)
        assertEquals(5, fit.layout.desc.truncatedChars)
    }

    @Test
    fun `source longer than one line is capped at one shown line`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "object-entry",
            title = "名物名称",
            desc = "描述一句",
            source = "甲乙丙丁戊己庚",
            availableWidthDp = 60f,
            availableHeightDp = generousHeight,
        )
        val fit = verdict as CardFitVerdict.Fit
        assertTrue(fit.layout.source.truncated)
        assertEquals(1, fit.layout.source.shownLines)
        assertEquals(4, fit.layout.source.shownChars)
        assertEquals(3, fit.layout.source.truncatedChars)
    }

    // ─────────────────────────── 边界：抬下限 / 非法宽 / 未知类型 / 空文本 ───────────────────────────

    @Test
    fun `natural height below minimum is raised to floor height`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "setting-row",
            title = "音",
            desc = "值",
            source = "",
            availableWidthDp = generousWidth,
            availableHeightDp = generousHeight,
        )
        val fit = verdict as CardFitVerdict.Fit
        assertTrue(fit.raisedToFloor)
        assertEquals(48f, fit.finalHeightDp, 1e-6f)
    }

    @Test
    fun `zero available width is rejected as invalid width`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "bookshelf-book",
            title = "书名",
            desc = "描述",
            source = "出处",
            availableWidthDp = 0f,
            availableHeightDp = generousHeight,
        )
        val rejected = verdict as CardFitVerdict.Rejected
        assertEquals(RejectCode.InvalidWidth, rejected.code)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `negative available width is rejected as invalid width`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "bookshelf-book",
            title = "书名",
            desc = "描述",
            source = "出处",
            availableWidthDp = -12f,
            availableHeightDp = generousHeight,
        )
        val rejected = verdict as CardFitVerdict.Rejected
        assertEquals(RejectCode.InvalidWidth, rejected.code)
    }

    @Test
    fun `unknown kind key is rejected without default tier fallback`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "no-such-card-kind",
            title = "书名",
            desc = "描述",
            source = "出处",
            availableWidthDp = generousWidth,
            availableHeightDp = generousHeight,
        )
        val rejected = verdict as CardFitVerdict.Rejected
        assertEquals(RejectCode.UnknownKind, rejected.code)
        assertTrue(rejected.reason.contains("no-such-card-kind"))
    }

    @Test
    fun `blank text on all three slots is rejected as empty text`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "bookshelf-book",
            title = "   ",
            desc = "\t",
            source = "",
            availableWidthDp = generousWidth,
            availableHeightDp = generousHeight,
        )
        val rejected = verdict as CardFitVerdict.Rejected
        assertEquals(RejectCode.EmptyText, rejected.code)
    }

    @Test
    fun `blank title with non blank desc is rejected as missing title`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "bookshelf-book",
            title = "",
            desc = "仅有描述",
            source = "",
            availableWidthDp = generousWidth,
            availableHeightDp = generousHeight,
        )
        val rejected = verdict as CardFitVerdict.Rejected
        assertEquals(RejectCode.EmptyTitle, rejected.code)
    }

    @Test
    fun `width leaving non positive inner width is rejected`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "bookshelf-book",
            title = "书名",
            desc = "描述",
            source = "出处",
            availableWidthDp = 10f,
            availableHeightDp = generousHeight,
        )
        val rejected = verdict as CardFitVerdict.Rejected
        assertEquals(RejectCode.InnerWidthNonPositive, rejected.code)
    }

    // ─────────────────────────── 极端字号 / 窄宽折算与超上限溢出 ───────────────────────────

    @Test
    fun `extreme narrow width with large font tier stays deterministic at one char per line`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "bookshelf-book",
            title = "一二三四",
            desc = "作者",
            source = "字数",
            availableWidthDp = 30f,
            availableHeightDp = generousHeight,
        )
        val fit = verdict as CardFitVerdict.Fit
        assertEquals(1, fit.layout.title.charsPerLine)
        assertTrue(fit.layout.title.totalLines >= fit.layout.title.shownLines)
    }

    @Test
    fun `natural height above max bound overflows with title truncation point`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "object-entry",
            title = "一二三四五六七八九十一二三四五六七八九十一二三四五六七八九十一二三四五六七八九十一二三四五六七八九十一二三四五六七八九十",
            desc = "一二三四五六七八九十一二三四五六七八九十一二三四五六七八九十十一十二",
            source = "史记引文",
            availableWidthDp = generousWidth,
            availableHeightDp = generousHeight,
        )
        val overflow = verdict as CardFitVerdict.Overflow
        assertEquals(80f, overflow.boundDp, 1e-6f)
        assertTrue(overflow.excessDp > 0f)
        val point = overflow.truncation
        assertTrue(point != null)
        assertEquals(LineKind.TITLE, point!!.kind)
        assertEquals(2, point.line)
        assertTrue(point.charIndex > 0)
        assertEquals(LineKind.TITLE, overflow.layout.title.kind)
    }

    @Test
    fun `no slot truncation produces null truncation point on pure viewport overflow`() {
        val verdict = CardFitEvaluator.evaluate(
            rawKindKey = "bookshelf-book",
            title = "短书名",
            desc = "短描述",
            source = "短出处",
            availableWidthDp = generousWidth,
            availableHeightDp = 30f,
        )
        val overflow = verdict as CardFitVerdict.Overflow
        assertTrue(overflow.excessDp > 0f)
        assertTrue(overflow.truncation == null)
    }
}
