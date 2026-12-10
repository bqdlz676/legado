package io.legado.app.core.index

import io.legado.app.core.index.IndexDedupState.COLUMN_KEY_UNKNOWN
import io.legado.app.core.index.IndexDedupState.DedupVerdict
import io.legado.app.core.index.IndexDedupState.IndexTerm
import io.legado.app.core.index.IndexDedupState.MAX_ALIASES
import io.legado.app.core.index.IndexDedupState.RejectReason
import io.legado.app.core.index.IndexDedupState.RegistryEntry
import io.legado.app.core.index.IndexDedupState.STROKE_BUCKET_1_MAX
import io.legado.app.core.index.IndexDedupState.STROKE_BUCKET_2_MAX
import io.legado.app.core.index.IndexDedupState.STROKE_BUCKET_3_MAX
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [IndexDeduper] 回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，
 * 不引 android / androidx / io.legado.app.ui.* 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [IndexDeduper] / [IndexDedupState]
 * 既有公开入口的分支行为逐条钉死；每条断言注释标注被 pin 的源码文件与行号。阈值沿用
 * [MAX_ALIASES] 与笔顺档常量当前取值；源码常量无注释处写「沿用既有实现，不新增口径」。
 *
 * 〔覆盖〕正常路径（接纳新条、同名同源并入、别名互指同族）、边界值（别名上限等值与超一条、
 * 空白别名不计上限、分栏档边界）、拒绝分支（空词条、超别名）、确定序（重复裁决幂等、
 * 拒绝不污染登记表）。
 */
class IndexDeduperPinContractTest {

    private fun term(
        head: String,
        aliases: List<String> = emptyList(),
        source: String = "正文",
        weight: Int = 0,
        strokeCount: Int? = null,
    ) = IndexTerm(head = head, aliases = aliases, source = source, weight = weight, strokeCount = strokeCount)

    private fun asAccepted(v: DedupVerdict) = when (v) {
        is DedupVerdict.Accepted -> v
        else -> error("预期 Accepted，实得 $v")
    }

    private fun asMerged(v: DedupVerdict) = when (v) {
        is DedupVerdict.MergedInto -> v
        else -> error("预期 MergedInto，实得 $v")
    }

    private fun asConflict(v: DedupVerdict) = when (v) {
        is DedupVerdict.Conflict -> v
        else -> error("预期 Conflict，实得 $v")
    }

    private fun asRejected(v: DedupVerdict) = when (v) {
        is DedupVerdict.Rejected -> v
        else -> error("预期 Rejected，实得 $v")
    }

    /** 先接纳一条入登记表，返回登记表快照（接纳 / 并入才回写；并列 / 拒绝不改表）。 */
    private fun acceptToRegistry(t: IndexTerm): Map<String, RegistryEntry> {
        val verdict = IndexDeduper.adjudicate(t, emptyMap())
        val accepted = asAccepted(verdict)
        return mapOf(accepted.entry.key to accepted.entry)
    }

    // ---- 归一公开入口 ----

    /** 正条归一：全角 ASCII 归半角折叠小写、全角空格归半角、连续空白压一并裁首尾。 */
    @Test
    fun pin_normalizeHead_fullWidthCaseWhitespace() {
        // IndexDeduper.kt:157 全角空格 U+3000 归半角空格
        // IndexDeduper.kt:158-159 全角 ASCII 减偏移转半角并小写折叠
        // IndexDeduper.kt:165 连续空白压成一个并首尾裁掉
        assertEquals("apple", IndexDeduper.normalizeHead("Ａｐｐｌｅ"))
        assertEquals("x y", IndexDeduper.normalizeHead("  x   y  "))
        assertEquals("laozi", IndexDeduper.normalizeHead("LaoZi"))
    }

    // ---- 拒绝分支：闸序 ----

    /** 闸一先于闸二：空词条即使别名超上限，也落 EMPTY_TERM，不先报超别名。 */
    @Test
    fun pin_emptyTerm_rejectedBeforeAliasCap() {
        // IndexDeduper.kt:60-67 归一正条为空 → EMPTY_TERM 拒绝（闸一）
        // IndexDeduper.kt:72 别名上限闸在闸一之后，空词条不走到这里
        val verdict = asRejected(
            IndexDeduper.adjudicate(term(head = "   ", aliases = (1..13).map { "别称$it" }), emptyMap()),
        )
        assertEquals(RejectReason.EMPTY_TERM, verdict.reason)
        assertEquals("   ", verdict.rawHead)
    }

