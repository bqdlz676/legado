package io.legado.app.ui.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 订阅源标签多选筛选决策表回归 pin2（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：既有 [FeedTagFilterMachineTest] 已覆盖并集命中、大小写 /
 * 空白归一、空标签 / 超长 / 超选 / 未知标签拒绝、计数聚合、字典序、清空事件等主路径；本件补钉
 * 既有测试未显式落锚的分支——全选态计数与源数、空标签拒绝留原值、长度上限触边与越界、超选拒绝、
 * 显式目录未知标签、目录内零命中空结果、排序后命中序列与被选标签、目录归一回源、清空事件等价、
 * 同输入两次幂等。阈值沿用既有实现，不新增口径。
 * 断言逐条回源 app/src/main/java/io/legado/app/ui/rss/FeedTagFilterMachine.kt 与
 * FeedTagFilterState.kt 行号；只用公开签名，不反射私有成员，不新增 API。
 */
class RssPin2TagFilterContractTest {

    private fun source(id: String, vararg tags: String) =
        FeedTagSource(sourceId = id, tags = tags.toList())

    private fun filtered(result: FeedTagFilterState) = result as FeedTagFilterState.Filtered

    private fun rejected(result: FeedTagFilterState) = result as FeedTagFilterState.Rejected

    // ---------- 正常路径：全选 / 筛选命中 / 空结果 ----------

    @Test
    fun `empty selection returns all selected with full source count`() {
        // 被 pin：FeedTagFilterMachine.kt:41-46 selected 归一后为空集落 AllSelected，counts 全量聚合
        val pool = listOf(source("s1", "tech"), source("s2", "news"))

        val result = FeedTagFilterMachine.filter(pool, emptyList())

        val all = result as FeedTagFilterState.AllSelected
        assertEquals(2, all.totalSourceCount)
        assertEquals(1, all.counts.first { it.tag == "tech" }.sourceCount)
    }

    @Test
    fun `filtered result emits sorted matched ids and sorted selected tags`() {
        // 被 pin：FeedTagFilterMachine.kt:84-87 命中源序列字典序升序；:95-101 Filtered 携带排序后被选标签
        val pool = listOf(
            source("b1", "tech"),
            source("a2", "tech"),
            source("c3", "news"),
        )

        val result = filtered(FeedTagFilterMachine.filter(pool, listOf("news", "tech")))

        // 多标签并集（OR）：c3 携带 news 同样入选，命中序列字典序升序。
        assertEquals(listOf("a2", "b1", "c3"), result.matchedSourceIds)
        assertEquals(listOf("news", "tech"), result.selectedTags)
    }

    @Test
    fun `zero match against known catalog yields empty result`() {
        // 被 pin：FeedTagFilterMachine.kt:89-93 守卫通过但并集零命中落 EmptyResult，不退化为全选
        val result = FeedTagFilterMachine.filter(
            sources = listOf(source("s1", "tech")),
            selectedTags = listOf("news"),
            catalogTags = listOf("news"),
        )

        val empty = result as FeedTagFilterState.EmptyResult
        assertEquals(listOf("news"), empty.selectedTags)
        assertTrue(empty.counts.any { it.tag == "tech" })
    }

    // ---------- 拒绝分支：空标签 / 超长 / 超选 / 未知 ----------

    @Test
    fun `blank selected tag rejected retaining original offending tags`() {
        // 被 pin：FeedTagFilterMachine.kt:48-53 归一后空标签落 EMPTY_TAG；:52 offendingTags 保留原始传入串
        val result = FeedTagFilterMachine.filter(
            sources = listOf(source("s1", "tech")),
            selectedTags = listOf("", "   "),
        )

        val reject = rejected(result)
        assertEquals(FeedTagFilterRejectReason.EMPTY_TAG, reject.reason)
        assertEquals(listOf("", "   "), reject.offendingTags)
    }

