package io.legado.app.core.dict.entry

import io.legado.app.core.dict.entry.trim.SenseTrimmer
import io.legado.app.core.dict.entry.trim.TrimItem
import io.legado.app.core.dict.entry.trim.TrimOutcome
import io.legado.app.core.dict.entry.trim.TrimStatsRecorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SenseTrimmer] 释义裁剪单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 断言回源生产件口径：短释义原样保留、句界截断挂省略号、无句读硬切、首义项完整保留、
 * 上限 ≤0 回落默认、空白剔除留痕、全空白落空态、空输入落空态、截断标记回源、
 * 关闭首条保留则首条同裁、确定性、画像累计、混合链路；每条用例标注改坏哪条规则会红。
 */
class TrimTest {

    /** 取 Trimmed 分支；非该态直接红，避免空断言。 */
    private fun trimmed(result: TrimOutcome): TrimOutcome.Trimmed {
        assertEquals(true, result is TrimOutcome.Trimmed)
        return result as TrimOutcome.Trimmed
    }

    /** 取 Empty 分支；非该态直接红。 */
    private fun empty(result: TrimOutcome): TrimOutcome.Empty {
        assertEquals(true, result is TrimOutcome.Empty)
        return result as TrimOutcome.Empty
    }

    private fun item(index: Int, text: String?) = TrimItem(originalIndex = index, text = text)

    // ---- 裁剪口径 ----

    /** 未超上限的短释义原样保留，不挂省略号；改坏原样口径会红。 */
    @Test
    fun shortSenseKeptIntact() {
        val result = trimmed(SenseTrimmer.trim(listOf(item(0, "短释义。"))))
        val sense = result.senses.first()
        assertEquals(false, sense.truncated)
        assertEquals(0, sense.cutAt)
        assertEquals("短释义。", sense.text)
    }

    /** 超上限且限额内有句读 → 句界截断并挂省略号；改坏句界口径会红。 */
    @Test
    fun longSenseCutAtSentenceBoundary() {
        val text = "甲乙丙丁。".repeat(6)
        val result = trimmed(SenseTrimmer.trim(listOf(item(0, text)), maxChars = 20, keepFirstIntact = false))
        val sense = result.senses.first()
        assertEquals(true, sense.truncated)
        assertTrue(sense.text.endsWith(SenseTrimmer.ELLIPSIS))
        assertEquals(20, sense.cutAt)
        assertEquals("sentenceBoundary", result.trace.truncated.first().reason)
    }

    /** 限额内无句读 → 按字数硬切并挂省略号；改坏硬切兜底会红。 */
    @Test
    fun longSenseHardCutWithoutEnder() {
        val text = "字".repeat(40)
        val result = trimmed(SenseTrimmer.trim(listOf(item(0, text)), maxChars = 20, keepFirstIntact = false))
        val sense = result.senses.first()
        assertEquals(true, sense.truncated)
        assertEquals(20, sense.cutAt)
        assertEquals("hardCut", result.trace.truncated.first().reason)
        assertEquals(20 + SenseTrimmer.ELLIPSIS.length, sense.text.length)
    }

    /** 首条存活释义默认完整保留，即使超长也不截断；改坏首义项完整口径会红。 */
    @Test
    fun firstSenseKeptIntactEvenWhenLong() {
        val result = trimmed(
            SenseTrimmer.trim(
                listOf(item(0, "字".repeat(50)), item(1, "短释义。")),
                maxChars = 20,
            ),
        )
        assertEquals(false, result.senses.first().truncated)
        assertEquals(50, result.senses.first().text.length)
        assertEquals(true, result.trace.firstIntact)
    }

    /** 上限 ≤0 回落默认值，不崩不空转；改坏上限钳制会红。 */
    @Test
    fun zeroMaxCharsFallsBackToDefault() {
        val result = trimmed(
            SenseTrimmer.trim(
                listOf(item(0, "首条。"), item(1, "义".repeat(130))),
                maxChars = 0,
            ),
        )
        assertEquals(true, result.senses[1].truncated)
        assertEquals(1, result.trace.truncated.size)
    }

