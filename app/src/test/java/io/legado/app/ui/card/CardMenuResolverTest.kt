package io.legado.app.ui.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卡片长按菜单裁决状态机单测（纯 JVM，不拉起 Compose / 平台运行时）。
 *
 * 覆盖：全部能力满足全可见；缺一能力折叠 / 隐藏两态；危险项开 / 关两态；权重降序；同权重键名稳定序；
 * 可见超上限折叠尾部；空集 / 键空 / 键重复 / 权重 NaN / 未知能力 / 超上限拒绝；幂等；大样本抽样；
 * 确定序（打乱输入顺序结论一致）；选中能力与网络能力分维判定；折叠 / 隐藏按策略分流；事件归约与直裁一致。
 * 样例全部为合成键名与权重，无系统时钟、无网络、无真实书目条目。
 */
class CardMenuResolverTest {

    private fun context(
        editable: Boolean = true,
        local: Boolean = true,
        network: Boolean = true,
        selection: Int = 1,
        dangerousArmed: Boolean = true,
    ): CardMenuContext = CardMenuContext(
        isEditable = editable,
        isLocal = local,
        hasNetwork = network,
        selectedCount = selection,
        dangerousArmed = dangerousArmed,
    )

    private fun item(
        key: String,
        weight: Float = 1f,
        caps: Set<CardMenuCapability> = emptySet(),
        degrade: CardMenuDegrade = CardMenuDegrade.FOLD,
        dangerous: Boolean = false,
    ): CardMenuItem = CardMenuItem(
        key = key,
        label = key,
        weight = weight,
        requiredCapabilities = caps,
        degrade = degrade,
        isDangerous = dangerous,
    )

    private fun resolved(state: CardMenuState): CardMenuState.Resolved = state as CardMenuState.Resolved

    private fun visibleKeys(state: CardMenuState.Resolved): List<String> = state.visible.map { it.key }

    private fun foldedKeys(state: CardMenuState.Resolved): List<String> = state.folded.map { it.key }

    private fun hiddenKeys(state: CardMenuState.Resolved): List<String> = state.hidden.map { it.key }

    // ─────────────────────────── 能力闸与降级分流 ───────────────────────────

    @Test
    fun `all capabilities satisfied resolve every usable item visible`() {
        val items = listOf(
            item("pin", weight = 3f, caps = setOf(CardMenuCapability.EDITABLE)),
            item("export", weight = 2f, caps = setOf(CardMenuCapability.LOCAL)),
            item("online", weight = 1f, caps = setOf(CardMenuCapability.NETWORK)),
        )
        val state = resolved(CardMenuResolver.resolve(context(), items))

        assertEquals(listOf("pin", "export", "online"), visibleKeys(state))
        assertTrue(foldedKeys(state).isEmpty())
        assertTrue(hiddenKeys(state).isEmpty())
    }

    @Test
    fun `missing capability degrades item into folded list`() {
        val items = listOf(
            item("pin", weight = 3f, caps = setOf(CardMenuCapability.EDITABLE)),
            item("online", weight = 2f, caps = setOf(CardMenuCapability.NETWORK), degrade = CardMenuDegrade.FOLD),
        )
        val state = resolved(CardMenuResolver.resolve(context(network = false), items))

        assertEquals(listOf("pin"), visibleKeys(state))
        assertEquals(listOf("online"), foldedKeys(state))
        assertTrue(hiddenKeys(state).isEmpty())
    }

    @Test
    fun `missing capability degrades item into hidden list`() {
        val items = listOf(
            item("pin", weight = 3f, caps = setOf(CardMenuCapability.EDITABLE)),
            item("online", weight = 2f, caps = setOf(CardMenuCapability.NETWORK), degrade = CardMenuDegrade.HIDE),
        )
        val state = resolved(CardMenuResolver.resolve(context(network = false), items))

        assertEquals(listOf("pin"), visibleKeys(state))
        assertTrue(foldedKeys(state).isEmpty())
        assertEquals(listOf("online"), hiddenKeys(state))
    }

    @Test
    fun `selection capability requires at least one selected item`() {
        val items = listOf(
            item("pin", weight = 3f),
            item("batch", weight = 2f, caps = setOf(CardMenuCapability.SELECTION), degrade = CardMenuDegrade.HIDE),
        )
        val noSelection = resolved(CardMenuResolver.resolve(context(selection = 0), items))
        assertEquals(listOf("pin"), visibleKeys(noSelection))
        assertEquals(listOf("batch"), hiddenKeys(noSelection))

        val withSelection = resolved(CardMenuResolver.resolve(context(selection = 2), items))
        assertEquals(listOf("pin", "batch"), visibleKeys(withSelection))
    }

