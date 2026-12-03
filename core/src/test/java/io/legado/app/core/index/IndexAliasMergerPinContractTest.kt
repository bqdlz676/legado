package io.legado.app.core.index

import io.legado.app.core.index.IndexAliasState.AliasConflict
import io.legado.app.core.index.IndexAliasState.AliasEntry
import io.legado.app.core.index.IndexAliasState.AliasMergeEvent
import io.legado.app.core.index.IndexAliasState.AliasMergeResult
import io.legado.app.core.index.IndexAliasState.MAX_ENTRIES
import io.legado.app.core.index.IndexAliasState.RejectReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [IndexAliasMerger] 回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，
 * 不引 android / androidx / io.legado.app.ui.* 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [IndexAliasMerger] / [IndexAliasState]
 * 既有公开入口的分支行为逐条钉死；每条断言注释标注被 pin 的源码文件与行号。阈值沿用
 * [MAX_ENTRIES] 当前取值；源码常量无注释处写「沿用既有实现，不新增口径」。
 *
 * 〔覆盖〕正常路径（归一并挂别名、多条同主累加取最小）、边界值（空主名混入、负次数 / 负
 * 首现序兜底、上限等值与超一条）、拒绝分支（整体拒绝 EMPTY_MAIN / SELF_ALIAS、自并
 * 拒绝、双主冲突并列剥离、环路拒绝带路径）、确定序（三键排序、同输入幂等）。
 */
class IndexAliasMergerPinContractTest {

    private fun entry(
        mainName: String,
        aliases: List<String> = emptyList(),
        occurrence: Int = 0,
        firstChapterOrder: Int = 0,
    ) = AliasEntry(
        mainName = mainName,
        aliases = aliases,
        occurrence = occurrence,
        firstChapterOrder = firstChapterOrder,
    )

    private fun asMerged(result: AliasMergeResult) = when (result) {
        is AliasMergeResult.Merged -> result
        else -> error("预期 Merged，实得 $result")
    }

    private fun asConflict(result: AliasMergeResult) = when (result) {
        is AliasMergeResult.Conflict -> result
        else -> error("预期 Conflict，实得 $result")
    }

    private fun asCycleRejected(result: AliasMergeResult) = when (result) {
        is AliasMergeResult.CycleRejected -> result
        else -> error("预期 CycleRejected，实得 $result")
    }

    private fun asCapped(result: AliasMergeResult) = when (result) {
        is AliasMergeResult.Capped -> result
        else -> error("预期 Capped，实得 $result")
    }

    private fun asRejected(result: AliasMergeResult) = when (result) {
        is AliasMergeResult.Rejected -> result
        else -> error("预期 Rejected，实得 $result")
    }

    // ---- 归一公开入口 ----

    /** 全角 ASCII 归半角并折叠小写；全角空格归半角；词面内连续空白压一并裁首尾。 */
    @Test
    fun pin_normalize_fullWidthAsciiSpaceAndWhitespace_compact() {
        // IndexAliasMerger.kt:196 全角空格 U+3000 归半角空格
        // IndexAliasMerger.kt:197-198 全角 ASCII（U+FF01–FF5E）减偏移转半角并小写折叠
        // IndexAliasMerger.kt:199 普通空白归半角空格
        // IndexAliasMerger.kt:204 连续空白压成一个并首尾裁掉
        assertEquals("sparta", IndexAliasMerger.normalize("ＳＰＡＲＴＡ"))
        assertEquals("a b", IndexAliasMerger.normalize("ａ　 ｂ"))
        assertEquals("x y", IndexAliasMerger.normalize("  x   y  "))
    }

    /** CJK 字符原样保留；ASCII 走简单小写；同串两次归一逐字符一致（确定性）。 */
    @Test
    fun pin_normalize_cjkKeptAsciiLowercase_deterministic() {
        // IndexAliasMerger.kt:200 非全角字符走 lowercaseChar，CJK 保留原样
        // IndexAliasMerger.kt:189 确定性：不走区域性大小写规则，同串两次归一一致
        assertEquals("诸葛亮", IndexAliasMerger.normalize("诸葛亮"))
        assertEquals("zhuge", IndexAliasMerger.normalize("ZhuGe"))
        assertEquals(IndexAliasMerger.normalize("ZhuGe 孔明"), IndexAliasMerger.normalize("ZhuGe 孔明"))
    }

    // ---- 正常路径 ----

