package io.legado.app.core.index

import io.legado.app.core.index.IndexSynonymState.MAX_ALIASES_PER_ENTRY
import io.legado.app.core.index.IndexSynonymState.RejectReason
import io.legado.app.core.index.IndexSynonymState.SynonymCandidate
import io.legado.app.core.index.IndexSynonymState.SynonymEvent
import io.legado.app.core.index.IndexSynonymState.SynonymResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [IndexSynonymAggregator] 回归 pin2 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，
 * 不引 android / androidx / io.legado.app.ui.* 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [IndexSynonymAggregator] / [IndexSynonymState]
 * 既有公开入口的分支行为逐条钉死；每条断言注释标注被 pin 的源码文件与行号。阈值沿用
 * [MAX_ALIASES_PER_ENTRY] 当前取值；源码常量无注释处写「沿用既有实现，不新增口径」。
 *
 * 〔与 WB205 边界〕WB205 的 IndexAliasMergerPinContractTest 钉的是跨主条目批量归并；
 * 本件只钉单词条闸门（键 / 空白别名 / 自并 / 重复 / 上限 / 排序），不判跨主条冲突、不检环路。
 */
class IndexPin2SynonymAggregatorContractTest {

    private fun aggregatedOf(result: SynonymResult) = when (result) {
        is SynonymResult.Aggregated -> result
        else -> error("预期 Aggregated，实得 $result")
    }

    private fun singleOf(result: SynonymResult) = when (result) {
        is SynonymResult.SingleForm -> result
        else -> error("预期 SingleForm，实得 $result")
    }

    private fun rejectedOf(result: SynonymResult) = when (result) {
        is SynonymResult.Rejected -> result
        else -> error("预期 Rejected，实得 $result")
    }

    // ---- 公开入口委派 ----

    /** 便捷入口与候选入口结论逐字段一致：便捷签名只做委派，不另走规则。 */
    @Test
    fun pin_convenienceEntry_delegatesToCandidate_parity() {
        // IndexSynonymAggregator.kt:43-44 aggregate(entryKey, preferred, aliases)
        //   内部构造 SynonymCandidate 后转交 aggregate(candidate)
        val viaConvenience = IndexSynonymAggregator.aggregate("诸葛亮", "诸葛亮", listOf("孔明"))
        val viaCandidate = IndexSynonymAggregator.aggregate(
            SynonymCandidate(entryKey = "诸葛亮", preferred = "诸葛亮", aliases = listOf("孔明")),
        )
        assertEquals(viaCandidate, viaConvenience)
    }

    // ---- 拒绝分支：闸序 ----

    /** 闸一先于闸三 / 闸四 / 闸五：空词条键即使夹带自并、重复与超量别名，也落 EMPTY_KEY。 */
    @Test
    fun pin_gateOrder_emptyKeyShortCircuitsBeforeLaterGates() {
        // IndexSynonymAggregator.kt:56-57 词条键归一为空 → 闸一 EMPTY_KEY
        // IndexSynonymAggregator.kt:85-97 自并闸在闸一之后，空键不走到这里
        // IndexSynonymAggregator.kt:104-119 重复闸在闸一之后
        // IndexSynonymAggregator.kt:122-134 上限闸在闸一之后
        val aliases = buildList {
            add("诸葛亮") // 自并形态
            add("孔明")
            add("孔明") // 重复形态
            repeat(15) { add("异称$it") } // 凑到超量形态
        }
        val rejected = rejectedOf(IndexSynonymAggregator.aggregate("   ", "诸葛亮", aliases))
        assertEquals(RejectReason.EMPTY_KEY, rejected.reason)
        assertTrue(rejected.events.any { it is SynonymEvent.KeyBlank })
        assertTrue(rejected.events.none { it is SynonymEvent.AliasEqualsPreferred })
    }

    /** 首选写法为纯空白时，展示位回退词条键 trim 形式，不改写归一键。 */
    @Test
    fun pin_preferredBlank_fallsBackToTrimmedEntryKey() {
        // IndexSynonymAggregator.kt:71-72 displayPreferred = preferred.trim()
        //   .ifEmpty { entryKey.trim().ifEmpty { key } }
        val result = aggregatedOf(IndexSynonymAggregator.aggregate("  诸葛亮 ", "   ", listOf("孔明")))
        assertEquals("诸葛亮", result.entryKey)
        assertEquals("诸葛亮", result.preferred)
    }

    /** 空白别名剔出别名表、不计入上限；16 条有效别名 + 1 条空白别名仍按 16 条通过。 */
    @Test
    fun pin_blankAliases_excludedFromCountAndCap() {
        // IndexSynonymAggregator.kt:76-80 归一为空的别名发 AliasBlank 留痕，不入 validAliases
        // IndexSynonymAggregator.kt:122 上限只数有效别名；空白别名不计入
        val valid = (1..MAX_ALIASES_PER_ENTRY).map { "异称$it" }
        val result = aggregatedOf(
            IndexSynonymAggregator.aggregate("词条", "词条", valid + listOf("   ")),
        )
        assertEquals(MAX_ALIASES_PER_ENTRY, result.aliasCount)
        val blankEvents = result.events.filterIsInstance<SynonymEvent.AliasBlank>()
        assertEquals(1, blankEvents.size)
    }

