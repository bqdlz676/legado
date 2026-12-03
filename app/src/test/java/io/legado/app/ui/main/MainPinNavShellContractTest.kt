package io.legado.app.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 主壳导航状态机回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / Compose 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [NavShellState] / [NavShellReducer] 既有公开入口
 * 尚未被 [NavShellReducerTest] 按行号钉死的分支逐条补钉：每条断言注释标注被 pin 的源码文件与
 * 行号；阈值沿用既有实现，不新增口径。
 *
 * 〔与既有测试分工〕切槽压栈、逐层返回、浮层闸口、深链跳转与返回、恢复态不压栈等主路径已由
 * [NavShellReducerTest] 覆盖；本件只补：固定槽位顺序、键名别名映射全表、初始态字段钉值、
 * 栈深上限常量、RESTORED 切槽不压栈、浮层开启时深链拒绝、闭合判定口径、空白键名拒绝原因。
 */
class MainPinNavShellContractTest {

    private fun accepted(result: NavReduceResult): NavShellState {
        assertTrue("事件应被接受：$result", result is NavReduceResult.Accepted)
        return (result as NavReduceResult.Accepted).state
    }

    private fun rejected(result: NavReduceResult, reason: NavRejectReason): NavShellState {
        assertTrue("事件应被拒绝：$result", result is NavReduceResult.Rejected)
        val rejected = result as NavReduceResult.Rejected
        assertEquals(reason, rejected.reason)
        return rejected.state
    }

    // ---- 固定槽位顺序 ----

    /** 底栏三槽顺序固定书架 → 发现 → 设置，不增第四槽。 */
    @Test
    fun pin_defaultOrder_isBookshelfExploreSettings() {
        // NavShellState.kt:34 defaultOrder = values().toList()
        // NavShellState.kt:23/26/29 槽位枚举声明顺序 BOOKSHELF, EXPLORE, SETTINGS
        assertEquals(
            listOf(NavTab.BOOKSHELF, NavTab.EXPLORE, NavTab.SETTINGS),
            NavTab.defaultOrder,
        )
        assertEquals(3, NavTab.defaultOrder.size)
    }

    // ---- 键名别名映射全表 ----

    /** 别名表逐键钉死：trim + lowercase 后命中；未知 / 空白 / null 返回 null，不静默兜底槽位。 */
    @Test
    fun pin_byKey_mapsAllAliasesAndRejectsUnknown() {
        // NavShellState.kt:42 when (key?.trim()?.lowercase())
        // NavShellState.kt:43 "bookshelf", "shelf" → BOOKSHELF
        assertEquals(NavTab.BOOKSHELF, NavTab.byKey("bookshelf"))
        assertEquals(NavTab.BOOKSHELF, NavTab.byKey("shelf"))
        assertEquals(NavTab.BOOKSHELF, NavTab.byKey("  SHELF  "))

        // NavShellState.kt:44 "explore", "discovery", "discover" → EXPLORE
        assertEquals(NavTab.EXPLORE, NavTab.byKey("explore"))
        assertEquals(NavTab.EXPLORE, NavTab.byKey("discovery"))
        assertEquals(NavTab.EXPLORE, NavTab.byKey("discover"))

        // NavShellState.kt:45 "settings", "setting", "my" → SETTINGS
        assertEquals(NavTab.SETTINGS, NavTab.byKey("settings"))
        assertEquals(NavTab.SETTINGS, NavTab.byKey("setting"))
        assertEquals(NavTab.SETTINGS, NavTab.byKey("my"))

        // NavShellState.kt:46 else -> null；NavShellState.kt:42 null 入参走 ?. 链回 null
        assertNull(NavTab.byKey("unknown-map"))
        assertNull(NavTab.byKey(""))
        assertNull(NavTab.byKey("   "))
        assertNull(NavTab.byKey(null))
    }

    // ---- 初始态字段钉值 ----

    /** 冷启初始态：书架槽、恢复来源、空栈、浮层关闭、收起档、无深链、焦点未交回。 */
    @Test
    fun pin_initialSnapshot_fieldsFrozen() {
        val state = NavShellState.Initial
        // NavShellState.kt:152-160 Initial 快照逐字段
        assertEquals(NavTab.BOOKSHELF, state.currentTab) // :153
        assertEquals(TabSelectionSource.RESTORED, state.currentSource) // :154
        assertTrue(state.backStack.isEmpty()) // :155
        assertEquals(OverlayStage.CLOSED, state.overlay) // :156
        assertEquals(OverlayHeightTier.COLLAPSED, state.overlayHeight) // :157
        assertTrue(state.deepLink is NavDeepLink.None) // :158
        assertFalse(state.focusReturnedToHost) // :159
    }

    // ---- 栈深上限常量 ----

