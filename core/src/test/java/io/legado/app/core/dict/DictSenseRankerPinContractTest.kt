package io.legado.app.core.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictSenseRanker] 回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [DictSenseRanker] 既有公开入口的
 * 未被既有 [DictSenseRankerTest] 钉死的决策分支逐条钉住：每条断言注释标注被 pin 的源码文件与行号。
 * 长度 / 条数上限沿用 [DictSenseRanker] 当前常量取值，不新增口径。
 *
 * 〔覆盖〕去重反向保留高档、内部空白折叠、多条截断留痕、超条数裁剪保档位、多条档位非法逐条留痕、
 * 干净批次四类留痕为空。
 */
class DictSenseRankerPinContractTest {

    /** 取 Ranked 分支；非该态直接红，避免空断言。 */
    private fun ranked(result: SenseRankResult): SenseRankResult.Ranked {
        assertTrue(result is SenseRankResult.Ranked)
        return result as SenseRankResult.Ranked
    }

    /** 取 IllegalTier 分支；非该态直接红。 */
    private fun illegal(result: SenseRankResult): SenseRankResult.IllegalTier {
        assertTrue(result is SenseRankResult.IllegalTier)
        return result as SenseRankResult.IllegalTier
    }

    // ---- 归一去重 ----

    /** 同文本先高档后生低档：保留先现高档者，后生低档入去重留痕（winner === kept 分支）。 */
    @Test
    fun pin_duplicateFirstHigherTierKeptLaterLowerRecorded() {
        // DictSenseRanker.kt:106 betterTier 选档号小者；L107 winner === kept 时后生条目为 loser
        // DictSenseRanker.kt:108-112 DedupDropped 记 duplicateIndex / keptIndex / 归一文本
        val result = ranked(
            DictSenseRanker.rank(
                listOf(
                    RawSense(0, "同一个意思", 0),
                    RawSense(1, "同一个意思", 2),
                ),
            ),
        )
        assertEquals(1, result.senses.size)
        assertEquals(0, result.senses.first().originalIndex)
        assertEquals(SenseTier.MODERN, result.senses.first().tier)
        val dedup = result.trace.deduplicated.single()
        assertEquals(1, dedup.duplicateIndex)
        assertEquals(0, dedup.keptIndex)
    }

    /** 内部连续空白（双空格 / 制表符）折叠为单个空格，首尾空白裁掉；不做繁简 / 全半角折叠。 */
    @Test
    fun pin_internalWhitespaceCollapsedToSingleSpace() {
        // DictSenseRanker.kt:182-185 normalizeText: null 按空串；trim 后 Regex("\\s+") 压成单空格
        val result = ranked(
            DictSenseRanker.rank(listOf(RawSense(0, "春  秋\t笔法", 0))),
        )
        assertEquals("春 秋 笔法", result.senses.single().text)
        assertFalse(result.senses.single().truncated)
    }

    // ---- 长度裁剪 ----

    /** 多条超长义项：各自原始下标进截断留痕，输出条目标 truncated 且正文截到上限长度。 */
    @Test
    fun pin_multipleLongSensesAllTrackedByOriginalIndex() {
        // DictSenseRanker.kt:123-126 每条超 MAX_SENSE_LENGTH 条目下标进 truncatedMarks
        // DictSenseRanker.kt:127-132 截断条目 truncated = true，正文取前缀
        // DictSenseRanker.kt:43 MAX_SENSE_LENGTH = 200（沿用既有实现，不新增口径）
        val long = "长".repeat(DictSenseRanker.MAX_SENSE_LENGTH + 1)
        val result = ranked(
            DictSenseRanker.rank(
                listOf(
                    RawSense(3, long, 0),
                    RawSense(7, long + "乙", 1),
                ),
            ),
        )
        assertEquals(setOf(3, 7), result.trace.truncatedSenses.toSet())
        assertTrue(result.senses.all { it.truncated })
        assertEquals(DictSenseRanker.MAX_SENSE_LENGTH, result.senses.first().text.length)
    }

    // ---- 条数裁剪 ----

    /** 超条数裁剪：排序后靠后条目落 overflowed 留痕并保留档位；被裁的是档内原始下标最大者。 */
    @Test
    fun pin_overflowedSensesFollowSortedOrderAndKeepTier() {
        // DictSenseRanker.kt:118-120 先按档序、档内按 originalIndex 稳定排序
        // DictSenseRanker.kt:146-150 排序后超 MAX_SENSE_COUNT 的靠后条目入 overflowed，带 originalIndex 与 tier
        // DictSenseRanker.kt:46 MAX_SENSE_COUNT = 8（沿用既有实现，不新增口径）
        val raw = buildList {
            add(RawSense(0, "现代义", 0))
            repeat(8) { add(RawSense(10 + it, "古籍义$it", 1)) }
        }
        val result = ranked(DictSenseRanker.rank(raw))
        assertEquals(DictSenseRanker.MAX_SENSE_COUNT, result.senses.size)
        assertEquals(1, result.trace.overflowedSenses.size)
        val overflow = result.trace.overflowedSenses.single()
        assertEquals(SenseTier.ANCIENT, overflow.tier)
        assertEquals(17, overflow.originalIndex)
    }

    // ---- 档位非法 ----

    /** 多条档位非法：逐条记下原始下标与非法码（含 null 码），不猜默认档。 */
    @Test
    fun pin_multipleIllegalTierOffensesPreserveIndexAndCode() {
        // DictSenseRanker.kt:64-70 mapNotNull 逐条成 TierOffense(originalIndex, tierCode)
        // DictSenseRanker.kt:71-73 任一非法即整态落 IllegalTier
        val bad = illegal(
            DictSenseRanker.rank(
                listOf(
                    RawSense(2, "释义甲", 9),
                    RawSense(5, "释义乙", null),
                ),
            ),
        )
        assertEquals(2, bad.offenses.size)
        assertEquals(listOf(2, 5), bad.offenses.map { it.originalIndex })
        assertEquals(9, bad.offenses[0].tierCode)
        assertEquals(null, bad.offenses[1].tierCode)
    }

    // ---- 留痕空表 ----

    /** 干净批次（非空、合法、非空文本、无重复、未超长、未超条数）：四类留痕清单均为空。 */
    @Test
    fun pin_cleanBatchLeavesAllTraceListsEmpty() {
        // DictSenseRanker.kt:158-166 Ranked.trace 四类留痕；未发生的类别字段为空列表
        val result = ranked(
            DictSenseRanker.rank(listOf(RawSense(0, "干净释义", 0))),
        )
        assertTrue(result.trace.droppedBlanks.isEmpty())
        assertTrue(result.trace.deduplicated.isEmpty())
        assertTrue(result.trace.truncatedSenses.isEmpty())
        assertTrue(result.trace.overflowedSenses.isEmpty())
        assertFalse(result.allObscure)
    }
}
