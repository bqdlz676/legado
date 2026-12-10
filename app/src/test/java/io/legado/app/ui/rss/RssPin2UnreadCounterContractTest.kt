package io.legado.app.ui.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 未读计数 / 分组链路决策表回归 pin2（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：WB210 [RssPinUnreadContractTest] 已钉空白 / 未登记
 * 拒绝分支、空白归一与 99 阈值边界；本件补钉 WB210 未显式落锚的分支——递减归零摘除条目、
 * 保留条目回写、全读清计数留归属、重命名空白旧键拒绝、重命名成功搬组、删组留共享归属、
 * 复位空台账、零值文案与首尾空白裁边、单桶封顶标记、复位幂等。阈值沿用既有实现，不新增口径。
 * 断言逐条回源 app/src/main/java/io/legado/app/ui/rss/UnreadCounter.kt 与
 * UnreadGroupState.kt 行号；只用公开签名，不反射私有成员，不新增 API。
 */
class RssPin2UnreadCounterContractTest {

    /** 重复投递新条事件，返回累计后台账（本地夹具，不改入参）。 */
    private fun arrive(ledger: UnreadLedger, sourceId: String, group: String, times: Int = 1): UnreadLedger {
        var cur = ledger
        repeat(times) {
            cur = UnreadCounter.apply(cur, UnreadGroupEvent.ArticleArrived(sourceId, group)).ledger
        }
        return cur
    }

    // ---------- 正常路径：递减 / 全读 / 搬组 / 留归属 ----------

    @Test
    fun `read removes source entry when its count reaches zero`() {
        // 被 pin：UnreadCounter.kt:81-83 onRead nextCount == 0 时从 sourceUnread 摘除源条目；:82-83
        val ledger = arrive(UnreadLedger(), "a", "甲")

        val result = UnreadCounter.apply(ledger, UnreadGroupEvent.ArticleRead("a", "甲"))

        assertFalse(result.ledger.sourceUnread.containsKey("a"))
        assertEquals(setOf("甲"), result.ledger.sourceGroups.getValue("a"))
        assertTrue(result.state is UnreadGroupState.NoUnread)
    }

    @Test
    fun `read keeps source entry while count stays above zero`() {
        // 被 pin：UnreadCounter.kt:85 onRead 剩余未读 >0 时源条目保留并回写下扣后计数
        val ledger = arrive(UnreadLedger(), "a", "甲", times = 2)

        val result = UnreadCounter.apply(ledger, UnreadGroupEvent.ArticleRead("a", "甲"))

        assertEquals(1, result.ledger.sourceUnread.getValue("a"))
        assertTrue(result.state is UnreadGroupState.HasUnread)
    }

    @Test
    fun `mark all read clears counts while retaining group membership`() {
        // 被 pin：UnreadCounter.kt:91-93 onMarkAllRead 未读计数清空、归属表保留；:224-226 全空落 NoUnread
        val ledger = arrive(arrive(UnreadLedger(), "a", "甲"), "b", "乙")

        val result = UnreadCounter.apply(ledger, UnreadGroupEvent.MarkAllRead)

        assertTrue(result.ledger.sourceUnread.isEmpty())
        assertEquals(2, result.ledger.sourceGroups.size)
        assertTrue(result.state is UnreadGroupState.NoUnread)
    }

    @Test
    fun `rename success remaps group keeping its unread count`() {
        // 被 pin：UnreadCounter.kt:112-115 onRename 成功路径把旧组归属整体搬到新组，计数随组保留
        val ledger = arrive(UnreadLedger(), "a", "旧组", times = 4)

        val result = UnreadCounter.apply(ledger, UnreadGroupEvent.RenameGroup("旧组", "新组"))

        val state = result.state as UnreadGroupState.HasUnread
        assertFalse(state.buckets.containsKey("旧组"))
        assertEquals(4, state.buckets.getValue("新组").unreadCount)
    }