    /** 别名上限按「> MAX_ALIASES」整条拒绝：12 条接纳，13 条拒绝且原文别名表留痕。 */
    @Test
    fun pin_aliasCap_exactlyTwelveAccepted_thirteenRejected() {
        // IndexDedupState.kt:37 MAX_ALIASES = 12（兜底取值，沿用既有实现，不新增口径）
        // IndexDeduper.kt:69 仅 trim 后非空别名计入上限
        // IndexDeduper.kt:72-79 非空别名数 > 12 → TOO_MANY_ALIASES，整条拒绝不截断
        val twelve = asAccepted(
            IndexDeduper.adjudicate(term(head = "正条", aliases = (1..12).map { "别称$it" }), emptyMap()),
        )
        assertEquals(12, twelve.entry.aliases.size)

        val thirteen = asRejected(
            IndexDeduper.adjudicate(term(head = "正条", aliases = (1..13).map { "别称$it" }), emptyMap()),
        )
        assertEquals(RejectReason.TOO_MANY_ALIASES, thirteen.reason)
        assertEquals(13, thirteen.rawAliases.size)
    }

    /** 归一后为空的别名剔除，不计入别名上限；空别名不挂入接纳条目。 */
    @Test
    fun pin_blankAliases_excludedFromCap() {
        // IndexDeduper.kt:69 trim 后为空的别名先滤掉再数上限
        // IndexDeduper.kt:81-85 归一后空别名再滤一次并去重
        val verdict = asAccepted(
            IndexDeduper.adjudicate(
                term(head = "干将", aliases = listOf("", "　", "   ")),
                emptyMap(),
            ),
        )
        assertTrue(verdict.entry.aliases.isEmpty())
    }

    // ---- 正常路径 ----

    /** 同名同源并入：别名取并集、来源取并集、权重累加，展示名沿用首登既有条目。 */
    @Test
    fun pin_sameSourceMerge_unionAndWeightAccumulate_headKept() {
        // IndexDeduper.kt:90 既有来源包含归一来源 → MergedInto
        // IndexDeduper.kt:198 别名取并集；199 来源取并集；200 权重累加；201 首登名保留
        val registry = acceptToRegistry(term(head = "葫芦", aliases = listOf("葫"), weight = 1))
        val merged = asMerged(
            IndexDeduper.adjudicate(term(head = "葫芦", aliases = listOf("葫卢"), source = "正文", weight = 2), registry),
        )
        assertEquals("葫芦", merged.existingKey)
        assertEquals("葫芦", merged.merged.head)
        assertEquals(setOf("葫", "葫卢"), merged.merged.aliases)
        assertEquals(1, merged.merged.sources.size)
        assertEquals(3, merged.merged.weight)
    }

    /** 同名异源并列：Conflict 两键并列不替选，本件不替上层任选一条。 */
    @Test
    fun pin_conflict_differentSource_registryUntouched() {
        // IndexDeduper.kt:96-101 正条命中既有键但来源不重合 → Conflict(firstKey, secondKey, head)
        val registry = acceptToRegistry(term(head = "红楼", source = "正文"))
        val conflict = asConflict(IndexDeduper.adjudicate(term(head = "红楼", source = "批注"), registry))
        assertEquals("红楼", conflict.firstKey)
        assertEquals("红楼", conflict.secondKey)
        assertEquals("红楼", conflict.head)
        assertEquals(1, registry.size)
    }

    /** 别名互指：候选正条命中既有别名 → 并入既有同族；展示名与分栏键沿用首登条目。 */
    @Test
    fun pin_familyAliasCross_mergeIntoExisting_keepsHeadAndColumn() {
        // IndexDeduper.kt:105-107 候选正条 / 别名与既有正条 / 别名同族
        // IndexDeduper.kt:108-113 命中同族 → MergedInto(existingKey, merged)
        // IndexDeduper.kt:201 展示名沿用首登既有条目；分栏键不随候选更换
        val registry = acceptToRegistry(term(head = "曹操", aliases = listOf("孟德"), strokeCount = 7))
        val merged = asMerged(IndexDeduper.adjudicate(term(head = "孟德"), registry))
        assertEquals("曹操", merged.existingKey)
        assertEquals("曹操", merged.merged.head)
        assertEquals("栏2", merged.merged.columnKey)
    }