    @Test
    fun `local capability respects offline local context`() {
        val items = listOf(
            item("pin", weight = 3f),
            item("local-only", weight = 2f, caps = setOf(CardMenuCapability.LOCAL), degrade = CardMenuDegrade.FOLD),
        )
        val state = resolved(CardMenuResolver.resolve(context(local = false), items))

        assertEquals(listOf("pin"), visibleKeys(state))
        assertEquals(listOf("local-only"), foldedKeys(state))
    }

    // ─────────────────────────── 危险操作开关 ───────────────────────────

    @Test
    fun `dangerous item visible when switch armed`() {
        val items = listOf(
            item("pin", weight = 3f),
            item("delete", weight = 2f, dangerous = true),
        )
        val state = resolved(CardMenuResolver.resolve(context(dangerousArmed = true), items))

        assertEquals(listOf("pin", "delete"), visibleKeys(state))
    }

    @Test
    fun `dangerous item degraded when switch disarmed`() {
        val items = listOf(
            item("pin", weight = 3f),
            item("delete-fold", weight = 2f, dangerous = true, degrade = CardMenuDegrade.FOLD),
            item("delete-hide", weight = 1f, dangerous = true, degrade = CardMenuDegrade.HIDE),
        )
        val state = resolved(CardMenuResolver.resolve(context(dangerousArmed = false), items))

        assertEquals(listOf("pin"), visibleKeys(state))
        assertEquals(listOf("delete-fold"), foldedKeys(state))
        assertEquals(listOf("delete-hide"), hiddenKeys(state))
    }

    // ─────────────────────────── 排序与可见上限 ───────────────────────────

    @Test
    fun `visible items ordered by weight descending`() {
        val items = listOf(
            item("low", weight = 1f),
            item("high", weight = 3f),
            item("mid", weight = 2f),
        )
        val state = resolved(CardMenuResolver.resolve(context(), items))

        assertEquals(listOf("high", "mid", "low"), visibleKeys(state))
    }

    @Test
    fun `same weight falls back to stable key name ascending order`() {
        val items = listOf(
            item("b", weight = 2f),
            item("a", weight = 2f),
            item("c", weight = 2f),
        )
        val state = resolved(CardMenuResolver.resolve(context(), items))

        assertEquals(listOf("a", "b", "c"), visibleKeys(state))
    }

    @Test
    fun `visible over limit folds the sorted tail`() {
        val items = (1..5).map { n -> item("item-$n", weight = n.toFloat()) }
        val state = resolved(CardMenuResolver.resolve(context(), items))

        assertEquals(CardMenuBudget.MAX_VISIBLE_COUNT, state.visible.size)
        assertEquals(listOf("item-5", "item-4", "item-3"), visibleKeys(state))
        assertEquals(listOf("item-2", "item-1"), foldedKeys(state))
        assertTrue(hiddenKeys(state).isEmpty())
    }

    // ─────────────────────────── 拒绝分支 ───────────────────────────

