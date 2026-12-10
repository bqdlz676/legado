package io.legado.app.ui.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · RSS 文章排序 / 置顶决策表回归 pin（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：既有 [FeedOrderMachineTest] 已覆盖三键排序、置顶层级、
 * 未读优先、同时间 id 兜底、重复 id / 负时间 / 非法键拒绝、空 / 单条 / 换键 / 幂等主路径，
 * 本件补钉键名解析三态（合法名 / null / 大小写敏感）、守卫先后序、时间戳下界边界、多重重复序与
 * 事件分派等价；阈值沿用既有实现，不新增口径。断言逐条回源 FeedOrderMachine.kt / FeedOrderState.kt 行号。
 */
class RssPinFeedOrderContractTest {

    private fun article(id: String, time: Long, read: Boolean = false, pinned: Boolean = false) =
        FeedOrderArticle(id = id, publishTime = time, isRead = read, isPinned = pinned)

    private fun sortedIds(result: FeedOrderState): List<String> =
        (result as FeedOrderState.Sorted).orderedIds

    // ---------- 正常路径基线 ----------

    @Test
    fun `pure time descending baseline pins newer article first`() {
        // 被 pin：FeedOrderMachine.kt:48-49 装配比较链后 sortedWith；:103 时间大者在前（倒序）
        val articles = listOf(article("old", 100), article("new", 300))

        val result = FeedOrderMachine.order(articles, FeedOrderKey.TIME_DESC)

        assertEquals(listOf("new", "old"), sortedIds(result))
    }

    // ---------- 键名解析：合法名 / null / 大小写敏感 ----------

    @Test
    fun `orderByName resolves all three enum names and routes to order`() {
        // 被 pin：FeedOrderMachine.kt:62-68 orderByName 解析成功转交 order；FeedOrderState.kt:52-53 fromName 按枚举名匹配
        val articles = listOf(article("a", 100), article("b", 200))

        FeedOrderKey.entries.forEach { key ->
            val result = FeedOrderMachine.orderByName(articles, key.name)
            assertEquals(key, (result as FeedOrderState.Sorted).key)
        }
    }

    @Test
    fun `orderByName null key rejected invalid key with null retained name`() {
        // 被 pin：FeedOrderMachine.kt:63-67 fromName(null) 落空 → INVALID_KEY，invalidKey 原值保留为 null
        val result = FeedOrderMachine.orderByName(listOf(article("a", 100)), null)

        val rejected = result as FeedOrderState.Rejected
        assertEquals(FeedOrderRejectReason.INVALID_KEY, rejected.reason)
        assertEquals(null, rejected.invalidKey)
        assertTrue(rejected.duplicateIds.isEmpty())
    }

    @Test
    fun `orderByName lowercase name rejected case sensitively`() {
        // 被 pin：FeedOrderState.kt:52-53 fromName 用 it.name == name，大小写敏感，未知名返回 null
        val result = FeedOrderMachine.orderByName(listOf(article("a", 100)), "time_desc")

        val rejected = result as FeedOrderState.Rejected
        assertEquals(FeedOrderRejectReason.INVALID_KEY, rejected.reason)
        assertEquals("time_desc", rejected.invalidKey)
    }

    // ---------- 守卫先后序与边界 ----------

    @Test
    fun `duplicate id guard wins over negative time guard`() {
        // 被 pin：FeedOrderMachine.kt:32-38 重复 id 闸先于 :40-46 负时间戳闸；任一闸不过即终结
        val articles = listOf(
            article("dup", -5L),
            article("dup", 100L),
            article("neg", -10L),
        )

        val result = FeedOrderMachine.order(articles, FeedOrderKey.TIME_DESC)

        val rejected = result as FeedOrderState.Rejected
        assertEquals(FeedOrderRejectReason.DUPLICATE_ID, rejected.reason)
        assertTrue(rejected.duplicateIds.contains("dup"))
    }

    @Test
    fun `zero publish time sits at lower bound and stays accepted`() {
        // 被 pin：FeedOrderMachine.kt:96-97 仅小于 MIN_PUBLISH_TIME 落负时间拒；FeedOrderState.kt:29 MIN_PUBLISH_TIME = 0L
        val result = FeedOrderMachine.order(listOf(article("zero", 0L)), FeedOrderKey.TIME_DESC)

        assertTrue(result is FeedOrderState.Sorted)
        assertEquals(listOf("zero"), sortedIds(result))
    }

    @Test
    fun `multiple duplicate ids listed in first repeat order`() {
        // 被 pin：FeedOrderMachine.kt:84-93 findDuplicateIds 按首次重复出现顺序收集，不静默去重
        val articles = listOf(
            article("a", 100),
            article("b", 200),
            article("a", 150),
            article("b", 120),
        )

        val rejected = FeedOrderMachine.order(articles, FeedOrderKey.TIME_DESC) as FeedOrderState.Rejected

        assertEquals(FeedOrderRejectReason.DUPLICATE_ID, rejected.reason)
        assertEquals(listOf("a", "b"), rejected.duplicateIds)
    }

    // ---------- 事件分派与确定序 ----------

    @Test
    fun `sort by key event equals direct order call`() {
        // 被 pin：FeedOrderMachine.kt:77-80 apply 中 SortByKey 分派到 order，不另立口径
        val articles = listOf(article("a", 100), article("b", 300, read = true))

        val direct = FeedOrderMachine.order(articles, FeedOrderKey.UNREAD_FIRST)
        val viaEvent = FeedOrderMachine.apply(articles, FeedOrderEvent.SortByKey(FeedOrderKey.UNREAD_FIRST))

        assertEquals(sortedIds(direct), sortedIds(viaEvent))
    }

    @Test
    fun `negative time rejected carries no duplicate id list`() {
        // 被 pin：FeedOrderState.kt:113-118 Rejected.duplicateIds 仅 DUPLICATE_ID 携带，其余分支默认空表
        val rejected = FeedOrderMachine.order(
            listOf(article("bad", -1L), article("good", 100L)),
            FeedOrderKey.TIME_DESC,
        ) as FeedOrderState.Rejected

        assertEquals(FeedOrderRejectReason.NEGATIVE_TIME, rejected.reason)
        assertTrue(rejected.duplicateIds.isEmpty())
        assertNull(rejected.invalidKey)
    }

    @Test
    fun `same input twice yields identical ordered ids determinism`() {
        // 被 pin：FeedOrderMachine.kt:16 同一输入两次调用结果逐项一致；:49 排序结果为新列表
        val articles = listOf(article("a", 100, read = true), article("b", 300), article("c", 200, pinned = true))

        val first = FeedOrderMachine.order(articles, FeedOrderKey.PINNED_FIRST)
        val second = FeedOrderMachine.order(articles, FeedOrderKey.PINNED_FIRST)

        assertEquals(sortedIds(first), sortedIds(second))
    }

    @Test
    fun `enum entries and lower bound pin frozen values`() {
        // 被 pin：FeedOrderState.kt:38-48 三键声明序；:29 MIN_PUBLISH_TIME = 0L，沿用既有实现，不新增口径
        assertEquals(
            listOf(FeedOrderKey.TIME_DESC, FeedOrderKey.UNREAD_FIRST, FeedOrderKey.PINNED_FIRST),
            FeedOrderKey.entries.toList(),
        )
        assertEquals(0L, FeedOrderLimits.MIN_PUBLISH_TIME)
    }
}
