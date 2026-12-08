package io.legado.app.core.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictSenseRanker] 义项排序与裁剪单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 断言回源生产件口径：三档排序、档内稳定、单条截断、恰长不截、超条数裁剪与留痕、
 * 空释义、全空白剔除、全空白落空态、档位非法（非法码 / null 码）、重复去重保高档、
 * 同档重复保首现、全生僻提示位、非全生僻不置位、确定性、截断下标回源、混合链路；
 * 每条用例标注「改坏哪条规则会红」。
 */
class DictSenseRankerTest {

    /** 取 Ranked 分支；非该态直接红，避免空断言。 */
    private fun ranked(result: SenseRankResult): SenseRankResult.Ranked {
        assertEquals(true, result is SenseRankResult.Ranked)
        return result as SenseRankResult.Ranked
    }

    /** 取 Empty 分支；非该态直接红。 */
    private fun empty(result: SenseRankResult): SenseRankResult.Empty {
        assertEquals(true, result is SenseRankResult.Empty)
        return result as SenseRankResult.Empty
    }

    /** 取 IllegalTier 分支；非该态直接红。 */
    private fun illegal(result: SenseRankResult): SenseRankResult.IllegalTier {
        assertEquals(true, result is SenseRankResult.IllegalTier)
        return result as SenseRankResult.IllegalTier
    }

    // ---- 三档排序 ----

    /** 现代义 → 古籍义 → 生僻档序排前；改坏档序会红。 */
    @Test
    fun threeTiersOrderedModernAncientObscure() {
        val result = ranked(
            DictSenseRanker.rank(
                listOf(
                    RawSense(0, "生僻释义", 2),
                    RawSense(1, "古籍释义", 1),
                    RawSense(2, "现代释义", 0),
                ),
            ),
        )
        assertEquals(
            listOf(SenseTier.MODERN, SenseTier.ANCIENT, SenseTier.OBSCURE),
            result.senses.map { it.tier },
        )
        assertEquals(listOf("现代释义", "古籍释义", "生僻释义"), result.senses.map { it.text })
    }

    /** 同档内保持原始次序（稳定排序）；改坏档内保序会红。 */
    @Test
    fun withinTierKeepsOriginalOrder() {
        val result = ranked(
            DictSenseRanker.rank(
                listOf(
                    RawSense(0, "现代甲", 0),
                    RawSense(1, "古籍乙", 1),
                    RawSense(2, "现代丙", 0),
                    RawSense(3, "现代丁", 0),
                ),
            ),
        )
        assertEquals(listOf("现代甲", "现代丙", "现代丁", "古籍乙"), result.senses.map { it.text })
        assertEquals(listOf(0, 2, 3, 1), result.senses.map { it.originalIndex })
    }

    // ---- 单条长度裁剪 ----

    /** 单义项超 200 字截断到上限并标「截断」；改坏长度闸或截断标记会红。 */
    @Test
    fun longSenseTruncatedAtLimit() {
        val long = "字".repeat(DictSenseRanker.MAX_SENSE_LENGTH + 1)
        val result = ranked(DictSenseRanker.rank(listOf(RawSense(0, long, 0))))
        val sense = result.senses.first()
        assertEquals(true, sense.truncated)
        assertEquals(DictSenseRanker.MAX_SENSE_LENGTH, sense.text.length)
        assertTrue(result.trace.truncatedSenses.contains(0))
    }

    /** 恰好 200 字不截断；边界放宽 / 收紧会红。 */
    @Test
    fun senseExactlyLimitNotTruncated() {
        val exact = "字".repeat(DictSenseRanker.MAX_SENSE_LENGTH)
        val result = ranked(DictSenseRanker.rank(listOf(RawSense(0, exact, 0))))
        val sense = result.senses.first()
        assertEquals(false, sense.truncated)
        assertEquals(DictSenseRanker.MAX_SENSE_LENGTH, sense.text.length)
        assertEquals(0, result.trace.truncatedSenses.size)
    }

