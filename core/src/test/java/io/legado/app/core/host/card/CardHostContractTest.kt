package io.legado.app.core.host.card

import io.legado.app.core.host.card.CardHostContract.CardContent
import io.legado.app.core.host.card.CardHostContract.CardHostAction
import io.legado.app.core.host.card.CardHostContract.CardHostState
import io.legado.app.core.host.card.CardHostContract.CardInteraction
import io.legado.app.core.host.card.CardHostContract.EmptyVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D29 卡片交互契约状态机单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 断言全部针对真实状态值：选中标志、展开标志、可见性、交互态、返回键吞并标记、
 * 内容槽顺序与导出文件名；不写恒真断言。迁移口径对照既有 `ui/card/` 12 张卡片的
 * 公开回调与五态 / 降级映射，锚点见实现报告第三节。
 */
class CardHostContractTest {

    private fun content(title: String = "史记·项羽本纪") = CardContent(
        title = title,
        subtitle = "一句题注",
        badge = null,
        coverRef = null,
        metaLines = listOf("西汉", "12万字"),
    )

    private fun initial(slots: List<String> = listOf("slot-1", "slot-2")): CardHostState =
        CardHostContract.CardHostState.initial(content(), slots)

    @Test
    fun `tap on idle card selects it`() {
        // ① 点击 → 选中：空闲态 Tap 后 selected=true，交互态转 Selected，展开结论不动。
        val result = CardHostReducer.reduce(initial(), CardHostAction.Tap)

        assertTrue("点击后必须选中", result.next.selected)
        assertEquals("点击后交互态为 Selected", CardInteraction.Selected, result.next.interaction)
        assertFalse("点击不改变展开结论", result.next.expanded)
        assertFalse("点击不吞并返回键", result.consumeBack)
    }

    @Test
    fun `long press expands card`() {
        // ② 长按 → 展开：空闲态 LongPress 后 expanded=true，选中结论不动。
        val result = CardHostReducer.reduce(initial(), CardHostAction.LongPress)

        assertTrue("长按后必须展开", result.next.expanded)
        assertFalse("长按不置选中", result.next.selected)
    }

    @Test
    fun `back pressed while expanded collapses and consumes back`() {
        // ③ 展开中返回 → 收起：吞并返回键（不上溯宿主），同时 expanded 归 false。
        val expanded = initial().copy(expanded = true)
        val result = CardHostReducer.reduce(expanded, CardHostAction.BackPressed)

        assertTrue("展开态返回键必须被吞并", result.consumeBack)
        assertFalse("吞并后必须收起", result.next.expanded)

        // 反向边界：收起态按返回键不吞并，状态原样交还宿主。
        val collapsed = CardHostReducer.reduce(initial(), CardHostAction.BackPressed)
        assertFalse("收起态返回键不得吞并", collapsed.consumeBack)
        assertFalse("收起态保持未展开", collapsed.next.expanded)
    }

    @Test
    fun `disabled card ignores tap and long press`() {
        // ④ 禁用终态：点击 / 长按都不得把它带出，选中与展开结论保持 false。
        val disabled = initial().copy(interaction = CardInteraction.Disabled)

        val afterTap = CardHostReducer.reduce(disabled, CardHostAction.Tap)
        assertFalse("禁用态点击不得选中", afterTap.next.selected)
        assertEquals("禁用态点击后仍为 Disabled", CardInteraction.Disabled, afterTap.next.interaction)

        val afterLongPress = CardHostReducer.reduce(disabled, CardHostAction.LongPress)
        assertFalse("禁用态长按不得展开", afterLongPress.next.expanded)
        assertEquals("禁用态长按后仍为 Disabled", CardInteraction.Disabled, afterLongPress.next.interaction)
    }