    @Test
    fun `remove group keeps shared source membership and count elsewhere`() {
        // 被 pin：UnreadCounter.kt:134-138 onRemoveGroup 源在其他组的归属与计数保留，仅摘除被删组
        var ledger = arrive(UnreadLedger(), "shared", "甲")
        ledger = UnreadCounter.apply(
            ledger,
            UnreadGroupEvent.ArticleArrived("shared", "乙"),
        ).ledger

        val result = UnreadCounter.apply(ledger, UnreadGroupEvent.RemoveGroup("甲"))

        assertEquals(setOf("乙"), result.ledger.sourceGroups.getValue("shared"))
        assertEquals(1, result.ledger.sourceUnread.getValue("shared"))
    }

    // ---------- 拒绝分支：重命名空白旧键 ----------

    @Test
    fun `rename with blank old key rejected and ledger retained`() {
        // 被 pin：UnreadCounter.kt:98-100 onRename 起止键任一空白落 BLANK_GROUP_KEY；:185-196 reject 保留迁移前台账
        val ledger = arrive(UnreadLedger(), "a", "甲")

        val result = UnreadCounter.apply(ledger, UnreadGroupEvent.RenameGroup("   ", "新组"))

        val invalid = result.state as UnreadGroupState.Invalid
        assertEquals(UnreadInvalidCode.BLANK_GROUP_KEY, invalid.invalidCode)
        assertEquals(ledger, result.ledger)
    }

    // ---------- 边界值：零值文案 / 分组键裁边 / 单桶封顶 ----------

    @Test
    fun `display label zero shows raw zero and spaced group key trims`() {
        // 被 pin：UnreadCounter.kt:50 displayLabel 未超上限返回原值数字串；:171-173 normalizeGroup 首尾空白裁掉
        assertEquals("0", UnreadCounter.displayLabel(0))

        val result = UnreadCounter.apply(
            UnreadLedger(),
            UnreadGroupEvent.ArticleArrived("s", "  科技 "),
        )

        val state = result.state as UnreadGroupState.HasUnread
        assertEquals(setOf("科技"), state.buckets.keys)
        assertFalse(state.buckets.containsKey("  科技 "))
    }

    @Test
    fun `bucket over limit carries capped flag while ledger keeps full value`() {
        // 被 pin：UnreadCounter.kt:260 deriveBuckets 单桶未读 > MAX_UNREAD_DISPLAY 置 capped；:228 超上限落 Capped
        // UnreadGroupState.kt:27 MAX_UNREAD_DISPLAY = 99，沿用既有实现，不新增口径
        val ledger = arrive(UnreadLedger(), "hot", "甲", times = UnreadLimits.MAX_UNREAD_DISPLAY + 1)

        val capped = UnreadCounter.deriveState(ledger) as UnreadGroupState.Capped

        assertTrue(capped.buckets.getValue("甲").capped)
        assertEquals(UnreadLimits.MAX_UNREAD_DISPLAY + 1, capped.totalUnread)
    }

    // ---------- 复位与幂等 / 确定序 ----------

    @Test
    fun `reset event returns empty ledger in no unread state`() {
        // 被 pin：UnreadCounter.kt:36 apply 分派 Reset：产出空台账与 NoUnread；:224-226 空台账推导无未读
        val ledger = arrive(arrive(UnreadLedger(), "a", "甲", times = 3), "b", "乙")

        val result = UnreadCounter.apply(ledger, UnreadGroupEvent.Reset)

        assertTrue(result.ledger.sourceUnread.isEmpty())
        assertTrue(result.ledger.sourceGroups.isEmpty())
        assertTrue(result.state is UnreadGroupState.NoUnread)
    }

    @Test
    fun `reset twice produces identical empty ledger determinism`() {
        // 被 pin：UnreadCounter.kt:7 同一 (ledger, event) 两次调用结论逐字段一致；:29-37 apply 纯函数分派
        val base = arrive(UnreadLedger(), "a", "甲", times = 2)

        val first = UnreadCounter.apply(base, UnreadGroupEvent.Reset)
        val second = UnreadCounter.apply(base, UnreadGroupEvent.Reset)

        assertEquals(first.ledger, second.ledger)
        assertEquals(first.state::class, second.state::class)
    }
}
