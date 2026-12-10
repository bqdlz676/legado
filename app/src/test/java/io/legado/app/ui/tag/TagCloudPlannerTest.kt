package io.legado.app.ui.tag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB311 · 标签云计划状态机单测：同名累加、权重分档、超上限取前 N、零权重剔除、并列稳定序、
 * 全零权重、幂等、确定序，以及空清单 / 空白名 / 负权重 / 累加溢出 / 上限为 0 / 档数非法
 * 六类边界拒绝分支。
 *
 * 纯 JVM，不引平台 / 视图类型；断言既断状态类型，也断标签清单、累加权重、档位下标、名次与
 * 留痕计数，不断 `!= null` 这类恒真条件。
 */
class TagCloudPlannerTest {

    private fun entry(name: String, weight: Long): TagCloudEntry =
        TagCloudEntry(name = name, weight = weight)

    private fun plan(
        entries: List<TagCloudEntry>,
        maxDisplay: Int = 50,
        tierCount: Int = 3,
    ): TagCloudState = TagCloudPlanner.plan(entries, maxDisplay, tierCount)

    private fun planned(state: TagCloudState): TagCloudState.Planned =
        state as TagCloudState.Planned

    private fun rejected(state: TagCloudState): TagCloudState.Rejected =
        state as TagCloudState.Rejected

    private fun TagCloudState.Planned.entryByName(name: String): PlannedTag =
        entries.first { it.name == name }

    // ── 主路径 ──

    @Test
    fun `同名标签权重累加为单条且权重相加`() {
        val entries = listOf(
            entry("甲", 5L),
            entry("甲", 3L),
            entry("乙", 2L),
        )

        val result = planned(plan(entries))

        assertEquals(2, result.entries.size)
        assertEquals(8L, result.entryByName("甲").weight)
        assertEquals(2L, result.entryByName("乙").weight)
        assertEquals(2, result.mergedCount)
        assertEquals(0, result.zeroWeightCount)
        assertFalse(result.allZeroWeight)
    }

    @Test
    fun `权重按极差归一到最高最低与中间档`() {
        val entries = listOf(
            entry("低", 1L),
            entry("高", 100L),
            entry("中", 50L),
        )

        val result = planned(plan(entries, tierCount = 3))

        assertEquals(2, result.entryByName("高").tierIndex)
        assertEquals(0, result.entryByName("低").tierIndex)
        assertEquals(1, result.entryByName("中").tierIndex)
    }

    @Test
    fun `超上限按权重取前N并回读截断条数`() {
        val entries = listOf(
            entry("t1", 50L),
            entry("t2", 40L),
            entry("t3", 30L),
            entry("t4", 20L),
            entry("t5", 10L),
        )

        val result = planned(plan(entries, maxDisplay = 3))

        assertEquals(listOf("t1", "t2", "t3"), result.entries.map { it.name })
        assertEquals(2, result.truncatedCount)
    }

    @Test
    fun `零权重标签不展示并计入零权重留痕`() {
        val entries = listOf(
            entry("零", 0L),
            entry("重", 7L),
        )

        val result = planned(plan(entries))

        assertEquals(listOf("重"), result.entries.map { it.name })
        assertEquals(1, result.zeroWeightCount)
        assertEquals(2, result.mergedCount)
    }

    @Test
    fun `并列权重按标签名升序稳定排序`() {
        val entries = listOf(
            entry("C", 5L),
            entry("A", 5L),
            entry("B", 5L),
        )

        val result = planned(plan(entries))

        assertEquals(listOf("A", "B", "C"), result.entries.map { it.name })
    }

    @Test
    fun `全零权重返回空计划并显式全零标记`() {
        val entries = listOf(
            entry("甲", 0L),
            entry("乙", 0L),
        )

        val result = planned(plan(entries))

        assertTrue(result.entries.isEmpty())
        assertTrue(result.allZeroWeight)
        assertEquals(2, result.zeroWeightCount)
        assertEquals(2, result.mergedCount)
        assertEquals(0, result.truncatedCount)
    }

    @Test
    fun `同一输入两次计算幂等逐字段一致`() {
        val entries = listOf(
            entry("甲", 6L),
            entry("乙", 4L),
            entry("甲", 2L),
        )
        val first = planned(plan(entries))
        val second = planned(plan(entries))

        assertEquals(first.entries, second.entries)
        assertEquals(first.mergedCount, second.mergedCount)
        assertEquals(first.zeroWeightCount, second.zeroWeightCount)
        assertEquals(first.truncatedCount, second.truncatedCount)
        assertEquals(first.allZeroWeight, second.allZeroWeight)
    }

    @Test
    fun `不同插入序确定序一致不依赖集合hash序`() {
        val orderA = listOf(entry("丙", 30L), entry("甲", 50L), entry("乙", 40L))
        val orderB = listOf(entry("乙", 40L), entry("丙", 30L), entry("甲", 50L))

        val a = planned(plan(orderA))
        val b = planned(plan(orderB))

        assertEquals(a.entries.map { it.name }, b.entries.map { it.name })
        assertEquals(a.entries.map { it.weight }, b.entries.map { it.weight })
    }