    @Test
    fun `loading and offline block tap like disabled`() {
        // 降级拦截态补充边界：Loading / Offline 同样不响应点击（B18 eventsAllowed=false 口径）。
        val loading = initial().copy(interaction = CardInteraction.Loading)
        val offline = initial().copy(interaction = CardInteraction.Offline)

        val loadingTap = CardHostReducer.reduce(loading, CardHostAction.Tap)
        assertEquals("Loading 态点击后仍为 Loading", CardInteraction.Loading, loadingTap.next.interaction)
        assertFalse("Loading 态点击不得选中", loadingTap.next.selected)

        val offlineTap = CardHostReducer.reduce(offline, CardHostAction.Tap)
        assertEquals("Offline 态点击后仍为 Offline", CardInteraction.Offline, offlineTap.next.interaction)
        assertFalse("Offline 态点击不得选中", offlineTap.next.selected)
    }

    @Test
    fun `content slots and title survive select expand collapse`() {
        // §5.4 口径：选中 / 展开 / 收起全程，内容槽顺序与标题字段逐项相等，不丢槽、不重排。
        val slots = listOf("action", "cast", "timeline", "archive")
        var state = initial(slots)

        state = CardHostReducer.reduce(state, CardHostAction.Tap).next
        assertEquals("点击后槽位顺序不变", slots, state.slots)

        state = CardHostReducer.reduce(state, CardHostAction.LongPress).next
        assertEquals("展开后槽位顺序不变", slots, state.slots)

        state = CardHostReducer.reduce(state, CardHostAction.BackPressed).next
        assertEquals("收起后槽位顺序仍与初始一致", slots, state.slots)
        assertEquals("迁移不改写标题字段", "史记·项羽本纪", state.content.title)
    }

    @Test
    fun `empty variant mapping mirrors legacy priority`() {
        // 空态变体 × 基座态映射，对照 EmptyStateCard.kt:61-70：禁用 > 离线 > 空变体 > 加载 > 默认。
        assertEquals("禁用基座态压过一切变体",
            CardInteraction.Disabled,
            CardHostReducer.resolveEmptyInteraction(EmptyVariant.Offline, CardInteraction.Disabled))
        assertEquals("Offline 变体映射 Offline",
            CardInteraction.Offline,
            CardHostReducer.resolveEmptyInteraction(EmptyVariant.Offline, CardInteraction.Idle))
        assertEquals("NotFound 变体映射 Empty",
            CardInteraction.Empty,
            CardHostReducer.resolveEmptyInteraction(EmptyVariant.NotFound, CardInteraction.Idle))
        assertEquals("Loading 基座态映射 Loading",
            CardInteraction.Loading,
            CardHostReducer.resolveEmptyInteraction(EmptyVariant.EmptyShelf, CardInteraction.Loading))
        assertEquals("空书架常态映射 Idle",
            CardInteraction.Idle,
            CardHostReducer.resolveEmptyInteraction(EmptyVariant.EmptyShelf, CardInteraction.Idle))
    }

    @Test
    fun `dismiss request hides overlay card`() {
        // 浮层消失请求：visible 置 false；不经过事件闸，禁用 / 离线态也可被外部收起。
        val popup = initial().copy(visible = true)
        val result = CardHostReducer.reduce(popup, CardHostAction.DismissRequest)

        assertFalse("消失请求后浮层不可见", result.next.visible)
    }

    @Test
    fun `toggle checked blocked when disabled and payload stays in action`() {
        // 开关回写：禁用态不响应；放行态状态不变，布尔 payload 由宿主读取（动作自身携带）。
        val disabled = initial().copy(interaction = CardInteraction.Disabled)
        val disabledToggle = CardHostReducer.reduce(disabled, CardHostAction.ToggleChecked(true))
        assertEquals("禁用态开关回写被拦截", CardInteraction.Disabled, disabledToggle.next.interaction)

        val enabledToggle = CardHostReducer.reduce(initial(), CardHostAction.ToggleChecked(false))
        assertEquals("放行态回写不改交互态", CardInteraction.Idle, enabledToggle.next.interaction)
        // 布尔 payload 由动作自身携带（ToggleChecked.checked），宿主路由时读取；core 不持久化开关态。
        val toggleAction = CardHostAction.ToggleChecked(true)
        assertTrue("开关动作负载可读取", toggleAction.checked)
    }

