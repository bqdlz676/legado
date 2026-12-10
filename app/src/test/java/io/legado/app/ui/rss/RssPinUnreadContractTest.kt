package io.legado.app.ui.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 未读计数 / 分组链路决策表回归 pin（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：既有 [UnreadCounterTest] 已覆盖递增 / 递减 /
 * 清零 / 重命名保留 / 删除移除 / 跨组移动 / 超上限截断 / 幂等重复已读 / 负数守卫等主路径，
 * 本件补钉既有测试未显式覆盖的拒绝分支、空白归一与阈值边界；阈值沿用既有实现，不新增口径。
 * 断言逐条回源 app/src/main/java/io/legado/app/ui/rss/UnreadCounter.kt 与
 * UnreadGroupState.kt 行号；只用公开签名，不反射私有成员，不新增 API。
 */
class RssPinUnreadContractTest {

    /** 重复投递新条事件，返回累计后台账（本地夹具，不改入参）。 */
    private fun arrive(ledger: UnreadLedger, sourceId: String, group: String, times: Int = 1): UnreadLedger {
        var cur = ledger
        repeat(times) {
            cur = UnreadCounter.apply(cur, UnreadGroupEvent.ArticleArrived(sourceId, group)).ledger
        }
        return cur
    }

    // ---------- 正常路径基线 ----------

    @Test
    fun `arrival registers source under its group and derives has unread`() {
        // 被 pin：UnreadCounter.kt:54-65 onArrived 源未登记则登记归属并 +1；:219-243 deriveState 推导有未读态
        val result = UnreadCounter.apply(
            UnreadLedger(),
            UnreadGroupEvent.ArticleArrived("src-1", "科技"),
        )

        val state = result.state as UnreadGroupState.HasUnread
        assertEquals(1, state.totalUnread)
        assertEquals(1, state.totalSources)
        assertEquals(1, state.buckets.getValue("科技").sourceCount)
    }

    // ---------- 拒绝分支：空白 / 未登记 ----------

    @Test
    fun `arrival with blank source id rejected and ledger retained`() {
        // 被 pin：UnreadCounter.kt:55-57 onArrived 源标识空白落 UNKNOWN_SOURCE，台账原样保留
        val ledger = UnreadLedger()
        val result = UnreadCounter.apply(ledger, UnreadGroupEvent.ArticleArrived("", "科技"))

        val invalid = result.state as UnreadGroupState.Invalid
        assertEquals(UnreadInvalidCode.UNKNOWN_SOURCE, invalid.invalidCode)
        assertEquals(ledger, result.ledger)
    }

    @Test
    fun `read with blank source id rejected unknown source`() {
        // 被 pin：UnreadCounter.kt:70-72 onRead 源标识空白落 UNKNOWN_SOURCE，不写回台账
        val ledger = arrive(UnreadLedger(), "a", "甲", times = 2)

        val result = UnreadCounter.apply(ledger, UnreadGroupEvent.ArticleRead("", "甲"))

        val invalid = result.state as UnreadGroupState.Invalid
        assertEquals(UnreadInvalidCode.UNKNOWN_SOURCE, invalid.invalidCode)
        assertEquals(ledger, result.ledger)
    }

    @Test
    fun `rename from missing old group rejected unknown group`() {
        // 被 pin：UnreadCounter.kt:103-105 onRename 旧分组不存在落 UNKNOWN_GROUP，不迁移
        val ledger = arrive(UnreadLedger(), "a", "甲")

        val result = UnreadCounter.apply(
            ledger,
            UnreadGroupEvent.RenameGroup("不存在", "新组"),
        )

        val invalid = result.state as UnreadGroupState.Invalid
        assertEquals(UnreadInvalidCode.UNKNOWN_GROUP, invalid.invalidCode)
        assertEquals(ledger, result.ledger)
    }

    @Test
    fun `remove blank group key rejected blank group key`() {
        // 被 pin：UnreadCounter.kt:120-122 onRemoveGroup 待删分组键空白落 BLANK_GROUP_KEY
        val ledger = arrive(UnreadLedger(), "a", "甲")

        val result = UnreadCounter.apply(ledger, UnreadGroupEvent.RemoveGroup("   "))

        val invalid = result.state as UnreadGroupState.Invalid
        assertEquals(UnreadInvalidCode.BLANK_GROUP_KEY, invalid.invalidCode)
        assertEquals(ledger, result.ledger)
    }

