package io.legado.app.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB221 · 底部导航每 Tab 返回栈归约器回归 pin 契约测试（决策表钉既有行为；纯 JVM，
 * 只用 org.junit，不引 Android / Compose 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义（W22），只把 [BottomNavMachine] /
 * [BottomNavState] 既有公开入口尚未被 [BottomNavMachineTest] 按行号钉死的
 * 分支逐条补钉：每条断言注释标注被 pin 的源码文件与行号；阈值沿用既有实现，不新增口径。
 *
 * 〔与既有测试分工〕首次切槽、来回切保栈、回栈底层数、返回退一层 / 跨槽回退、超限拒绝、
 * 未知槽 / 空白页拒绝、固定序栈深、回放幂等、空序列已由 [BottomNavMachineTest] 覆盖；
 * 本件只补：键名别名切槽成功、子页标识入栈前 trim、超限拒绝页栈原样不动、回栈底保留
 * 历史与其余槽栈、历史不含当前槽、常量钉值、跨槽回退弹出历史尾部。
 */
class MainPin2BottomNavContractTest {

    private fun navigated(result: BottomNavResult): BottomNavState {
        assertTrue("事件应被接受并落地：$result", result is BottomNavResult.Navigated)
        return (result as BottomNavResult.Navigated).state
    }

    private fun rejected(
        result: BottomNavResult,
        reason: BottomNavRejectReason,
    ): BottomNavState {
        assertTrue("应被拒绝：$result", result is BottomNavResult.Rejected)
        val rejected = result as BottomNavResult.Rejected
        assertEquals(reason, rejected.reason)
        return rejected.stateBefore
    }

    private fun resetToRoot(result: BottomNavResult): BottomNavResult.ResetToRoot {
        assertTrue("应落回栈底：$result", result is BottomNavResult.ResetToRoot)
        return result as BottomNavResult.ResetToRoot
    }

    // ---- 键名别名切槽成功 ----

    /** 设置槽别名键 "my" 解析成功并切槽，离开槽书架入跨槽历史尾部。 */
    @Test
    fun pin_selectByKeyAliasNavigatesToSettings() {
        // BottomNavMachine.kt:52-55 键名解析成功转 selectTab；NavShellState.kt:45 "my" → SETTINGS
        val state = navigated(
            BottomNavMachine.reduce(BottomNavState.Initial, BottomNavEvent.SelectTabByKey("my")),
        )
        assertEquals(NavTab.SETTINGS, state.currentTab)
        assertEquals(listOf(NavTab.BOOKSHELF), state.history)
    }

    // ---- 子页标识入栈前 trim ----

    /** 子页标识首尾空白先 trim 再入栈；纯空白以外的环绕空白不进页栈标识。 */
    @Test
    fun pin_openPageTrimsSurroundingWhitespace() {
        // BottomNavMachine.kt:90 val trimmed = pageId.trim()；:98 压栈尾的是 trim 后的标识
        val state = navigated(
            BottomNavMachine.reduce(BottomNavState.Initial, BottomNavEvent.OpenPage("  detail-1  ")),
        )
        assertEquals(
            listOf(BottomNavState.ROOT_PAGE_ID, "detail-1"),
            state.stackOf(NavTab.BOOKSHELF).pages,
        )
    }

    // ---- 超限拒绝页栈原样不动 ----

    /** 达栈深上限后再压子页被拒，拒绝前页栈列表与深度原样保留，不淘汰、不截断。 */
    @Test
    fun pin_stackOverLimitRejectionLeavesPagesUnchanged() {
        // BottomNavMachine.kt:95-97 栈深 >= MAX_STACK_DEPTH 落 STACK_OVER_LIMIT；
        // :96 超限拒绝回传拒绝前 state，页栈不写入、不淘汰
        var state = BottomNavState.Initial
        repeat(BottomNavState.MAX_STACK_DEPTH - 1) { index ->
            state = navigated(BottomNavMachine.reduce(state, BottomNavEvent.OpenPage("p$index")))
        }
        val beforePages = state.stackOf(NavTab.BOOKSHELF).pages.toList()
        val beforeState = rejected(
            BottomNavMachine.reduce(state, BottomNavEvent.OpenPage("overflow")),
            BottomNavRejectReason.STACK_OVER_LIMIT,
        )
        assertEquals(beforePages, beforeState.stackOf(NavTab.BOOKSHELF).pages)
        assertEquals(BottomNavState.MAX_STACK_DEPTH, beforeState.depthOf(NavTab.BOOKSHELF))
    }