    @Test
    fun `apply interaction pushes degraded state from data layer`() {
        val result = CardHostReducer.reduce(initial(), CardHostAction.ApplyInteraction(CardInteraction.Offline))
        assertEquals("外部推入 Offline 落地为 Offline", CardInteraction.Offline, result.next.interaction)
    }

    @Test
    fun `export name sanitizes illegal chars and falls back to unnamed`() {
        // 镜像 ShareCard.kt:228-234：非法字符替换为 _，空书名兜底「未命名」，后缀 .png。
        val named = CardExportName.build("诗/词:集?名*", "2026-11-30")
        assertTrue("非法字符被替换为下划线", named.contains("_"))
        assertTrue("文件名带日期段", named.contains("2026-11-30"))
        assertEquals("导出文件名后缀为 .png", ".png", named.takeLast(4))

        val unnamed = CardExportName.build("   ", "2026-11-30")
        assertEquals("空书名兜底未命名", "未命名_2026-11-30.png", unnamed)
        assertNotEquals("空书名不得产出无名文件", "_2026-11-30.png", unnamed)
    }

    @Test
    fun `noop appearance provider returns neutral slot names without values`() {
        // 槽位接口装配缺失兜底：返回中性档位名；core 侧不出任何具体色值 / 数值。
        val noop = NoopCardAppearanceProvider()
        assertEquals("缺省底面为透明槽位", FillKind.Transparent, noop.backgroundFill(CardInteraction.Idle))
        assertEquals("缺省阴影为无投影", ShadowTier.None, noop.shadowTier(CardInteraction.Idle))
        assertFalse("缺省不叠加颗粒", noop.grain().enabled)
    }

    @Test
    fun `press start and release round trip interaction`() {
        val pressing = CardHostReducer.reduce(initial(), CardHostAction.PressStart)
        assertEquals(CardInteraction.Pressing, pressing.next.interaction)

        val releasedIdle = CardHostReducer.reduce(pressing.next, CardHostAction.PressRelease)
        assertEquals(CardInteraction.Idle, releasedIdle.next.interaction)

        val selected = CardHostReducer.reduce(initial().copy(selected = true), CardHostAction.PressStart)
        val releasedSelected = CardHostReducer.reduce(selected.next, CardHostAction.PressRelease)
        assertEquals(CardInteraction.Selected, releasedSelected.next.interaction)
    }

    @Test
    fun `set visible toggles overlay visibility`() {
        val hidden = CardHostReducer.reduce(initial(), CardHostAction.SetVisible(false))
        assertFalse(hidden.next.visible)
        val shown = CardHostReducer.reduce(initial(), CardHostAction.SetVisible(true))
        assertTrue(shown.next.visible)
    }

    @Test
    fun `contract constants hit areas threshold and blocked set`() {
        assertEquals(3, CardHostContract.Contract.requiredHitAreas.size)
        assertEquals(40f, CardHostContract.Contract.SWIPE_DELETE_THRESHOLD_DP)
        assertEquals(3, CardHostContract.Contract.blockedInteractions.size)
    }

    @Test
    fun `swipe delete and detail tap leave state unchanged`() {
        val disabled = initial().copy(interaction = CardInteraction.Disabled)
        val blocked = CardHostReducer.reduce(disabled, CardHostAction.SwipeDelete)
        assertEquals(CardInteraction.Disabled, blocked.next.interaction)

        val enabled = CardHostReducer.reduce(initial(), CardHostAction.DetailTap)
        assertEquals(CardInteraction.Idle, enabled.next.interaction)
        assertFalse(enabled.next.selected)
    }
}