    /** 接纳新条：来源集为归一来源单元素集，别名归一去重后挂入条目。 */
    @Test
    fun pin_acceptedEntry_sourcesAndNormalizedDistinctAliases() {
        // IndexDeduper.kt:116-124 Accepted(entry)；120 sources = setOf(normSource)
        // IndexDeduper.kt:81-85 别名归一后 distinct 成集
        val verdict = asAccepted(
            IndexDeduper.adjudicate(term(head = "Apple", aliases = listOf("Apple", "apple"), source = "正文"), emptyMap()),
        )
        assertEquals("apple", verdict.entry.key)
        assertEquals(setOf("apple"), verdict.entry.aliases)
        assertEquals(setOf("正文"), verdict.entry.sources)
    }

    // ---- 分栏键边界 ----

    /** 笔顺档边界：1/4 落栏一，5/8 落栏二，9/12 落栏三，13 起落栏四；缺失 / 非正落缺档键。 */
    @Test
    fun pin_columnKey_bucketBoundariesAndUnknown() {
        // IndexDeduper.kt:135 strokeCount 为 null → COLUMN_KEY_UNKNOWN
        // IndexDeduper.kt:136 count <= 0 → COLUMN_KEY_UNKNOWN
        // IndexDeduper.kt:138-141 四档阈值 4 / 8 / 12，其余落栏四
        // IndexDeduper.kt:143 分栏键形态「栏$bucket」
        assertEquals("栏1", IndexDeduper.columnKey(1))
        assertEquals("栏1", IndexDeduper.columnKey(STROKE_BUCKET_1_MAX))
        assertEquals("栏2", IndexDeduper.columnKey(STROKE_BUCKET_1_MAX + 1))
        assertEquals("栏2", IndexDeduper.columnKey(STROKE_BUCKET_2_MAX))
        assertEquals("栏3", IndexDeduper.columnKey(STROKE_BUCKET_2_MAX + 1))
        assertEquals("栏3", IndexDeduper.columnKey(STROKE_BUCKET_3_MAX))
        assertEquals("栏4", IndexDeduper.columnKey(STROKE_BUCKET_3_MAX + 1))
        assertEquals(COLUMN_KEY_UNKNOWN, IndexDeduper.columnKey(null))
        assertEquals(COLUMN_KEY_UNKNOWN, IndexDeduper.columnKey(0))
        assertEquals(COLUMN_KEY_UNKNOWN, IndexDeduper.columnKey(-3))
    }

    // ---- 确定序与隔离 ----

    /** 拒绝分支不污染登记表：拒绝裁决不改既有条目，原表键原样保留。 */
    @Test
    fun pin_rejected_doesNotMutateRegistry() {
        // IndexDeduper.kt:60-67 拒绝态只回结论快照，不写登记表（纯函数约束，见 27-28）
        val registry = acceptToRegistry(term(head = "intact", source = "正文"))
        val rejected = IndexDeduper.adjudicate(term(head = "   "), registry)
        assertTrue(rejected is DedupVerdict.Rejected)
        assertEquals(1, registry.size)
        assertTrue(registry.containsKey("intact"))
    }

    /** 同输入同登记表两次裁决结论逐字段一致（纯函数幂等）。 */
    @Test
    fun pin_idempotent_sameInputSameVerdict() {
        // IndexDeduper.kt:27 纯函数约束：同输入两次调用结论逐字段一致
        val registry = acceptToRegistry(term(head = "玉环", source = "正文", weight = 1))
        val t = term(head = "玉环", source = "正文", weight = 1)
        assertEquals(IndexDeduper.adjudicate(t, registry), IndexDeduper.adjudicate(t, registry))
    }

    /** 冻结常量钉当前取值；沿用既有实现，不新增口径。 */
    @Test
    fun pin_constants_frozen() {
        // IndexDedupState.kt:37 MAX_ALIASES = 12（兜底：人物别名常规量级）
        assertEquals(12, MAX_ALIASES)
        // IndexDedupState.kt:40/43/46 笔顺档上界 4 / 8 / 12（兜底口径，规格无分栏条文）
        assertEquals(4, STROKE_BUCKET_1_MAX)
        assertEquals(8, STROKE_BUCKET_2_MAX)
        assertEquals(12, STROKE_BUCKET_3_MAX)
        // IndexDedupState.kt:49 缺档显式键，不猜默认栏、不返回 null
        assertEquals("栏·缺档", COLUMN_KEY_UNKNOWN)
    }
}
