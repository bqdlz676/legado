package io.legado.app.ui.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字体列表筛选器单测（WB48）。
 *
 * 覆盖：无筛选全部、单来源筛选、多来源 OR、仅可用、仅不可用、体积上限、组合 AND、
 * 空结果态、可用性冲突拒绝、非法体积档拒绝、筛后保序、幂等、记忆恢复命中、
 * 记忆非法回落全部、未知来源快照回落、快照可用性冲突回落、体积档边界、负数字节拒绝、
 * 空结果与拒绝不混态、无条件快照还原。纯 JVM 驱动 [FontListFilter]，不依赖 Robolectric 与 Android 框架。
 */
class FontListFilterTest {

    private companion object {
        const val KB = 1024L
        const val MB = 1024L * KB
    }

    private fun item(
        id: String,
        source: FontListSource,
        available: Boolean,
        bytes: Long,
    ): FontListItem = FontListItem(
        id = id,
        displayName = "字体-$id",
        source = source,
        available = available,
        bytes = bytes,
    )

    /** 固定夹具：覆盖三来源 × 可用 / 不可用 × 轻 / 重体积，顺序即输入原序。 */
    private val fixtures: List<FontListItem> = listOf(
        item("a1", FontListSource.SYSTEM, available = true, bytes = 512 * KB),
        item("a2", FontListSource.SYSTEM, available = false, bytes = 3 * MB),
        item("b1", FontListSource.CUSTOM, available = true, bytes = 1536 * KB),
        item("b2", FontListSource.CUSTOM, available = false, bytes = 512 * KB),
        item("c1", FontListSource.BUILTIN, available = true, bytes = 2 * MB),
        item("c2", FontListSource.BUILTIN, available = false, bytes = 2560 * KB),
    )

    private fun query(
        sources: Set<FontListSource> = emptySet(),
        onlyAvailable: Boolean = false,
        onlyUnavailable: Boolean = false,
        tier: String = SizeTier.UNLIMITED.name,
    ) = FilterQuery(
        sources = sources,
        onlyAvailable = onlyAvailable,
        onlyUnavailable = onlyUnavailable,
        sizeTierName = tier,
    )

    private fun snapshot(
        sourceNames: Set<String> = emptySet(),
        onlyAvailable: Boolean = false,
        onlyUnavailable: Boolean = false,
        tierName: String = SizeTier.UNLIMITED.name,
    ) = FilterSnapshot(
        sourceNames = sourceNames,
        onlyAvailable = onlyAvailable,
        onlyUnavailable = onlyUnavailable,
        sizeTierName = tierName,
    )

    private fun ids(state: FontListFilterState): List<String> = when (state) {
        is FontListFilterState.All -> state.items.map { it.id }
        is FontListFilterState.Filtered -> state.items.map { it.id }
        is FontListFilterState.EmptyResult -> emptyList()
        is FontListFilterState.Rejected -> emptyList()
    }

    // ---------- 无条件 / 全部 ----------

    @Test
    fun `unconditional query returns all items in original order`() {
        val state = FontListFilter.apply(fixtures, query())

        assertTrue(state is FontListFilterState.All)
        val all = state as FontListFilterState.All
        assertEquals(6, all.totalCount)
        assertFalse(all.restoredFallback)
        assertEquals(listOf("a1", "a2", "b1", "b2", "c1", "c2"), all.items.map { it.id })
    }

    // ---------- 来源筛选 ----------

    @Test
    fun `filter by single source keeps only that source`() {
        val state = FontListFilter.apply(
            fixtures,
            query(sources = setOf(FontListSource.SYSTEM)),
        )

        assertTrue(state is FontListFilterState.Filtered)
        val filtered = state as FontListFilterState.Filtered
        assertEquals(2, filtered.hitCount)
        assertEquals(listOf("a1", "a2"), filtered.items.map { it.id })
    }

    @Test
    fun `multiple sources combine with OR`() {
        val state = FontListFilter.apply(
            fixtures,
            query(sources = setOf(FontListSource.SYSTEM, FontListSource.CUSTOM)),
        )

        val filtered = state as FontListFilterState.Filtered
        assertEquals(4, filtered.hitCount)
        assertEquals(listOf("a1", "a2", "b1", "b2"), filtered.items.map { it.id })
    }