    // ---- 回栈底保留历史与其余槽栈 ----

    /** 重复点当前槽回栈底只清该槽页栈；跨槽历史与其余槽页栈原样保留。 */
    @Test
    fun pin_resetToRootPreservesHistoryAndOtherStacks() {
        // BottomNavMachine.kt:77-83 回栈底只替换被点槽页栈；:63-66 历史追加离开槽、其余槽栈不动
        var state = BottomNavState.Initial
        state = navigated(BottomNavMachine.reduce(state, BottomNavEvent.OpenPage("b1")))
        state = navigated(BottomNavMachine.reduce(state, BottomNavEvent.SelectTab(NavTab.EXPLORE)))
        state = navigated(BottomNavMachine.reduce(state, BottomNavEvent.OpenPage("e1")))
        state = navigated(BottomNavMachine.reduce(state, BottomNavEvent.SelectTab(NavTab.BOOKSHELF)))

        val reset = resetToRoot(
            BottomNavMachine.reduce(state, BottomNavEvent.SelectTab(NavTab.BOOKSHELF)),
        )
        assertEquals(NavTab.BOOKSHELF, reset.tab)
        assertEquals(1, reset.popped)
        assertEquals(listOf(NavTab.BOOKSHELF, NavTab.EXPLORE), reset.state.history)
        assertEquals(2, reset.state.depthOf(NavTab.EXPLORE))
        assertEquals(
            listOf(BottomNavState.ROOT_PAGE_ID),
            reset.state.stackOf(NavTab.BOOKSHELF).pages,
        )
    }

    // ---- 历史不含当前槽 ----

    /** 跨槽历史只记录已离开槽位，切到的目标槽不进历史尾部。 */
    @Test
    fun pin_historyExcludesCurrentTab() {
        // BottomNavMachine.kt:63-66 history = 旧历史 + 离开槽 currentTab，不含目标槽
        val state = navigated(
            BottomNavMachine.reduce(BottomNavState.Initial, BottomNavEvent.SelectTab(NavTab.SETTINGS)),
        )
        assertEquals(NavTab.SETTINGS, state.currentTab)
        assertEquals(listOf(NavTab.BOOKSHELF), state.history)
        assertTrue(NavTab.SETTINGS !in state.history)
    }

    // ---- 常量钉值 ----

    /** 栈深上限 5、根页标识 "root"、初始态三槽各持根页且历史为空；沿用既有实现，不新增口径。 */
    @Test
    fun pin_constantsMaxDepthAndRootPageId() {
        // BottomNavState.kt:80 MAX_STACK_DEPTH = 5（兜底量级，对齐壳级返回栈口径）
        // :83 ROOT_PAGE_ID = "root"；:86-90 Initial：书架槽、三槽根页、空历史
        assertEquals(5, BottomNavState.MAX_STACK_DEPTH)
        assertEquals("root", BottomNavState.ROOT_PAGE_ID)
        assertEquals(NavTab.BOOKSHELF, BottomNavState.Initial.currentTab)
        assertTrue(BottomNavState.Initial.history.isEmpty())
        NavTab.defaultOrder.forEach { tab ->
            assertEquals(
                listOf(BottomNavState.ROOT_PAGE_ID),
                BottomNavState.Initial.stackOf(tab).pages,
            )
        }
    }

    // ---- 跨槽回退弹出历史尾部 ----

    /** 当前槽在根页时返回键回历史尾部相邻槽，历史尾部同步弹出，不保留重复槽位。 */
    @Test
    fun pin_goBackCrossDropsHistoryTail() {
        // BottomNavMachine.kt:115-123 当前槽根页且历史非空时回 history.last()；
        // :121 history = history.dropLast(1) 尾部弹出
        var state = BottomNavState.Initial
        state = navigated(BottomNavMachine.reduce(state, BottomNavEvent.SelectTab(NavTab.EXPLORE)))
        state = navigated(BottomNavMachine.reduce(state, BottomNavEvent.SelectTab(NavTab.SETTINGS)))

        val back = navigated(BottomNavMachine.reduce(state, BottomNavEvent.GoBack))
        assertEquals(NavTab.EXPLORE, back.currentTab)
        assertEquals(listOf(NavTab.BOOKSHELF), back.history)
    }
}