    /** 空主名条目留痕剔除，干净条目照常入表；空主名事件可回查。 */
    @Test
    fun pin_merge_mixedEmptyMainAndValid_keepsValidWithMainEmptyEvent() {
        // IndexAliasMerger.kt:60-64 归一主名为空 → MainEmpty 事件并剔出归并表
        // IndexAliasMerger.kt:65 非空主名入分组
        val result = asMerged(IndexAliasMerger.merge(listOf(entry("   "), entry("典韦"))))
        assertEquals(1, result.entries.size)
        assertEquals("典韦", result.entries.first().mainName)
        assertTrue(result.events.any { it is AliasMergeEvent.MainEmpty && it.rawMainName == "   " })
    }

    /** 多条同主：次数累加、首现序取最小、别名取并集保序去重。 */
    @Test
    fun pin_sameMain_accumulateOccurrence_minOrder_unionAliases() {
        // IndexAliasMerger.kt:73 同主名 occurrence 累加（coerceAtLeast(0) 后求和）
        // IndexAliasMerger.kt:74 同主名 firstChapterOrder 取最小
        // IndexAliasMerger.kt:77-80 别名归一后保序去重并入别名表
        val result = asMerged(
            IndexAliasMerger.merge(
                listOf(
                    entry("曹操", listOf("孟德"), occurrence = 3, firstChapterOrder = 5),
                    entry("曹操", listOf("阿瞒"), occurrence = 2, firstChapterOrder = 2),
                ),
            ),
        )
        val e = result.entries.first()
        assertEquals(5, e.occurrence)
        assertEquals(2, e.firstChapterOrder)
        assertEquals(listOf("孟德", "阿瞒"), e.aliases)
    }

    // ---- 拒绝分支 ----

    /** 整批无可保留条目：空主名与自并同时存在时原因码按 EMPTY_MAIN 优先，两类原文都留痕。 */
    @Test
    fun pin_rejectAll_emptyMainPrecedenceOverSelfAlias() {
        // IndexAliasMerger.kt:98-99 无可保留条目；emptyMainNames 非空 → EMPTY_MAIN 优先
        // IndexAliasMerger.kt:104-109 Rejected 带 reason / message / rawMainNames / events
        val result = asRejected(
            IndexAliasMerger.merge(listOf(entry("   "), entry("自并号", listOf("自并号")))),
        )
        assertEquals(RejectReason.EMPTY_MAIN, result.reason)
        assertEquals(listOf("   ", "自并号"), result.rawMainNames)
    }

    /** 别名归一后与自身主名相同：该条自并拒绝，不把主名挂成自己别名，事件留痕。 */
    @Test
    fun pin_selfAlias_rejectedWithEventAndRawName() {
        // IndexAliasMerger.kt:82-87 归一别名 == 归一主名 → SelfAliasRejected 事件并 continue
        val result = asRejected(IndexAliasMerger.merge(entry("诸葛亮", listOf("诸葛亮"))))
        assertEquals(RejectReason.SELF_ALIAS, result.reason)
        assertEquals(listOf("诸葛亮"), result.rawMainNames)
        assertTrue(
            result.events.any {
                it is AliasMergeEvent.SelfAliasRejected && it.mainName == "诸葛亮"
            },
        )
    }

    /** 同一别名指向两个主条：冲突清单并列不替选；涉冲突别名从各主条别名表剥离。 */
    @Test
    fun pin_conflict_contestedAliasListedAndStripped() {
        // IndexAliasMerger.kt:121-128 指向 ≥2 主条的别名进 conflicts 并列留痕
        // IndexAliasMerger.kt:129-135 冲突别名从保留条目别名表剥离，不静默挂主
        val result = asConflict(
            IndexAliasMerger.merge(
                listOf(entry("诸葛亮", listOf("孔明")), entry("诸葛孔明", listOf("孔明"))),
            ),
        )
        assertEquals(1, result.conflicts.size)
        val conflict: AliasConflict = result.conflicts.first()
        assertEquals("孔明", conflict.alias)
        assertEquals(setOf("诸葛亮", "诸葛孔明"), conflict.mainKeys.toSet())
        result.entries.forEach { assertFalse(it.aliases.contains("孔明")) }
        assertTrue(result.events.any { it is AliasMergeEvent.ConflictDetected })
    }