    /** 自并闸按归一比较：别名与首选写法仅大小写 / 空白差异，归一相同即整条拒绝。 */
    @Test
    fun pin_selfHit_normalizedVariantOfPreferred_rejected() {
        // IndexSynonymAggregator.kt:85 selfHits = 归一别名 == 归一首选写法
        // IndexSynonymAggregator.kt:88-96 命中自并 → ALIAS_EQUALS_PREFERRED 整条拒绝
        val rejected = rejectedOf(
            IndexSynonymAggregator.aggregate("zhuge", "Zhuge", listOf("  zhuge  ")),
        )
        assertEquals(RejectReason.ALIAS_EQUALS_PREFERRED, rejected.reason)
        assertTrue(rejected.events.any { it is SynonymEvent.AliasEqualsPreferred })
    }

    /** 重复闸：两组归一重复时，两组原文逐条并入 duplicates，禁静默只留一组。 */
    @Test
    fun pin_duplicateAlias_twoGroups_allRawsListed() {
        // IndexSynonymAggregator.kt:100-103 按归一形式分组（保首现序）
        // IndexSynonymAggregator.kt:104-106 重复组 flatMap 全部原文进 duplicates
        val rejected = rejectedOf(
            IndexSynonymAggregator.aggregate("词条", "词条", listOf("孔明", " 孔明 ", "卧龙", " 卧龙 ")),
        )
        assertEquals(RejectReason.DUPLICATE_ALIAS, rejected.reason)
        assertEquals(4, rejected.duplicates.size)
        assertTrue(rejected.duplicates.contains("孔明"))
        assertTrue(rejected.duplicates.contains(" 孔明 "))
        assertTrue(rejected.duplicates.contains("卧龙"))
        assertTrue(rejected.duplicates.contains(" 卧龙 "))
    }

    /** 上限闸：超一条拒绝，excessAliases 只列尾部超限别名，不截断保留项。 */
    @Test
    fun pin_overLimit_excessIsDroppedTailOnly() {
        // IndexSynonymAggregator.kt:122 有效别名数 > MAX_ALIASES_PER_ENTRY → OVER_LIMIT
        // IndexSynonymAggregator.kt:123 excess = validAliases.drop(MAX_ALIASES_PER_ENTRY)
        val aliases = (1..(MAX_ALIASES_PER_ENTRY + 1)).map { "异称$it" }
        val rejected = rejectedOf(IndexSynonymAggregator.aggregate("词条", "词条", aliases))
        assertEquals(RejectReason.OVER_LIMIT, rejected.reason)
        assertEquals(1, rejected.excessAliases.size)
        assertEquals("异称${MAX_ALIASES_PER_ENTRY + 1}", rejected.excessAliases.first())
        assertTrue(rejected.excessAliases.none { it == "异称1" })
    }

    // ---- 正常路径与归一 ----

    /** 归一公开口径：连续空白压一、首尾裁掉、ASCII 简单小写折叠，其余字符保留。 */
    @Test
    fun pin_normalize_foldsWhitespaceAndAsciiLowercase() {
        // IndexSynonymAggregator.kt:163-173 归一：空白折成空格、其余 lowercaseChar，
        //   再把连续空白压成一个并首尾裁掉
        assertEquals("ab c", IndexSynonymAggregator.normalize("  Ab   C "))
        assertEquals("kongming", IndexSynonymAggregator.normalize("Kongming"))
        assertEquals("孔明", IndexSynonymAggregator.normalize("  孔明 "))
    }

    /** 全空白别名剔除后无有效别名，落单写法态并发 SingleForm 留痕。 */
    @Test
    fun pin_singleForm_allBlankAliases_recorded() {
        // IndexSynonymAggregator.kt:138-144 sorted 为空 → SingleForm
        val result = singleOf(
            IndexSynonymAggregator.aggregate("诸葛亮", "诸葛亮", listOf("", "  ", "\t")),
        )
        assertEquals("诸葛亮", result.entryKey)
        assertTrue(result.events.any { it is SynonymEvent.SingleForm })
    }

    // ---- 幂等与隔离 ----

    /** 纯函数：同输入两次调用逐字段一致，且入参别名表不被就地改动。 */
    @Test
    fun pin_idempotent_inputListNotMutated() {
        // IndexSynonymAggregator.kt:25 纯函数约束：不就地改动入参表；同输入两次结论一致
        val aliases = mutableListOf("卧龙", "孔明")
        val snapshot = aliases.toList()
        val first = IndexSynonymAggregator.aggregate("诸葛亮", "诸葛亮", aliases)
        val second = IndexSynonymAggregator.aggregate("诸葛亮", "诸葛亮", aliases)
        assertEquals(first, second)
        assertEquals(snapshot, aliases)
    }

    /** 冻结常量钉当前取值；沿用既有实现，不新增口径。 */
    @Test
    fun pin_constants_frozen() {
        // IndexSynonymState.kt:37 MAX_ALIASES_PER_ENTRY = 16（兜底取值，规格无逐字条文）
        assertEquals(16, MAX_ALIASES_PER_ENTRY)
    }
}
