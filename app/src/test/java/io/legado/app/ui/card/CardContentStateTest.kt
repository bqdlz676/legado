package io.legado.app.ui.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卡片族数据面统一出口单测（纯 JVM，不拉起 Compose 运行时）。
 *
 * 覆盖：Ready / Empty / Loading / Error 四态到基座 [CardState] 的折算、正文可见性、
 * 交互许可与持有数据标志；Error 原因串原样回传；四态无遗漏。
 */
class CardContentStateTest {

    @Test
    fun readyMapsToDefaultAndAllowsContentAndInteract() {
        val state = CardContentState.Ready
        assertEquals(CardState.Default, CardContentStateResolver.toCardState(state))
        assertTrue(CardContentStateResolver.showContent(state))
        assertTrue(CardContentStateResolver.interactive(state))
        assertTrue(CardContentStateResolver.hasData(state))
    }

    @Test
    fun emptyKeepsDefaultVisualButNotInteractive() {
        val state = CardContentState.Empty
        assertEquals(CardState.Default, CardContentStateResolver.toCardState(state))
        assertTrue(CardContentStateResolver.showContent(state))
        assertFalse(CardContentStateResolver.interactive(state))
        assertFalse(CardContentStateResolver.hasData(state))
    }

    @Test
    fun loadingShowsSkeletonAndBlocksContent() {
        val state = CardContentState.Loading
        assertEquals(CardState.Loading, CardContentStateResolver.toCardState(state))
        assertFalse(CardContentStateResolver.showContent(state))
        assertFalse(CardContentStateResolver.interactive(state))
        assertFalse(CardContentStateResolver.hasData(state))
    }

    @Test
    fun errorMapsDisabledAndKeepsReason() {
        val state = CardContentState.Error("网络超时")
        assertEquals(CardState.Disabled, CardContentStateResolver.toCardState(state))
        assertTrue(CardContentStateResolver.showContent(state))
        assertFalse(CardContentStateResolver.interactive(state))
        assertFalse(CardContentStateResolver.hasData(state))
        assertEquals("网络超时", state.reason)
    }

    @Test
    fun errorWithBlankReasonStillTakesErrorExit() {
        val state = CardContentState.Error("")
        assertEquals(CardState.Disabled, CardContentStateResolver.toCardState(state))
        assertFalse(CardContentStateResolver.interactive(state))
    }

    @Test
    fun allFourDataStatesAreCoveredByResolver() {
        val states = listOf(
            CardContentState.Ready,
            CardContentState.Empty,
            CardContentState.Loading,
            CardContentState.Error("reason"),
        )
        assertEquals(4, states.size)
        assertTrue(states.all { CardContentStateResolver.toCardState(it) != null })
    }
}
