package io.legado.app.ui.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BackupFilterPlanner] 纯 JVM 单测：规则匹配主路径 + 类别汇总 + 九类边界拒绝态 + 超容量超出量。
 * 断言回源生产件 KDoc 口径：黑名单先剔、白名单后筛、双命中黑名单优先留痕；类别空名 / 重复登记 /
 * 上限非正 / 负体积 / 筛选后空集各落对应 sealed 拒绝态，禁 null 兜底、禁静默降级。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class BackupFilterPlannerTest {

    /** 夹具快捷条目。 */
    private fun entry(category: String, label: String, size: Long) =
        BackupFilterEntry(category = category, label = label, byteSize = size)

    /** 夹具快捷判定：缺省上限 1000 字节。 */
    private fun plan(
        entries: List<BackupFilterEntry>,
        rules: BackupFilterRuleSet = BackupFilterRuleSet(),
        limit: Long = 1_000L,
    ) = BackupFilterPlanner.plan(entries, rules, limit)

    /** 夹具快捷取通过态；前置用，非通过态由调用方先判类型。 */
    private fun accepted(result: BackupFilterResult): BackupFilterResult.Accepted =
        result as BackupFilterResult.Accepted

    /** 夹具快捷取超容量态；前置用。 */
    private fun overCapacity(result: BackupFilterResult): BackupFilterResult.OverCapacity =
        result as BackupFilterResult.OverCapacity

    // ─────────────────────────── 匹配主路径 ───────────────────────────

    @Test
    fun `accepts all entries when rules empty`() {
        val entries = listOf(
            entry("Book", "书 A", 100L),
            entry("Chapter", "章 B", 200L),
            entry("Bookmark", "签 C", 50L),
        )
        val result = accepted(plan(entries))
        assertEquals(3, result.kept.size)
        assertEquals(0, result.excluded.size)
        assertEquals(350L, result.keptBytes)
        assertEquals(0L, result.excludedBytes)
    }

    @Test
    fun `excludes blacklisted category`() {
        val entries = listOf(
            entry("Book", "书 A", 100L),
            entry("Chapter", "章 B", 200L),
            entry("Bookmark", "签 C", 50L),
        )
        val rules = BackupFilterRuleSet(excludedCategories = listOf("Book"))
        val result = accepted(plan(entries, rules))
        assertEquals(2, result.kept.size)
        assertEquals(listOf("书 A"), result.excluded.map { it.label })
        assertEquals(250L, result.keptBytes)
        assertEquals(100L, result.excludedBytes)
    }

    @Test
    fun `keeps only whitelisted categories`() {
        val entries = listOf(
            entry("Book", "书 A", 100L),
            entry("Chapter", "章 B", 200L),
            entry("Book", "书 D", 60L),
        )
        val rules = BackupFilterRuleSet(allowedCategories = listOf("Book"))
        val result = accepted(plan(entries, rules))
        assertEquals(2, result.kept.size)
        assertEquals(listOf("章 B"), result.excluded.map { it.label })
        assertEquals(160L, result.keptBytes)
    }

    @Test
    fun `aggregates bytes by category in first occurrence order`() {
        val entries = listOf(
            entry("Book", "书 A", 100L),
            entry("Chapter", "章 B", 50L),
            entry("Book", "书 D", 200L),
        )
        val result = accepted(plan(entries))
        assertEquals(listOf("Book", "Chapter"), result.byCategory.map { it.category })
        assertEquals(300L, result.byCategory.single { it.category == "Book" }.byteTotal)
        assertEquals(50L, result.byCategory.single { it.category == "Chapter" }.byteTotal)
    }

    @Test
    fun `accepted carries excluded entry list and bytes`() {
        val entries = listOf(
            entry("Annotation", "批 A", 30L),
            entry("Progress", "进 B", 70L),
            entry("Annotation", "批 C", 20L),
        )
        val rules = BackupFilterRuleSet(excludedCategories = listOf("Annotation"))
        val result = accepted(plan(entries, rules))
        assertEquals(listOf("批 A", "批 C"), result.excluded.map { it.label })
        assertEquals(50L, result.excludedBytes)
        assertEquals(70L, result.keptBytes)
    }

    @Test
    fun `dual hit single entry excluded under blacklist priority`() {
        val entries = listOf(entry("Book", "书 A", 100L))
        val rules = BackupFilterRuleSet(
            allowedCategories = listOf("Book"),
            excludedCategories = listOf("Book"),
        )
        val result = plan(entries, rules)
        assertTrue(result is BackupFilterResult.EmptyAfterFilter)
        val empty = result as BackupFilterResult.EmptyAfterFilter
        assertEquals(1, empty.excludedCount)
        assertEquals(100L, empty.excludedBytes)
    }

    @Test
    fun `dual hit on mixed batch records note on accepted result`() {
        val entries = listOf(
            entry("Book", "书 A", 100L),
            entry("Chapter", "章 B", 200L),
        )
        val rules = BackupFilterRuleSet(
            allowedCategories = listOf("Book", "Chapter"),
            excludedCategories = listOf("Book"),
        )
        val result = accepted(plan(entries, rules))
        assertEquals(listOf("书 A"), result.excluded.map { it.label })
        assertTrue(result.notes.any { it.contains("黑名单优先") })
        assertTrue(result.notes.any { it.contains("Book") })
    }

    @Test
    fun `trims category before matching`() {
        val entries = listOf(entry(" Book ", "书 A", 100L))
        val rules = BackupFilterRuleSet(allowedCategories = listOf("Book"))
        val result = accepted(plan(entries, rules))
        assertEquals(1, result.kept.size)
        assertEquals(0, result.excluded.size)
    }

    // ─────────────────────────── 边界拒绝态 ───────────────────────────

    @Test
    fun `rejects entry with blank category`() {
        val entries = listOf(entry("   ", "书 A", 100L))
        val result = plan(entries)
        assertTrue(result is BackupFilterResult.EmptyCategoryName)
        assertEquals(
            listOf("书 A"),
            (result as BackupFilterResult.EmptyCategoryName).offendingLabels,
        )
    }

    @Test
    fun `rejects rule blank category name`() {
        val entries = listOf(entry("Book", "书 A", 100L))
        val rules = BackupFilterRuleSet(excludedCategories = listOf("  "))
        val result = plan(entries, rules)
        assertTrue(result is BackupFilterResult.EmptyCategoryName)
        assertTrue(
            (result as BackupFilterResult.EmptyCategoryName).offendingLabels.any {
                it.startsWith("黑名单#")
            },
        )
    }

    @Test
    fun `rejects duplicate category registered in rule`() {
        val entries = listOf(entry("Book", "书 A", 100L))
        val rules = BackupFilterRuleSet(allowedCategories = listOf("Book", "Book"))
        val result = plan(entries, rules)
        assertTrue(result is BackupFilterResult.DuplicateCategory)
        assertEquals(
            listOf("Book"),
            (result as BackupFilterResult.DuplicateCategory).duplicates,
        )
    }

    @Test
    fun `rejects zero capacity limit`() {
        val entries = listOf(entry("Book", "书 A", 100L))
        val result = plan(entries, limit = 0L)
        assertTrue(result is BackupFilterResult.InvalidCapacityLimit)
        assertEquals(0L, (result as BackupFilterResult.InvalidCapacityLimit).limit)
    }

    @Test
    fun `rejects negative capacity limit`() {
        val entries = listOf(entry("Book", "书 A", 100L))
        val result = plan(entries, limit = -8L)
        assertTrue(result is BackupFilterResult.InvalidCapacityLimit)
        assertEquals(-8L, (result as BackupFilterResult.InvalidCapacityLimit).limit)
    }

    @Test
    fun `rejects negative entry size`() {
        val entries = listOf(
            entry("Book", "书 A", -5L),
            entry("Chapter", "章 B", 200L),
        )
        val result = plan(entries)
        assertTrue(result is BackupFilterResult.InvalidEntrySize)
        assertEquals(
            listOf("书 A"),
            (result as BackupFilterResult.InvalidEntrySize).offendingLabels,
        )
    }

    @Test
    fun `empty after filter when every entry excluded`() {
        val entries = listOf(
            entry("Book", "书 A", 100L),
            entry("Chapter", "章 B", 200L),
        )
        val rules = BackupFilterRuleSet(excludedCategories = listOf("Book", "Chapter"))
        val result = plan(entries, rules)
        assertTrue(result is BackupFilterResult.EmptyAfterFilter)
        val empty = result as BackupFilterResult.EmptyAfterFilter
        assertEquals(2, empty.excludedCount)
        assertEquals(300L, empty.excludedBytes)
    }

    @Test
    fun `over capacity reports excess bytes`() {
        val entries = listOf(
            entry("Book", "书 A", 180L),
            entry("Chapter", "章 B", 120L),
        )
        val result = plan(entries, limit = 200L)
        assertTrue(result is BackupFilterResult.OverCapacity)
        val over = overCapacity(result)
        assertEquals(300L, over.keptBytes)
        assertEquals(200L, over.limit)
        assertEquals(100L, over.excessBytes)
    }

    @Test
    fun `over capacity still reports per category totals`() {
        val entries = listOf(
            entry("Book", "书 A", 180L),
            entry("Book", "书 D", 100L),
            entry("Chapter", "章 B", 120L),
        )
        val result = plan(entries, limit = 200L)
        val over = overCapacity(result)
        assertEquals(listOf("Book", "Chapter"), over.byCategory.map { it.category })
        assertEquals(280L, over.byCategory.single { it.category == "Book" }.byteTotal)
        assertEquals(120L, over.byCategory.single { it.category == "Chapter" }.byteTotal)
    }

    @Test
    fun `empty input rejected`() {
        val result = plan(emptyList())
        assertTrue(result is BackupFilterResult.EmptyInput)
    }

    @Test
    fun `keeps zero byte entry as valid`() {
        val entries = listOf(entry("Bookmark", "签 A", 0L))
        val result = accepted(plan(entries))
        assertEquals(1, result.kept.size)
        assertEquals(0L, result.keptBytes)
    }

    @Test
    fun `accepts when kept bytes exactly equal limit`() {
        val entries = listOf(
            entry("Book", "书 A", 120L),
            entry("Chapter", "章 B", 80L),
        )
        val result = accepted(plan(entries, limit = 200L))
        assertEquals(2, result.kept.size)
        assertEquals(200L, result.keptBytes)
    }

    @Test
    fun `excluded zero byte entry counted in excluded bytes`() {
        val entries = listOf(
            entry("Annotation", "批 A", 0L),
            entry("Progress", "进 B", 70L),
        )
        val rules = BackupFilterRuleSet(excludedCategories = listOf("Annotation"))
        val result = accepted(plan(entries, rules))
        assertEquals(1, result.excluded.size)
        assertEquals(0L, result.excludedBytes)
        assertEquals(70L, result.keptBytes)
    }
}