    /** 被截断条目原始下标进留痕，可回源；改坏回源下标会红。 */
    @Test
    fun truncatedIndexTraceable() {
        val long = "长".repeat(DictSenseRanker.MAX_SENSE_LENGTH + 5)
        val result = ranked(
            DictSenseRanker.rank(
                listOf(
                    RawSense(7, long, 1),
                    RawSense(8, "短释义", 0),
                ),
            ),
        )
        assertEquals(listOf(7), result.trace.truncatedSenses)
        assertEquals(7, result.senses.first { it.originalIndex == 7 }.originalIndex)
    }

    // ---- 总条数裁剪 ----

    /** 9 条超 8 上限：保留排序后前 8，第 9 条落「超条数」留痕；改坏条数闸会红。 */
    @Test
    fun overCountTrimsAndTracesOverflow() {
        val raw = (0..8).map { RawSense(it, "释义$it", 0) }
        val result = ranked(DictSenseRanker.rank(raw))
        assertEquals(DictSenseRanker.MAX_SENSE_COUNT, result.senses.size)
        assertEquals(listOf(8), result.trace.overflowedSenses.map { it.originalIndex })
        assertEquals(SenseTier.MODERN, result.trace.overflowedSenses.first().tier)
    }

    // ---- 空释义 / 空白剔除 ----

    /** 空输入落「无释义」态，带原因不返空 list。 */
    @Test
    fun emptyInputIsEmptySenseState() {
        val e = empty(DictSenseRanker.rank(emptyList()))
        assertTrue(e.reason.isNotEmpty())
        assertEquals(0, e.droppedBlanks.size)
    }

    /** 全空白（含纯空格 / 制表换行 / null）条目剔入留痕、不占位；改坏空白判定会红。 */
    @Test
    fun blankSensesDroppedIntoTrace() {
        val result = ranked(
            DictSenseRanker.rank(
                listOf(
                    RawSense(0, "   ", 0),
                    RawSense(1, "\t\n", 1),
                    RawSense(2, null, 0),
                    RawSense(3, "有效释义", 0),
                ),
            ),
        )
        assertEquals(1, result.senses.size)
        assertEquals("有效释义", result.senses.first().text)
        assertEquals(setOf(0, 1, 2), result.trace.droppedBlanks.map { it.originalIndex }.toSet())
    }

    /** 归一后全部空白：落空释义态，空白清单完整留痕；改坏全空兜底会红。 */
    @Test
    fun allBlankEndsEmptyWithTrace() {
        val e = empty(
            DictSenseRanker.rank(
                listOf(
                    RawSense(0, "  ", 0),
                    RawSense(1, null, 2),
                ),
            ),
        )
        assertEquals(setOf(0, 1), e.droppedBlanks.map { it.originalIndex }.toSet())
    }

    // ---- 档位非法 ----

    /** 档位码 9 非法落「档位非法」态，逐条记下标与非法码；改坏档位闸会红。 */
    @Test
    fun illegalTierCodeRejected() {
        val bad = illegal(
            DictSenseRanker.rank(listOf(RawSense(3, "释义", 9))),
        )
        assertEquals(1, bad.offenses.size)
        assertEquals(3, bad.offenses.first().originalIndex)
        assertEquals(9, bad.offenses.first().tierCode)
    }

    /** 档位码 `null` 同样非法；改坏 null 档位判定会红。 */
    @Test
    fun nullTierCodeRejected() {
        val bad = illegal(
            DictSenseRanker.rank(
                listOf(
                    RawSense(0, "释义甲", 0),
                    RawSense(1, "释义乙", null),
                ),
            ),
        )
        assertEquals(listOf(1), bad.offenses.map { it.originalIndex })
    }

    // ---- 重复去重 ----

    /** 归一后同文本重复：保留档位高者（现代义压过生僻），被去重者留痕；改坏保高档会红。 */
    @Test
    fun duplicateKeepsHigherTier() {
        val result = ranked(
            DictSenseRanker.rank(
                listOf(
                    RawSense(0, "同一个意思", 2),
                    RawSense(1, "同一个意思", 0),
                ),
            ),
        )
        assertEquals(1, result.senses.size)
        assertEquals(SenseTier.MODERN, result.senses.first().tier)
        assertEquals(1, result.senses.first().originalIndex)
        val dedup = result.trace.deduplicated.first()
        assertEquals(0, dedup.duplicateIndex)
        assertEquals(1, dedup.keptIndex)
    }