    /** 别名链成环：拒绝态带首尾相接环路径；环上条目剔除，环外干净条目保留。 */
    @Test
    fun pin_cycle_pathClosed_survivorsKept() {
        // IndexAliasMerger.kt:140-149 检出环 → CycleRejected(cycle, 环外排序条目, events)
        // IndexAliasMerger.kt:233-235 回边落当前栈 → 环路径首尾相接
        val result = asCycleRejected(
            IndexAliasMerger.merge(
                listOf(entry("甲", listOf("乙")), entry("乙", listOf("丙")), entry("丙", listOf("甲")), entry("典韦")),
            ),
        )
        assertEquals("甲", result.cycle.first())
        assertEquals("甲", result.cycle.last())
        assertTrue(result.cycle.contains("乙"))
        assertTrue(result.cycle.contains("丙"))
        assertTrue(result.entries.any { it.mainName == "典韦" })
        assertFalse(result.entries.any { it.mainName in listOf("甲", "乙", "丙") })
        assertTrue(result.events.any { it is AliasMergeEvent.CycleFound })
    }

    // ---- 上限触顶 ----

    /** 上限按「> MAX_ENTRIES」截断：恰 500 条不落 Capped；501 条尾部丢 1 条并留 DroppedByCap 事件。 */
    @Test
    fun pin_cap_boundary_exactlyMaxMerged_oneOverCapped() {
        // IndexAliasState.kt:39 MAX_ENTRIES = 500（兜底取值，沿用既有实现，不新增口径）
        // IndexAliasMerger.kt:157 sorted.size > cap 才截断（等值不触发）
        // IndexAliasMerger.kt:160 被截主键逐条发 DroppedByCap 事件
        // IndexAliasMerger.kt:161-167 Capped 带回 kept / mainCount / mergedAliasCount / dropped
        val atMax = asMerged(IndexAliasMerger.merge((0 until MAX_ENTRIES).map { entry("条目$it") }))
        assertEquals(MAX_ENTRIES, atMax.entries.size)

        val over = asCapped(IndexAliasMerger.merge((0..MAX_ENTRIES).map { entry("条目$it") }))
        assertEquals(MAX_ENTRIES, over.entries.size)
        assertEquals(1, over.dropped)
        assertTrue(over.events.any { it is AliasMergeEvent.DroppedByCap })
    }

    // ---- 确定序与兜底 ----

    /** 三键排序：次数降序 → 首现序升序 → 主名字典序升序。 */
    @Test
    fun pin_sort_threeKeys_orderFixed() {
        // IndexAliasMerger.kt:212 occurrence 降序
        // IndexAliasMerger.kt:213 firstChapterOrder 升序
        // IndexAliasMerger.kt:214 mainName 字典序升序
        val result = asMerged(
            IndexAliasMerger.merge(
                listOf(
                    entry("张飞", occurrence = 9, firstChapterOrder = 1),
                    entry("刘备", occurrence = 5, firstChapterOrder = 1),
                    entry("关羽", occurrence = 5, firstChapterOrder = 2),
                    entry("A项", occurrence = 5, firstChapterOrder = 1),
                ),
            ),
        )
        assertEquals(listOf("张飞", "A项", "刘备", "关羽"), result.entries.map { it.mainName })
    }

    /** 负次数 / 负首现序按 ≥0 兜底，不把负数带进累计与排序。 */
    @Test
    fun pin_negativeOccurrenceAndOrder_flooredToZero() {
        // IndexAliasMerger.kt:73 occurrence.coerceAtLeast(0) 后求和
        // IndexAliasMerger.kt:74 firstChapterOrder.coerceAtLeast(0) 后取最小
        val result = asMerged(IndexAliasMerger.merge(entry("甲", occurrence = -3, firstChapterOrder = -2)))
        val e = result.entries.first()
        assertEquals(0, e.occurrence)
        assertEquals(0, e.firstChapterOrder)
    }

    /** 同输入两次归并逐字段一致（纯函数幂等），入参表不被就地改动。 */
    @Test
    fun pin_idempotent_twoRunsFieldEqual() {
        // IndexAliasMerger.kt:27 纯函数约束：同输入两次调用结论逐字段一致
        val batch = listOf(
            entry("诸葛亮", listOf("孔明"), occurrence = 4, firstChapterOrder = 2),
            entry("典韦", occurrence = 1, firstChapterOrder = 5),
        )
        assertEquals(IndexAliasMerger.merge(batch), IndexAliasMerger.merge(batch))
    }

    /** 冻结常量钉当前取值；沿用既有实现，不新增口径。 */
    @Test
    fun pin_constants_frozen() {
        // IndexAliasState.kt:39 MAX_ENTRIES = 500（兜底：规格切片无条目上限逐字条文）
        assertEquals(500, MAX_ENTRIES)
    }
}