    @Test
    fun `tag at max length passes and one over max rejected`() {
        // 被 pin：FeedTagFilterMachine.kt:56-63 标签长度 > MAX_TAG_LENGTH 落 TAG_TOO_LONG；:41 上限码元数
        // FeedTagFilterState.kt:41 MAX_TAG_LENGTH = 40，沿用既有实现，不新增口径
        val atLimit = "a".repeat(FeedTagFilterLimits.MAX_TAG_LENGTH)
        val overLimit = "a".repeat(FeedTagFilterLimits.MAX_TAG_LENGTH + 1)
        val pool = listOf(source("s1", "tech", atLimit))

        val onEdge = FeedTagFilterMachine.filter(pool, listOf(atLimit))
        assertTrue(onEdge is FeedTagFilterState.Filtered)

        val over = FeedTagFilterMachine.filter(pool, listOf(overLimit))
        val reject = rejected(over)
        assertEquals(FeedTagFilterRejectReason.TAG_TOO_LONG, reject.reason)
    }

    @Test
    fun `selected tag count over limit rejected`() {
        // 被 pin：FeedTagFilterMachine.kt:65-72 去重后选中数 > MAX_SELECTED_TAG_COUNT 落 TAG_COUNT_EXCEEDED
        // FeedTagFilterState.kt:32 MAX_SELECTED_TAG_COUNT = 20，沿用既有实现，不新增口径
        val tags = (1..FeedTagFilterLimits.MAX_SELECTED_TAG_COUNT + 1).map { "t$it" }

        val result = FeedTagFilterMachine.filter(emptyList(), tags, catalogTags = tags)

        val reject = rejected(result)
        assertEquals(FeedTagFilterRejectReason.TAG_COUNT_EXCEEDED, reject.reason)
        assertEquals(tags.size, reject.offendingTags.size)
    }

    @Test
    fun `unknown tag against explicit catalog rejected`() {
        // 被 pin：FeedTagFilterMachine.kt:74-81 选中标签不在目录落 UNKNOWN_TAG；:79 offendingTags 为归一后标签
        val result = FeedTagFilterMachine.filter(
            sources = listOf(source("s1", "tech")),
            selectedTags = listOf("weather"),
            catalogTags = listOf("tech"),
        )

        val reject = rejected(result)
        assertEquals(FeedTagFilterRejectReason.UNKNOWN_TAG, reject.reason)
        assertEquals(listOf("weather"), reject.offendingTags)
    }

    // ---------- 边界值：目录归一 / 清空事件 ----------

    @Test
    fun `explicit catalog tags are normalized before lookup`() {
        // 被 pin：FeedTagFilterMachine.kt:118-123 resolveCatalog 显式目录归一去重后回源匹配；:128-133 归一裁空白转小写
        val pool = listOf(source("s1", "Tech"))

        val result = FeedTagFilterMachine.filter(
            sources = pool,
            selectedTags = listOf("tech"),
            catalogTags = listOf("  TECH "),
        )

        assertEquals(listOf("s1"), filtered(result).matchedSourceIds)
    }

    @Test
    fun `clear selection event falls back to all selected`() {
        // 被 pin：FeedTagFilterMachine.kt:111-115 apply 分派 ClearSelection；:114 清空等价空标签直传 filter
        val pool = listOf(source("s1", "tech"))

        val result = FeedTagFilterMachine.apply(pool, FeedTagFilterEvent.ClearSelection)

        assertTrue(result is FeedTagFilterState.AllSelected)
        assertEquals(1, (result as FeedTagFilterState.AllSelected).totalSourceCount)
    }

    // ---------- 幂等 / 确定序 ----------

    @Test
    fun `same input twice yields identical state determinism`() {
        // 被 pin：FeedTagFilterMachine.kt:15-16 同一输入两次调用结果逐项一致；:32-36 filter 纯函数入口
        val pool = listOf(source("s1", "tech"), source("s2", "news"))

        val first = FeedTagFilterMachine.filter(pool, listOf("tech"))
        val second = FeedTagFilterMachine.filter(pool, listOf("tech"))

        assertEquals(first, second)
        assertEquals(listOf("s1"), filtered(first).matchedSourceIds)
    }
}