    /** 返回栈深度上限沿用既有取值 5；本件不自拟阈值（沿用既有实现，不新增口径）。 */
    @Test
    fun pin_maxBackStackDepthIsFive() {
        // NavShellState.kt:144 const MAX_BACK_STACK_DEPTH: Int = 5
        assertEquals(5, NavShellState.MAX_BACK_STACK_DEPTH)
    }

    // ---- 恢复来源切槽不压栈 ----

    /** RESTORED 来源切槽只换当前槽位与来源，不把离槽压入返回栈。 */
    @Test
    fun pin_restoredSelectSwitchesTabWithoutPushing() {
        val state = accepted(
            NavShellReducer.reduce(
                NavShellState.Initial,
                NavShellEvent.SelectTab(NavTab.EXPLORE, TabSelectionSource.RESTORED),
            ),
        )
        // NavShellReducer.kt:143-148 RESTORED 分支：copy(currentTab, currentSource=RESTORED)，无 backStack 改写
        assertEquals(NavTab.EXPLORE, state.currentTab)
        assertEquals(TabSelectionSource.RESTORED, state.currentSource)
        assertTrue(state.backStack.isEmpty())
    }

    // ---- 浮层开启时深链拒绝 ----

    /** 浮层开启期间深链跳转与切槽同闸拒绝，快照原样保留。 */
    @Test
    fun pin_openDeepLinkWhileOverlayOpenRejected() {
        val open = accepted(NavShellReducer.reduce(NavShellState.Initial, NavShellEvent.OpenOverlay))
        assertTrue(open.isOverlayOpen)

        val state = rejected(
            NavShellReducer.reduce(
                open,
                NavShellEvent.OpenDeepLink("explore", "春秋左传", null),
            ),
            NavRejectReason.OVERLAY_OPEN_BLOCKS_TAB_SWITCH,
        )
        // NavShellReducer.kt:161-166 openDeepLink 首闸：isOverlayOpen 拒绝，state 原样
        assertEquals(NavTab.BOOKSHELF, state.currentTab)
        assertEquals(OverlayStage.OPENED, state.overlay)
        assertTrue(state.backStack.isEmpty())
    }

    // ---- 浮层开合判定口径 ----

    /** isOverlayOpen 仅 OPENED / FOCUSED 为真，CLOSED 为假。 */
    @Test
    fun pin_isOverlayOpen_onlyOpenAndFocusedTrue() {
        // NavShellState.kt:164 isOverlayOpen get() = overlay != CLOSED
        assertFalse(NavShellState.Initial.isOverlayOpen)

        val opened = NavShellState.Initial.copy(overlay = OverlayStage.OPENED)
        assertTrue(opened.isOverlayOpen)

        val focused = NavShellState.Initial.copy(overlay = OverlayStage.FOCUSED)
        assertTrue(focused.isOverlayOpen)
    }

    // ---- 空白键名拒绝原因留痕 ----

    /** 空白深链键名落 Invalid，原因文案记「空白」，不用 null 表示失败。 */
    @Test
    fun pin_blankDeepLinkKeyRecordsInvalidReason() {
        val state = rejected(
            NavShellReducer.reduce(
                NavShellState.Initial,
                NavShellEvent.OpenDeepLink("   ", null, null),
            ),
            NavRejectReason.UNKNOWN_TAB,
        )
        // NavShellReducer.kt:169 reason = "…无法解析：${tabKey.ifBlank { "空白" }}"
        assertTrue(state.deepLink is NavDeepLink.Invalid)
        val invalid = state.deepLink as NavDeepLink.Invalid
        assertTrue(invalid.reason.contains("空白"))
        assertFalse(invalid.reason.isBlank())
    }

    // ---- 栈上限触顶淘汰最旧 ----

    /** 连续切槽触顶后栈长钉在上限，最旧条目先淘汰，栈内按尾进顺序保留。 */
    @Test
    fun pin_stackAtCapEvictsOldestEntry() {
        var state: NavShellState = NavShellState.Initial
        val switches = listOf(
            NavTab.EXPLORE,
            NavTab.SETTINGS,
            NavTab.EXPLORE,
            NavTab.SETTINGS,
            NavTab.EXPLORE,
            NavTab.SETTINGS,
        )
        for (tab in switches) {
            state = accepted(
                NavShellReducer.reduce(
                    state,
                    NavShellEvent.SelectTab(tab, TabSelectionSource.CLICK),
                ),
            )
        }
        // NavShellReducer.kt:126-129 pushStack：next.size > MAX_BACK_STACK_DEPTH 时 drop(1)
        assertEquals(NavShellState.MAX_BACK_STACK_DEPTH, state.backStack.size)
        assertEquals(NavTab.EXPLORE, state.backStack.first())
        assertEquals(NavTab.EXPLORE, state.backStack.last())
    }
}