    @Test
    fun `move blank source id rejected unknown source`() {
        // 被 pin：UnreadCounter.kt:147-149 onMove 移动源标识空白落 UNKNOWN_SOURCE
        val ledger = arrive(UnreadLedger(), "a", "甲")

        val result = UnreadCounter.apply(
            ledger,
            UnreadGroupEvent.MoveSource("", "甲", "乙"),
        )

        val invalid = result.state as UnreadGroupState.Invalid
        assertEquals(UnreadInvalidCode.UNKNOWN_SOURCE, invalid.invalidCode)
        assertEquals(ledger, result.ledger)
    }

    @Test
    fun `move blank endpoint group rejected blank group key`() {
        // 被 pin：UnreadCounter.kt:150-152 onMove 起止分组键含空白落 BLANK_GROUP_KEY
        val ledger = arrive(UnreadLedger(), "a", "甲")

        val fromBlank = UnreadCounter.apply(
            ledger,
            UnreadGroupEvent.MoveSource("a", "  ", "乙"),
        )
        val toBlank = UnreadCounter.apply(
            ledger,
            UnreadGroupEvent.MoveSource("a", "甲", ""),
        )

        assertEquals(UnreadInvalidCode.BLANK_GROUP_KEY, (fromBlank.state as UnreadGroupState.Invalid).invalidCode)
        assertEquals(UnreadInvalidCode.BLANK_GROUP_KEY, (toBlank.state as UnreadGroupState.Invalid).invalidCode)
        assertEquals(ledger, fromBlank.ledger)
    }

    @Test
    fun `move unregistered source rejected unknown source`() {
        // 被 pin：UnreadCounter.kt:153-155 onMove 源未登记落 UNKNOWN_SOURCE，不做跨组转移
        val ledger = arrive(UnreadLedger(), "a", "乙")

        val result = UnreadCounter.apply(
            ledger,
            UnreadGroupEvent.MoveSource("ghost", "甲", "乙"),
        )

        val invalid = result.state as UnreadGroupState.Invalid
        assertEquals(UnreadInvalidCode.UNKNOWN_SOURCE, invalid.invalidCode)
        assertEquals(ledger, result.ledger)
    }

    // ---------- 边界值：分组键归一与阈值封顶 ----------

    @Test
    fun `blank group key on arrival normalizes to default bucket`() {
        // 被 pin：UnreadCounter.kt:58 normalizeGroup；:171-174 空白标签裁空后归入默认桶
        // UnreadGroupState.kt:32 DEFAULT_GROUP_KEY = "__default__"，沿用既有实现，不新增口径
        val result = UnreadCounter.apply(
            UnreadLedger(),
            UnreadGroupEvent.ArticleArrived("src-1", "   "),
        )

        val state = result.state as UnreadGroupState.HasUnread
        assertEquals(setOf(UnreadLimits.DEFAULT_GROUP_KEY), state.buckets.keys)
        assertFalse(state.buckets.containsKey("   "))
    }

    @Test
    fun `display and derive pin 99 boundary and capped threshold`() {
        // 被 pin：UnreadCounter.kt:46-51 displayLabel 超上限拼「上限+」；:228 总计或单桶超 MAX 落 Capped
        // UnreadGroupState.kt:27 MAX_UNREAD_DISPLAY = 99，沿用既有实现，不新增口径
        assertEquals("99", UnreadCounter.displayLabel(UnreadLimits.MAX_UNREAD_DISPLAY))
        assertEquals("99+", UnreadCounter.displayLabel(UnreadLimits.MAX_UNREAD_DISPLAY + 1))

        val atLimit = arrive(UnreadLedger(), "hot", "甲", times = UnreadLimits.MAX_UNREAD_DISPLAY)
        assertTrue(UnreadCounter.deriveState(atLimit) is UnreadGroupState.HasUnread)

        val overLimit = arrive(UnreadLedger(), "hot", "甲", times = UnreadLimits.MAX_UNREAD_DISPLAY + 1)
        val capped = UnreadCounter.deriveState(overLimit) as UnreadGroupState.Capped
        assertEquals(UnreadLimits.MAX_UNREAD_DISPLAY + 1, capped.totalUnread)
    }

    // ---------- 幂等 / 确定序 ----------

    @Test
    fun `same ledger and event twice yields identical result determinism`() {
        // 被 pin：UnreadCounter.kt:7 同一 (ledger, event) 两次调用结论逐字段一致；:29-37 apply 纯函数分派
        val base = arrive(UnreadLedger(), "a", "甲", times = 2)

        val first = UnreadCounter.apply(base, UnreadGroupEvent.ArticleArrived("b", "乙"))
        val second = UnreadCounter.apply(base, UnreadGroupEvent.ArticleArrived("b", "乙"))

        assertEquals(first.ledger, second.ledger)
        assertEquals(first.state::class, second.state::class)
    }
}