    // ---------- 可用性筛选 ----------

    @Test
    fun `only available keeps available items`() {
        val state = FontListFilter.apply(fixtures, query(onlyAvailable = true))

        val filtered = state as FontListFilterState.Filtered
        assertEquals(3, filtered.hitCount)
        assertEquals(listOf("a1", "b1", "c1"), filtered.items.map { it.id })
    }

    @Test
    fun `only unavailable keeps unavailable items`() {
        val state = FontListFilter.apply(fixtures, query(onlyUnavailable = true))

        val filtered = state as FontListFilterState.Filtered
        assertEquals(3, filtered.hitCount)
        assertEquals(listOf("a2", "b2", "c2"), filtered.items.map { it.id })
    }

    // ---------- 体积上限 ----------

    @Test
    fun `size tier up to one megabyte keeps light items`() {
        val state = FontListFilter.apply(
            fixtures,
            query(tier = SizeTier.UP_TO_1MB.name),
        )

        val filtered = state as FontListFilterState.Filtered
        assertEquals(2, filtered.hitCount)
        assertEquals(listOf("a1", "b2"), filtered.items.map { it.id })
    }

    @Test
    fun `one megabyte boundary value matches but one byte over does not`() {
        val exact = listOf(item("x", FontListSource.BUILTIN, available = true, bytes = FontListFilterSpec.ONE_MB_BYTES))
        val over = listOf(item("y", FontListSource.BUILTIN, available = true, bytes = FontListFilterSpec.ONE_MB_BYTES + 1))

        val exactState = FontListFilter.apply(exact, query(tier = SizeTier.UP_TO_1MB.name))
        assertTrue(exactState is FontListFilterState.Filtered)
        assertEquals(1, (exactState as FontListFilterState.Filtered).hitCount)

        val overState = FontListFilter.apply(over, query(tier = SizeTier.UP_TO_1MB.name))
        assertTrue(overState is FontListFilterState.EmptyResult)
    }

    // ---------- 组合 AND ----------

    @Test
    fun `source availability and size combine with AND`() {
        val state = FontListFilter.apply(
            fixtures,
            query(
                sources = setOf(FontListSource.CUSTOM),
                onlyAvailable = true,
                tier = SizeTier.UP_TO_2MB.name,
            ),
        )

        val filtered = state as FontListFilterState.Filtered
        assertEquals(1, filtered.hitCount)
        assertEquals(listOf("b1"), filtered.items.map { it.id })
    }

    // ---------- 空结果态 ----------

    @Test
    fun `no match yields empty result carrying condition and total count`() {
        val state = FontListFilter.apply(
            fixtures,
            query(
                sources = setOf(FontListSource.BUILTIN),
                onlyAvailable = true,
                tier = SizeTier.UP_TO_1MB.name,
            ),
        )

        assertTrue(state is FontListFilterState.EmptyResult)
        val empty = state as FontListFilterState.EmptyResult
        assertEquals(6, empty.totalCount)
        assertEquals(setOf(FontListSource.BUILTIN), empty.condition.sources)
        assertEquals(AvailabilityFilter.ONLY_AVAILABLE, empty.condition.availability)
        assertEquals(SizeTier.UP_TO_1MB, empty.condition.sizeTier)
    }

    // ---------- 拒绝分支 ----------

    @Test
    fun `conflicting availability selection is rejected`() {
        val state = FontListFilter.apply(
            fixtures,
            query(onlyAvailable = true, onlyUnavailable = true),
        )

        assertTrue(state is FontListFilterState.Rejected)
        val rejected = state as FontListFilterState.Rejected
        assertEquals(FilterRejectReason.CONFLICTING_AVAILABILITY, rejected.reason)
        assertTrue(rejected.query?.onlyAvailable == true)
        assertTrue(rejected.query?.onlyUnavailable == true)
    }

    @Test
    fun `invalid size tier name is rejected`() {
        val state = FontListFilter.apply(fixtures, query(tier = "UP_TO_4MB"))

        assertTrue(state is FontListFilterState.Rejected)
        val rejected = state as FontListFilterState.Rejected
        assertEquals(FilterRejectReason.INVALID_SIZE_TIER, rejected.reason)
        assertEquals("UP_TO_4MB", rejected.query?.sizeTierName)
    }