    // ── 拒绝分支 ──

    @Test
    fun `空条目集拒绝空集原因码`() {
        val result = rejected(plan(emptyList()))

        assertEquals(TagCloudRejectReason.EMPTY_ENTRIES, result.reason)
        assertTrue(result.detail.isNotEmpty())
    }

    @Test
    fun `标签名为空白拒绝`() {
        val entries = listOf(entry("甲", 3L), entry("  ", 2L))

        val result = rejected(plan(entries))

        assertEquals(TagCloudRejectReason.BLANK_NAME, result.reason)
        assertTrue(result.detail.contains("空白"))
    }

    @Test
    fun `负权重拒绝不钳零兜底`() {
        val entries = listOf(entry("甲", -1L))

        val result = rejected(plan(entries))

        assertEquals(TagCloudRejectReason.NEGATIVE_WEIGHT, result.reason)
        assertTrue(result.detail.contains("-1"))
    }

    @Test
    fun `同名累加溢出拒绝`() {
        val entries = listOf(
            entry("甲", Long.MAX_VALUE),
            entry("甲", 1L),
        )

        val result = rejected(plan(entries))

        assertEquals(TagCloudRejectReason.WEIGHT_OVERFLOW, result.reason)
        assertTrue(result.detail.contains("溢出"))
    }

    @Test
    fun `展示上限为0拒绝`() {
        val entries = listOf(entry("甲", 3L))

        val result = rejected(plan(entries, maxDisplay = 0))

        assertEquals(TagCloudRejectReason.INVALID_LIMIT, result.reason)
        assertTrue(result.detail.contains("0"))
    }

    @Test
    fun `展示上限为负拒绝`() {
        val entries = listOf(entry("甲", 3L))

        val result = rejected(plan(entries, maxDisplay = -3))

        assertEquals(TagCloudRejectReason.INVALID_LIMIT, result.reason)
        assertTrue(result.detail.isNotEmpty())
    }

    @Test
    fun `字号档数为0拒绝`() {
        val entries = listOf(entry("甲", 3L))

        val result = rejected(plan(entries, tierCount = 0))

        assertEquals(TagCloudRejectReason.INVALID_TIER_COUNT, result.reason)
        assertTrue(result.detail.contains("0"))
    }

    @Test
    fun `字号档数为负拒绝`() {
        val entries = listOf(entry("甲", 3L))

        val result = rejected(plan(entries, tierCount = -2))

        assertEquals(TagCloudRejectReason.INVALID_TIER_COUNT, result.reason)
        assertTrue(result.detail.isNotEmpty())
    }

    @Test
    fun `字号档数超硬顶拒绝`() {
        val entries = listOf(entry("甲", 3L))

        val result = rejected(plan(entries, tierCount = TagCloudLimits.MAX_TIER_COUNT + 1))

        assertEquals(TagCloudRejectReason.INVALID_TIER_COUNT, result.reason)
        assertTrue(result.detail.contains(TagCloudLimits.MAX_TIER_COUNT.toString()))
    }

    // ── 边界与序 ──

    @Test
    fun `单标签入选名次为1档位在档数内`() {
        val result = planned(plan(listOf(entry("孤", 9L)), tierCount = 3))

        assertEquals(1, result.entries.size)
        assertEquals(1, result.entries.first().rank)
        assertTrue(result.entries.first().tierIndex in 0..2)
    }

    @Test
    fun `条数恰为上限不截断`() {
        val entries = listOf(entry("a", 3L), entry("b", 2L), entry("c", 1L))

        val result = planned(plan(entries, maxDisplay = 3))

        assertEquals(3, result.entries.size)
        assertEquals(0, result.truncatedCount)
    }

    @Test
    fun `剔除零权重后正权重仍按序取前N`() {
        val entries = listOf(
            entry("甲", 0L),
            entry("乙", 60L),
            entry("丙", 50L),
            entry("丁", 40L),
        )

        val result = planned(plan(entries, maxDisplay = 2))

        assertEquals(listOf("乙", "丙"), result.entries.map { it.name })
        assertEquals(1, result.zeroWeightCount)
    }

    @Test
    fun `全同权重落中位档不抽签`() {
        val entries = listOf(entry("甲", 5L), entry("乙", 5L), entry("丙", 5L))

        val result = planned(plan(entries, tierCount = 3))

        assertTrue(result.entries.all { it.tierIndex == 1 })
    }

    @Test
    fun `单档表所有标签落0档`() {
        val entries = listOf(entry("甲", 5L), entry("乙", 9L))

        val result = planned(plan(entries, tierCount = 1))

        assertTrue(result.entries.all { it.tierIndex == 0 })
        assertEquals(1, result.tierCount)
    }
}
