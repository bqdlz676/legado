package io.legado.app.ui.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB233 · 卡片长按菜单裁决器决策表回归 pin（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：可见条数 / 总项数上限沿用既有实现，不新增口径。
 * 与既有 [CardMenuResolverTest] 的分工：既有件推演能力闸两态分流、危险开关、权重降序与
 * 同权重键序、可见超上限收折叠、空集 / 键空 / 重复 / 非有限 / 超上限 / 未知能力拒绝、
 * 幂等与打乱确定序；本件只钉常量现值、能力标签全集与解析、resolveRaw 主路径与混合未知标签、
 * 项数恰好达上限接受边界、校验档优先级、多能力缺一分流、危险项先过能力闸、折叠列确定序、
 * 空能力集可用与归约幂等，逐条回源
 * app/src/main/java/io/legado/app/ui/card/CardMenuResolver.kt 与 CardMenuState.kt 行号。
 *
 * 顶层名带 CardPin2 前缀，与早期 WB216 Card pin 及既有件区分。
 */
class CardPin2MenuContractTest {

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

    private fun resolved(state: CardMenuState): CardMenuState.Resolved =
        state as CardMenuState.Resolved

    private fun visibleKeys(state: CardMenuState.Resolved): List<String> =
        state.visible.map { it.key }

    private fun foldedKeys(state: CardMenuState.Resolved): List<String> =
        state.folded.map { it.key }

    // ---------- 常量现状（沿用既有实现，不新增口径） ----------

    @Test
    fun `budget constants pinned to visible count and item count`() {
        // 被 pin：CardMenuState.kt:23 MAX_VISIBLE_COUNT = 3（规格切片-25:20 长按菜单竖排三行口径）
        assertEquals(3, CardMenuBudget.MAX_VISIBLE_COUNT)
        // 被 pin：CardMenuState.kt:32 MAX_ITEM_COUNT = 8（兜底：可见 3 + 折叠余量 5）
        assertEquals(8, CardMenuBudget.MAX_ITEM_COUNT)
    }

    // ---------- 能力封闭全集与标签解析 ----------

    @Test
    fun `capability tags pinned to closed enum and known set`() {
        // 被 pin：CardMenuState.kt:44/47/50/53 四档能力标签原文一一对应
        assertEquals("editable", CardMenuCapability.EDITABLE.tag)
        assertEquals("local", CardMenuCapability.LOCAL.tag)
        assertEquals("network", CardMenuCapability.NETWORK.tag)
        assertEquals("selection", CardMenuCapability.SELECTION.tag)
        // 被 pin：CardMenuState.kt:58 KNOWN 为封闭全集，规模即枚举条目数 4
        assertEquals(4, CardMenuCapability.KNOWN.size)
        // 被 pin：CardMenuState.kt:61 fromTag 命中枚举；未命中返回 null，不兜底成默认能力
        assertEquals(CardMenuCapability.LOCAL, CardMenuCapability.fromTag("local"))
        assertEquals(null, CardMenuCapability.fromTag("not-a-capability"))
    }

    // ---------- resolveRaw 主路径 ----------

    @Test
    fun `resolveRaw parses valid tags and resolves usable item`() {
        // 被 pin：CardMenuResolver.kt:38-55 标签串逐条解析进封闭枚举，全命中后转 resolve 裁决
        val raw = listOf(
            RawCardMenuItem(
                key = "pin-export",
                label = "pin-export",
                weight = 2f,
                capabilityTags = setOf("editable", "local"),
                degrade = CardMenuDegrade.FOLD,
                isDangerous = false,
            ),
        )
        val state = resolved(CardMenuResolver.resolveRaw(context(), raw))
        assertEquals(listOf("pin-export"), visibleKeys(state))
        assertTrue(foldedKeys(state).isEmpty())
        assertTrue(state.hidden.isEmpty())
    }

