package io.legado.app.core.statweek.weekletter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 周报文本拼装纯函数单测（只用 org.junit，禁 kotlin.test）。
 *
 * 覆盖：空草稿空表、单行成句、同值合并计数与标签、合并位置保序、超长截断留痕、行宽钳制、
 * 空标签兜底、异值分行、截断长度受控、标题进正文、三标签合并、短行不留截断痕、重复标签去重。
 */
class WeekLetterTestLegacy {

    private fun draft(label: String, valueText: String) = LetterDraft(label = label, valueText = valueText)

    /** 取拼装成功分支；非 Composed 直接失败。 */
    private fun asComposed(outcome: WeekLetterComposer.LetterOutcome): WeekLetterComposer.LetterOutcome.Composed =
        when (outcome) {
            is WeekLetterComposer.LetterOutcome.Composed -> outcome
            else -> error("期望 Composed 分支，实际：${outcome::class.simpleName}")
        }

    @Test
    fun `空草稿返回空拼装态`() {
        val outcome = WeekLetterComposer.compose(emptyList())
        assertTrue(outcome is WeekLetterComposer.LetterOutcome.NoDrafts)
    }

    @Test
    fun `单行按标签加冒号加值成句`() {
        val composed = asComposed(WeekLetterComposer.compose(listOf(draft("红楼", "30 分钟"))))
        assertEquals(1, composed.lines.size)
        assertEquals("红楼：30 分钟", composed.lines[0].text)
    }

    @Test
    fun `同值草稿并入一行并记录合并计数`() {
        val composed = asComposed(
            WeekLetterComposer.compose(listOf(draft("甲", "30 分钟"), draft("乙", "30 分钟")))
        )
        assertEquals(1, composed.lines.size)
        assertEquals(2, composed.lines[0].mergedCount)
        assertEquals(listOf("甲", "乙"), composed.lines[0].sourceLabels)
    }

    @Test
    fun `合并行位置保留在首次出现处`() {
        val composed = asComposed(
            WeekLetterComposer.compose(
                listOf(draft("甲", "值一"), draft("乙", "值一"), draft("丙", "值二"))
            )
        )
        assertEquals(2, composed.lines.size)
        assertEquals(listOf("甲", "乙"), composed.lines[0].sourceLabels)
    }

    @Test
    fun `超长行截断加省略号并留痕`() {
        val composed = asComposed(
            WeekLetterComposer.compose(
                listOf(draft("甲乙丙丁戊己庚", "三十分钟阅读")),
                maxLineChars = 10,
            )
        )
        val line = composed.lines[0]
        assertEquals(10, line.text.length)
        assertTrue(line.text.endsWith("…"))
        assertTrue(composed.traces.any { it.reason == WeekLetterComposer.REASON_TRUNCATED })
    }

    @Test
    fun `行宽上限越界钳制并留痕`() {
        val composed = asComposed(
            WeekLetterComposer.compose(listOf(draft("甲", "值")), maxLineChars = 1)
        )
        assertTrue(composed.traces.any { it.reason == WeekLetterComposer.REASON_LIMIT_CLAMPED })
    }

    @Test
    fun `空白标签兜底为未命名`() {
        val composed = asComposed(WeekLetterComposer.compose(listOf(draft("  ", "值"))))
        assertTrue(composed.lines[0].text.startsWith(WeekLetterComposer.FALLBACK_LABEL))
    }

    @Test
    fun `不同值草稿各自成行`() {
        val composed = asComposed(
            WeekLetterComposer.compose(listOf(draft("甲", "值一"), draft("乙", "值二")))
        )
        assertEquals(2, composed.lines.size)
    }

    @Test
    fun `截断后整行长度不超过行宽上限`() {
        val composed = asComposed(
            WeekLetterComposer.compose(
                listOf(draft("甲乙丙丁戊己庚辛壬癸", "三十分钟阅读时长")),
                maxLineChars = 12,
            )
        )
        assertTrue(composed.lines[0].text.length <= 12)
    }

    @Test
    fun `标题写入正文首行`() {
        val composed = asComposed(
            WeekLetterComposer.compose(listOf(draft("甲", "值")), title = "本周阅读周报")
        )
        assertTrue(composed.bodyText.contains("本周阅读周报"))
    }

    @Test
    fun `三条同值草稿合并计数为三`() {
        val composed = asComposed(
            WeekLetterComposer.compose(
                listOf(draft("甲", "同值"), draft("乙", "同值"), draft("丙", "同值"))
            )
        )
        assertEquals(3, composed.lines[0].mergedCount)
    }

    @Test
    fun `短行不产生截断留痕`() {
        val composed = asComposed(WeekLetterComposer.compose(listOf(draft("甲", "值"))))
        assertTrue(composed.traces.none { it.reason == WeekLetterComposer.REASON_TRUNCATED })
    }

    @Test
    fun `同组重复标签去重`() {
        val composed = asComposed(
            WeekLetterComposer.compose(listOf(draft("甲", "值"), draft("甲", "值")))
        )
        assertEquals(1, composed.lines[0].sourceLabels.size)
    }
}