    /** 关闭首条保留后，首条同样走裁剪口径；改坏开关口径会红。 */
    @Test
    fun firstSenseTrimmedWhenFlagDisabled() {
        val result = trimmed(
            SenseTrimmer.trim(
                listOf(item(0, "字".repeat(40))),
                maxChars = 20,
                keepFirstIntact = false,
            ),
        )
        assertEquals(true, result.senses.first().truncated)
        assertEquals(false, result.trace.firstIntact)
    }

    // ---- 空白与空态 ----

    /** 空白 / null 释义剔入留痕、不占位；改坏空白剔除会红。 */
    @Test
    fun blankItemsDroppedWithTrace() {
        val result = trimmed(
            SenseTrimmer.trim(listOf(item(0, null), item(1, "　 "), item(2, "存活。"))),
        )
        assertEquals(1, result.senses.size)
        assertEquals(2, result.trace.droppedBlanks.size)
    }

    /** 全空白落空态并带回完整留痕；改坏全空白兜底会红。 */
    @Test
    fun allBlankGoesEmpty() {
        val result = empty(SenseTrimmer.trim(listOf(item(0, "   "), item(1, null))))
        assertEquals(2, result.droppedBlanks.size)
    }

    /** 空输入落空态；改坏空态口径会红。 */
    @Test
    fun emptyInputGoesEmpty() {
        val result = empty(SenseTrimmer.trim(emptyList()))
        assertTrue(result.reason.isNotEmpty())
        assertEquals(0, result.droppedBlanks.size)
    }

    /** 截断标记回源原始下标与截断点；改坏留痕回源会红。 */
    @Test
    fun truncatedMarkTraceCarriesIndexAndCutAt() {
        val result = trimmed(
            SenseTrimmer.trim(listOf(item(7, "字".repeat(40))), maxChars = 20, keepFirstIntact = false),
        )
        val mark = result.trace.truncated.first()
        assertEquals(7, mark.originalIndex)
        assertEquals(20, mark.cutAt)
    }

    // ---- 确定性与画像 ----

    /** 同输入两次调用结论逐字段一致；改坏确定性会红。 */
    @Test
    fun repeatedTrimDeterministic() {
        val items = listOf(item(0, "甲乙丙丁。".repeat(6)), item(1, "短。"))
        val first = SenseTrimmer.trim(items, maxChars = 20)
        val second = SenseTrimmer.trim(items, maxChars = 20)
        assertEquals(
            (first as TrimOutcome.Trimmed).senses.map { it.text },
            (second as TrimOutcome.Trimmed).senses.map { it.text },
        )
    }

    /** 画像累计：成功 / 空态两轮分别入账；改坏 recorder 口径会红。 */
    @Test
    fun statsRecorderAccumulatesRounds() {
        val recorder = TrimStatsRecorder()
        recorder.record(SenseTrimmer.trim(listOf(item(0, "字".repeat(40)), item(1, "短。")), maxChars = 20))
        recorder.record(SenseTrimmer.trim(emptyList()))
        val snap = recorder.snapshot()
        assertEquals(2, snap.rounds)
        assertEquals(2, snap.trimmedCount)
        assertEquals(0, snap.ellipsisCount)
    }

    /** 混合链路：首条完整、第二条句界、第三条硬切一次走完；改坏链路集成会红。 */
    @Test
    fun mixedChainIntactBoundaryAndHardCut() {
        val result = trimmed(
            SenseTrimmer.trim(
                listOf(
                    item(0, "首条完整。"),
                    item(1, "甲乙丙丁。".repeat(6)),
                    item(2, "字".repeat(40)),
                ),
                maxChars = 20,
            ),
        )
        assertEquals(3, result.senses.size)
        assertEquals(2, result.trace.truncated.size)
        assertEquals(true, result.trace.firstIntact)
        assertEquals(listOf(false, true, true), result.senses.map { it.truncated })
    }
}