    @Test
    fun `negative item bytes are rejected`() {
        val broken = listOf(item("bad", FontListSource.SYSTEM, available = true, bytes = -1))

        val state = FontListFilter.apply(broken, query())

        assertTrue(state is FontListFilterState.Rejected)
        assertEquals(FilterRejectReason.NEGATIVE_ITEM_BYTES, (state as FontListFilterState.Rejected).reason)
    }

    @Test
    fun `rejected state is not mixed with empty result state`() {
        val rejected = FontListFilter.apply(
            fixtures,
            query(onlyAvailable = true, onlyUnavailable = true),
        )
        val empty = FontListFilter.apply(
            fixtures,
            query(sources = setOf(FontListSource.BUILTIN), tier = SizeTier.UP_TO_1MB.name),
        )

        assertTrue(rejected is FontListFilterState.Rejected)
        assertFalse(rejected is FontListFilterState.EmptyResult)
        assertTrue(empty is FontListFilterState.EmptyResult)
        assertFalse(empty is FontListFilterState.Rejected)
    }

    // ---------- 保序 / 幂等 ----------

    @Test
    fun `filtered result keeps relative original order`() {
        val state = FontListFilter.apply(
            fixtures,
            query(sources = setOf(FontListSource.SYSTEM, FontListSource.BUILTIN)),
        )

        assertEquals(listOf("a1", "a2", "c1", "c2"), ids(state))
    }

    @Test
    fun `same input produces identical result idempotently`() {
        val q = query(
            sources = setOf(FontListSource.CUSTOM),
            onlyUnavailable = true,
            tier = SizeTier.UP_TO_2MB.name,
        )

        val first = FontListFilter.apply(fixtures, q)
        val second = FontListFilter.apply(fixtures, q)

        assertEquals(ids(first), ids(second))
        val firstFiltered = first as FontListFilterState.Filtered
        val secondFiltered = second as FontListFilterState.Filtered
        assertEquals(firstFiltered.hitCount, secondFiltered.hitCount)
        assertEquals(firstFiltered.condition, secondFiltered.condition)
    }

    // ---------- 记忆恢复 ----------

    @Test
    fun `restore valid snapshot applies remembered condition`() {
        val state = FontListFilter.restore(
            fixtures,
            snapshot(sourceNames = setOf(FontListSource.CUSTOM.name), onlyAvailable = true),
        )

        assertTrue(state is FontListFilterState.Filtered)
        val filtered = state as FontListFilterState.Filtered
        assertEquals(1, filtered.hitCount)
        assertEquals(listOf("b1"), filtered.items.map { it.id })
    }

    @Test
    fun `restore invalid tier falls back to all and marks fallback`() {
        val state = FontListFilter.restore(fixtures, snapshot(tierName = "UP_TO_4MB"))

        assertTrue(state is FontListFilterState.All)
        val all = state as FontListFilterState.All
        assertTrue(all.restoredFallback)
        assertEquals(6, all.totalCount)
        assertEquals(listOf("a1", "a2", "b1", "b2", "c1", "c2"), all.items.map { it.id })
    }

    @Test
    fun `restore unknown source name falls back to all`() {
        val state = FontListFilter.restore(
            fixtures,
            snapshot(sourceNames = setOf("READABLE_FONT")),
        )

        val all = state as FontListFilterState.All
        assertTrue(all.restoredFallback)
        assertEquals(6, all.totalCount)
    }

    @Test
    fun `restore conflicting availability snapshot falls back to all`() {
        val state = FontListFilter.restore(
            fixtures,
            snapshot(onlyAvailable = true, onlyUnavailable = true),
        )

        val all = state as FontListFilterState.All
        assertTrue(all.restoredFallback)
        assertEquals(6, all.totalCount)
    }

    @Test
    fun `restore unconditional snapshot returns all without fallback mark`() {
        val state = FontListFilter.restore(fixtures, snapshot())

        val all = state as FontListFilterState.All
        assertFalse(all.restoredFallback)
        assertEquals(6, all.totalCount)
    }
}