    @Test
    fun `empty item set rejected`() {
        val rejected = CardMenuResolver.resolve(context(), emptyList()) as CardMenuState.Rejected

        assertEquals(CardMenuRejectReason.EMPTY_ITEMS, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
    }

    @Test
    fun `blank item key rejected`() {
        val items = listOf(item(" "), item("ok"))
        val rejected = CardMenuResolver.resolve(context(), items) as CardMenuState.Rejected

        assertEquals(CardMenuRejectReason.BLANK_KEY, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
    }

    @Test
    fun `duplicate item key rejected`() {
        val items = listOf(item("dup"), item("dup"))
        val rejected = CardMenuResolver.resolve(context(), items) as CardMenuState.Rejected

        assertEquals(CardMenuRejectReason.DUPLICATE_KEY, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
    }

    @Test
    fun `non finite weight rejected for NaN and infinity`() {
        val nanItem = item("nan", weight = Float.NaN)
        val nanRejected = CardMenuResolver.resolve(context(), listOf(nanItem)) as CardMenuState.Rejected
        assertEquals(CardMenuRejectReason.NON_FINITE_WEIGHT, nanRejected.reason)

        val infItem = item("inf", weight = Float.POSITIVE_INFINITY)
        val infRejected = CardMenuResolver.resolve(context(), listOf(infItem)) as CardMenuState.Rejected
        assertEquals(CardMenuRejectReason.NON_FINITE_WEIGHT, infRejected.reason)
    }

    @Test
    fun `unknown capability tag rejected`() {
        val raw = listOf(
            RawCardMenuItem(
                key = "ghost",
                label = "ghost",
                weight = 1f,
                capabilityTags = setOf("not-a-capability"),
                degrade = CardMenuDegrade.FOLD,
                isDangerous = false,
            ),
        )
        val rejected = CardMenuResolver.resolveRaw(context(), raw) as CardMenuState.Rejected

        assertEquals(CardMenuRejectReason.UNKNOWN_CAPABILITY, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
    }

    @Test
    fun `item count over limit rejected`() {
        val items = (1..(CardMenuBudget.MAX_ITEM_COUNT + 1)).map { n -> item("item-$n", weight = n.toFloat()) }
        val rejected = CardMenuResolver.resolve(context(), items) as CardMenuState.Rejected

        assertEquals(CardMenuRejectReason.TOO_MANY_ITEMS, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
    }

    // ─────────────────────────── 幂等 / 确定序 / 大样本 ───────────────────────────

    @Test
    fun `resolve is idempotent for repeated calls`() {
        val items = listOf(
            item("pin", weight = 3f, caps = setOf(CardMenuCapability.EDITABLE)),
            item("online", weight = 2f, caps = setOf(CardMenuCapability.NETWORK), degrade = CardMenuDegrade.HIDE),
            item("delete", weight = 1f, dangerous = true),
        )
        val first = resolved(CardMenuResolver.resolve(context(), items))
        val second = resolved(CardMenuResolver.resolve(context(), items))

        assertEquals(visibleKeys(first), visibleKeys(second))
        assertEquals(foldedKeys(first), foldedKeys(second))
        assertEquals(hiddenKeys(first), hiddenKeys(second))
        assertEquals(first, second)
    }

    @Test
    fun `shuffled input order yields identical deterministic result`() {
        val base = (1..CardMenuBudget.MAX_ITEM_COUNT).map { n ->
            item("item-$n", weight = n.toFloat(), degrade = if (n % 2 == 0) CardMenuDegrade.HIDE else CardMenuDegrade.FOLD)
        }
        val forward = resolved(CardMenuResolver.resolve(context(), base))
        val reversed = resolved(CardMenuResolver.resolve(context(), base.reversed()))

        assertEquals(visibleKeys(forward), visibleKeys(reversed))
        assertEquals(foldedKeys(forward), foldedKeys(reversed))
        assertEquals(hiddenKeys(forward), hiddenKeys(reversed))
    }

    @Test
    fun `large sample sample stays within deterministic order`() {
        val items = (1..CardMenuBudget.MAX_ITEM_COUNT).map { n ->
            item("s-$n", weight = (MAX_SAMPLE_WEIGHT - n).toFloat())
        }
        val first = resolved(CardMenuResolver.resolve(context(), items))
        val second = resolved(CardMenuResolver.resolve(context(), items.shuffled()))

        assertEquals(MAX_SAMPLE_SIZE, first.visible.size + first.folded.size + first.hidden.size)
        assertEquals(visibleKeys(first), visibleKeys(second))
        assertEquals(foldedKeys(first), foldedKeys(second))
        // 权重大的在前：可见首项权重不小于可见末项权重。
        assertTrue(first.visible.first().weight >= first.visible.last().weight)
    }

    @Test
    fun `reduce event matches direct resolve`() {
        val items = listOf(
            item("pin", weight = 3f),
            item("delete", weight = 2f, dangerous = true, degrade = CardMenuDegrade.HIDE),
        )
        val direct = CardMenuResolver.resolve(context(), items)
        val viaEvent = CardMenuResolver.reduce(
            CardMenuState.Rejected(CardMenuRejectReason.EMPTY_ITEMS, "前置拒绝快照"),
            CardMenuEvent.Evaluate(context(), items),
        )

        assertEquals(direct, viaEvent)
    }

    private companion object {
        /** 大样本抽样条数：取项数上限，覆盖可见 + 折叠 + 隐藏三列。 */
        const val MAX_SAMPLE_SIZE: Int = CardMenuBudget.MAX_ITEM_COUNT

        /** 大样本权重基准：保证权重互不相同且有限，便于按降序核对。 */
        const val MAX_SAMPLE_WEIGHT: Int = 100
    }
}
