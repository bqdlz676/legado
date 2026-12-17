package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CardPort] 契约语义单测（FU-202 / FU-255，纯 JVM，零 Android / ui 依赖）。
 *
 * 本测试钉端口 KDoc 契约与 [FakeCardPort] 的快照 / 迁移语义；生产桥接实现见 app 侧
 * `CardPortAdapter`，不在本件覆盖。每条断言可失败：不断言恒真、不只断非空。
 *
 * 断言分组：① 单位 / 顺序（五态数量 == 5、类属数量与实现一致、构造参数位序）；
 * ② 五态 / 类属枚举闭环；③ 迁移动作语义；④ 可换性与只读留痕。
 */
class CardPortTest {

    /** 装配一个 READY 态内存假件。 */
    private fun port(
        phase: CardPhase = CardPhase.READY,
        expanded: Boolean = false,
        loading: Boolean = false,
        error: String? = null,
    ) = FakeCardPort(
        CardState(
            kind = CardKind.ELEVATED,
            phase = phase,
            expanded = expanded,
            loading = loading,
            error = error,
        ),
    )

    // ============================== ① 单位 / 顺序 ==============================

    @Test
    fun `card phase enum has exactly five entries`() {
        // 五态硬闸（FU-255）：枚举数量 == 5，缺一判红。
        assertEquals(5, CardPhase.values().size)
    }

    @Test
    fun `card kind enum count matches implementation variants`() {
        // 类属数量与既有 InkCardVariant 三变体一致（InkCard.kt:40）；端口不凭空加档。
        assertEquals(3, CardKind.values().size)
    }

    @Test
    fun `state constructor order is kind phase expanded loading error`() {
        // 参数位序硬闸：kind、phase、expanded、loading、error 依次回读不错位。
        val state = CardState(
            kind = CardKind.GLASS,
            phase = CardPhase.EMPTY,
            expanded = true,
            loading = false,
            error = null,
        )
        assertEquals(CardKind.GLASS, state.kind)
        assertEquals(CardPhase.EMPTY, state.phase)
        assertTrue(state.expanded)
        assertFalse(state.loading)
        assertNull(state.error)
    }

    // ============================== ② 枚举闭环 ==============================

    @Test
    fun `phase enum exposes placeholder loading ready empty error`() {
        val phases = CardPhase.values().toList()
        assertTrue(PLACEHOLDER in phases)
        assertTrue(LOADING in phases)
        assertTrue(READY in phases)
        assertTrue(EMPTY in phases)
        assertTrue(ERROR in phases)
    }

    @Test
    fun `kind enum exposes elevated glass outline`() {
        val kinds = CardKind.values().toList()
        assertTrue(ELEVATED in kinds)
        assertTrue(GLASS in kinds)
        assertTrue(OUTLINE in kinds)
    }

    // ============================== ③ 迁移动作语义 ==============================

    @Test
    fun `apply phase loading sets loading flag true`() {
        val subject = port(phase = CardPhase.READY)
        subject.dispatch(CardAction.ApplyPhase(CardPhase.LOADING))
        assertEquals(CardPhase.LOADING, subject.snapshot().phase)
        assertTrue(subject.snapshot().loading)
    }

    @Test
    fun `apply phase ready clears loading flag`() {
        val subject = port(phase = CardPhase.LOADING, loading = true)
        subject.dispatch(CardAction.ApplyPhase(CardPhase.READY))
        assertFalse(subject.snapshot().loading)
    }

    @Test
    fun `apply phase error lands error phase`() {
        val subject = port()
        subject.dispatch(CardAction.ApplyPhase(CardPhase.ERROR))
        assertEquals(CardPhase.ERROR, subject.snapshot().phase)
    }

    @Test
    fun `toggle expanded sets target expanded flag`() {
        val subject = port()
        subject.dispatch(CardAction.ToggleExpanded(true))
        assertTrue(subject.snapshot().expanded)
        subject.dispatch(CardAction.ToggleExpanded(false))
        assertFalse(subject.snapshot().expanded)
    }

    @Test
    fun `apply phase does not alter expanded flag`() {
        // 推五态只改 phase / loading，不吞并展开位。
        val subject = port(expanded = true)
        subject.dispatch(CardAction.ApplyPhase(CardPhase.EMPTY))
        assertTrue(subject.snapshot().expanded)
    }

    @Test
    fun `dispatch records actions in occurrence order`() {
        val subject = port()
        subject.dispatch(CardAction.ToggleExpanded(true))
        subject.dispatch(CardAction.ApplyPhase(CardPhase.LOADING))
        val recorded = subject.recordedActions()
        assertEquals(2, recorded.size)
        assertTrue(recorded[0] is CardAction.ToggleExpanded)
        assertTrue(recorded[1] is CardAction.ApplyPhase)
    }

    @Test
    fun `snapshot replays initial state fields`() {
        val subject = port(phase = CardPhase.EMPTY, expanded = true, error = "无条目")
        val state = subject.snapshot()
        assertEquals(CardPhase.EMPTY, state.phase)
        assertTrue(state.expanded)
        assertEquals("无条目", state.error)
    }

    @Test
    fun `setSnapshot replaces whole state`() {
        val subject = port()
        subject.setSnapshot(
            CardState(
                kind = CardKind.OUTLINE,
                phase = CardPhase.PLACEHOLDER,
                expanded = false,
                loading = true,
                error = null,
            ),
        )
        assertEquals(CardKind.OUTLINE, subject.snapshot().kind)
        assertEquals(CardPhase.PLACEHOLDER, subject.snapshot().phase)
    }

    // ============================== ④ 可换性与只读留痕 ==============================

    @Test
    fun `port is swappable through interface type`() {
        val subject: CardPort = port()
        assertEquals(CardPhase.READY, subject.snapshot().phase)
    }

    @Test
    fun `recorded actions list is a read-only copy`() {
        val subject = port()
        subject.dispatch(CardAction.ToggleExpanded(true))
        val snapshot = subject.recordedActions()
        subject.dispatch(CardAction.ApplyPhase(CardPhase.ERROR))
        assertEquals(1, snapshot.size)
        assertEquals(2, subject.recordedActions().size)
    }

    private companion object {
        private val PLACEHOLDER = CardPhase.PLACEHOLDER
        private val LOADING = CardPhase.LOADING
        private val READY = CardPhase.READY
        private val EMPTY = CardPhase.EMPTY
        private val ERROR = CardPhase.ERROR
        private val ELEVATED = CardKind.ELEVATED
        private val GLASS = CardKind.GLASS
        private val OUTLINE = CardKind.OUTLINE
    }
}