    @Test
    fun `resolveRaw mixed valid and unknown tag rejects unknown capability`() {
        // 被 pin：CardMenuResolver.kt:41-44 任一标签未命中封闭全集即落 UNKNOWN_CAPABILITY
        val raw = listOf(
            RawCardMenuItem(
                key = "mixed",
                label = "mixed",
                weight = 1f,
                capabilityTags = setOf("editable", "ghost-tag"),
                degrade = CardMenuDegrade.FOLD,
                isDangerous = false,
            ),
        )
        val rejected = CardMenuResolver.resolveRaw(context(), raw) as CardMenuState.Rejected
        assertEquals(CardMenuRejectReason.UNKNOWN_CAPABILITY, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
    }

    // ---------- 项数上限接受边界 ----------

    @Test
    fun `item count exactly at limit resolves and splits three columns`() {
        // 被 pin：CardMenuResolver.kt:75-79 条数 > MAX_ITEM_COUNT 才拒绝；恰好 8 条接受
        val items = (1..CardMenuBudget.MAX_ITEM_COUNT).map { n ->
            item("limit-$n", weight = n.toFloat())
        }
        val state = resolved(CardMenuResolver.resolve(context(), items))
        assertEquals(CardMenuBudget.MAX_VISIBLE_COUNT, state.visible.size)
        assertEquals(
            CardMenuBudget.MAX_ITEM_COUNT - CardMenuBudget.MAX_VISIBLE_COUNT,
            state.folded.size,
        )
        assertTrue(state.hidden.isEmpty())
        assertEquals(
            CardMenuBudget.MAX_ITEM_COUNT,
            state.visible.size + state.folded.size + state.hidden.size,
        )
    }

    // ---------- 校验档优先级 ----------

    @Test
    fun `blank key outranks duplicate key`() {
        // 被 pin：CardMenuResolver.kt:81-86 空白键闸先于 :88-94 重复键闸命中
        val items = listOf(item(" "), item("dup"), item("dup"))
        val rejected = CardMenuResolver.resolve(context(), items) as CardMenuState.Rejected
        assertEquals(CardMenuRejectReason.BLANK_KEY, rejected.reason)
    }

    @Test
    fun `duplicate key outranks non finite weight`() {
        // 被 pin：CardMenuResolver.kt:88-94 重复键闸先于 :96-101 非有限权重闸命中
        val items = listOf(item("dup", weight = Float.NaN), item("dup"))
        val rejected = CardMenuResolver.resolve(context(), items) as CardMenuState.Rejected
        assertEquals(CardMenuRejectReason.DUPLICATE_KEY, rejected.reason)
    }

    // ---------- 能力闸分流 ----------

    @Test
    fun `multi capability item missing one degrades by its own policy`() {
        // 被 pin：CardMenuResolver.kt:147 所需能力任一不满足即不可用；:124-127 按项自带策略分流
        // 项要求 EDITABLE + LOCAL；上下文本地维度关闭，缺 LOCAL，策略 FOLD → 折叠列
        val items = listOf(
            item("basic", weight = 3f),
            item(
                "local-edit",
                weight = 2f,
                caps = setOf(CardMenuCapability.EDITABLE, CardMenuCapability.LOCAL),
                degrade = CardMenuDegrade.FOLD,
            ),
        )
        val state = resolved(CardMenuResolver.resolve(context(local = false), items))
        assertEquals(listOf("basic"), visibleKeys(state))
        assertEquals(listOf("local-edit"), foldedKeys(state))
    }

    @Test
    fun `dangerous item missing capability follows degrade not armed switch`() {
        // 被 pin：CardMenuResolver.kt:147 能力闸先于 :148 危险开关判定；能力不满足不读危险开关
        // 危险项要求 EDITABLE，上下文可编辑关闭；即便 dangerousArmed=true 仍按自带 HIDE 隐藏
        val items = listOf(
            item("basic", weight = 3f),
            item(
                "del-edit",
                weight = 2f,
                caps = setOf(CardMenuCapability.EDITABLE),
                degrade = CardMenuDegrade.HIDE,
                dangerous = true,
            ),
        )
        val state = resolved(
            CardMenuResolver.resolve(context(editable = false, dangerousArmed = true), items),
        )
        assertEquals(listOf("basic"), visibleKeys(state))
        assertTrue(foldedKeys(state).isEmpty())
        assertEquals(listOf("del-edit"), state.hidden.map { it.key })
    }

    // ---------- 折叠列确定序 ----------

    @Test
    fun `folded list ordered by weight descending independent of input order`() {
        // 被 pin：CardMenuResolver.kt:136 folded 同样按 menuComparator 排序；:162-163 权重降序、同权重键名升序
        val items = listOf(
            item("fold-low", weight = 1f, caps = setOf(CardMenuCapability.NETWORK), degrade = CardMenuDegrade.FOLD),
            item("fold-high", weight = 3f, caps = setOf(CardMenuCapability.LOCAL), degrade = CardMenuDegrade.FOLD),
        )
        val state = resolved(CardMenuResolver.resolve(context(network = false, local = false), items))
        assertTrue(visibleKeys(state).isEmpty())
        assertEquals(listOf("fold-high", "fold-low"), foldedKeys(state))
    }

    @Test
    fun `item with empty required capability set is usable`() {
        // 被 pin：CardMenuResolver.kt:147 any 作用于空集为 false；无前置能力项直接进可用池
        val items = listOf(item("plain", weight = 1f, caps = emptySet()))
        val state = resolved(CardMenuResolver.resolve(context(), items))
        assertEquals(listOf("plain"), visibleKeys(state))
    }

    // ---------- 归约幂等 ----------

    @Test
    fun `reduce repeated twice agrees with direct resolve`() {
        // 被 pin：CardMenuResolver.kt:61-63 reduce 唯一事件 Evaluate 触发裁决；重复归约同结论
        val items = listOf(
            item("pin", weight = 3f),
            item("del", weight = 2f, dangerous = true, degrade = CardMenuDegrade.HIDE),
        )
        val direct = CardMenuResolver.resolve(context(), items)
        val viaOnce = CardMenuResolver.reduce(
            CardMenuState.Rejected(CardMenuRejectReason.EMPTY_ITEMS, "前置快照"),
            CardMenuEvent.Evaluate(context(), items),
        )
        val viaTwice = CardMenuResolver.reduce(viaOnce, CardMenuEvent.Evaluate(context(), items))
        assertEquals(direct, viaOnce)
        assertEquals(direct, viaTwice)
    }
}