    /** 同档重复保留首现者；改坏同档首现口径会红。 */
    @Test
    fun duplicateSameTierKeepsFirstOccurrence() {
        val result = ranked(
            DictSenseRanker.rank(
                listOf(
                    RawSense(2, "重复条目", 1),
                    RawSense(4, "重复条目", 1),
                ),
            ),
        )
        assertEquals(1, result.senses.size)
        assertEquals(2, result.senses.first().originalIndex)
        assertEquals(4, result.trace.deduplicated.first().duplicateIndex)
    }

    /** 空白折叠后相同也算重复（首尾空格 / 内部多空格归一）；改坏归一会红。 */
    @Test
    fun whitespaceVariantsCountAsDuplicate() {
        val result = ranked(
            DictSenseRanker.rank(
                listOf(
                    RawSense(0, "  春秋  笔法 ", 0),
                    RawSense(1, "春秋 笔法", 0),
                ),
            ),
        )
        assertEquals(1, result.senses.size)
        assertEquals(1, result.trace.deduplicated.size)
    }

    // ---- 全生僻 ----

    /** 存活义项全部生僻：照常输出并置全生僻提示位，不隐藏；改坏提示位会红。 */
    @Test
    fun allObscureFlagSetWhenEverySenseObscure() {
        val result = ranked(
            DictSenseRanker.rank(
                listOf(
                    RawSense(0, "冷僻甲", 2),
                    RawSense(1, "冷僻乙", 2),
                ),
            ),
        )
        assertEquals(2, result.senses.size)
        assertEquals(true, result.allObscure)
    }

    /** 混有现代 / 古籍义时不置全生僻位；改坏置位条件会红。 */
    @Test
    fun mixedTiersNotAllObscure() {
        val result = ranked(
            DictSenseRanker.rank(
                listOf(
                    RawSense(0, "现代义", 0),
                    RawSense(1, "冷僻义", 2),
                ),
            ),
        )
        assertEquals(false, result.allObscure)
    }

    // ---- 确定性 ----

    /** 同输入两次调用结论逐字段一致；引入随机 / 可变状态会红。 */
    @Test
    fun repeatedCallIsDeterministic() {
        val raw = listOf(
            RawSense(0, "冷僻甲", 2),
            RawSense(1, "古籍甲", 1),
            RawSense(2, "现代甲", 0),
            RawSense(3, "现代甲", 0),
            RawSense(4, "   ", 0),
        )
        val first = DictSenseRanker.rank(raw)
        val second = DictSenseRanker.rank(raw)
        assertEquals(first, second)
    }

    // ---- 混合链路 ----

    /** 混合场景：三档排序 + 空白剔除 + 去重 + 单条截断 + 超条数一次走完，留痕四类齐全。 */
    @Test
    fun mixedPipelineTracesEveryStep() {
        val long = "长".repeat(DictSenseRanker.MAX_SENSE_LENGTH + 1)
        val raw = buildList {
            add(RawSense(0, "   ", 0))
            add(RawSense(1, "现代一", 0))
            add(RawSense(2, long, 0))
            add(RawSense(3, "古籍一", 1))
            add(RawSense(4, "冷僻一", 2))
            add(RawSense(5, "现代一", 0)) // 与 1 重复
            repeat(8) { add(RawSense(10 + it, "凑数$it", 0)) } // 推高超条数
        }
        val result = ranked(DictSenseRanker.rank(raw))
        assertTrue(result.trace.droppedBlanks.any { it.originalIndex == 0 })
        assertTrue(result.trace.deduplicated.any { it.duplicateIndex == 5 })
        assertTrue(result.trace.truncatedSenses.contains(2))
        assertTrue(result.trace.overflowedSenses.isNotEmpty())
        assertEquals(false, result.allObscure)
        assertEquals(DictSenseRanker.MAX_SENSE_COUNT, result.senses.size)
    }
}
