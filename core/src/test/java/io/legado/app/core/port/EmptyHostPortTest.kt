package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [EmptyHostPort] 契约语义单测（FU-205，纯 JVM，零 Android / ui 依赖）。
 *
 * 本测试钉端口 KDoc 契约与 [FakeEmptyHostPort] 的快照 / 迁移语义；生产桥接实现见
 * app 侧 `EmptyHostPortAdapter`，不在本件覆盖。每条断言可失败：不断言恒真、不只断非空。
 *
 * 断言分组：① 正常 5；② 边界 5；③ 单位与参数顺序 5。
 */
class EmptyHostPortTest {

    /** 装配一个 SHELF 态内存假件。 */
    private fun port(kind: EmptyHostKind = EmptyHostKind.SHELF, label: String = "去发现页看看") =
        FakeEmptyHostPort(EmptyHostState(kind = kind, actionLabel = label))

    // ============================== ① 正常 ==============================

    @Test
    fun `snapshot replays kind and action label`() {
        val subject = port(kind = EmptyHostKind.SEARCH, label = "重试")
        val state = subject.snapshot()
        assertEquals(EmptyHostKind.SEARCH, state.kind)
        assertEquals("重试", state.actionLabel)
    }

    @Test
    fun `apply action label updates label`() {
        val subject = port(label = "去发现页看看")
        subject.dispatch(EmptyHostAction.ApplyActionLabel("刷新"))
        assertEquals("刷新", subject.snapshot().actionLabel)
    }

    @Test
    fun `retry action is recorded`() {
        val subject = port()
        subject.dispatch(EmptyHostAction.Retry)
        assertEquals(1, subject.recordedActions().size)
        assertTrue(subject.recordedActions()[0] is EmptyHostAction.Retry)
    }

    @Test
    fun `kind passes through unchanged`() {
        val subject = port(kind = EmptyHostKind.OFFLINE)
        assertEquals(EmptyHostKind.OFFLINE, subject.snapshot().kind)
    }

    @Test
    fun `port is swappable through interface type`() {
        val subject: EmptyHostPort = port()
        assertEquals(EmptyHostKind.SHELF, subject.snapshot().kind)
    }

    // ============================== ② 边界 ==============================

    @Test
    fun `blank action label survives snapshot unchanged`() {
        // 端口自身不归一空白；空白契约由适配层判失败态，本件不兜底编造文案。
        val subject = port(label = "")
        assertEquals("", subject.snapshot().actionLabel)
    }

    @Test
    fun `retry does not alter action label`() {
        val subject = port(label = "去发现页看看")
        subject.dispatch(EmptyHostAction.Retry)
        assertEquals("去发现页看看", subject.snapshot().actionLabel)
    }

    @Test
    fun `apply blank label leaves label blank`() {
        val subject = port()
        subject.dispatch(EmptyHostAction.ApplyActionLabel("   "))
        assertTrue(subject.snapshot().actionLabel.isBlank())
    }

    @Test
    fun `recorded actions list is a read-only copy`() {
        val subject = port()
        subject.dispatch(EmptyHostAction.Retry)
        val snapshot = subject.recordedActions()
        subject.dispatch(EmptyHostAction.ApplyActionLabel("刷新"))
        assertEquals(1, snapshot.size)
        assertEquals(2, subject.recordedActions().size)
    }

    @Test
    fun `other kind is retained`() {
        val subject = port(kind = EmptyHostKind.OTHER)
        assertEquals(EmptyHostKind.OTHER, subject.snapshot().kind)
    }

    // ============================== ③ 单位 / 参数顺序 ==============================

    @Test
    fun `state constructor order is kind actionLabel`() {
        // 参数位序硬闸：kind、actionLabel 依次回读不错位。
        val state = EmptyHostState(kind = EmptyHostKind.REPLY, actionLabel = "查看评论")
        assertEquals(EmptyHostKind.REPLY, state.kind)
        assertEquals("查看评论", state.actionLabel)
    }

    @Test
    fun `empty host kind enum has five entries`() {
        assertEquals(5, EmptyHostKind.values().size)
    }

    @Test
    fun `apply action label carries target label`() {
        val action = EmptyHostAction.ApplyActionLabel("重新加载")
        assertEquals("重新加载", action.actionLabel)
    }

    @Test
    fun `set snapshot replaces whole state`() {
        val subject = port()
        subject.setSnapshot(EmptyHostState(kind = EmptyHostKind.SEARCH, actionLabel = "换个关键词"))
        assertEquals(EmptyHostKind.SEARCH, subject.snapshot().kind)
        assertEquals("换个关键词", subject.snapshot().actionLabel)
    }

    @Test
    fun `dispatch records actions in occurrence order`() {
        val subject = port()
        subject.dispatch(EmptyHostAction.ApplyActionLabel("刷新"))
        subject.dispatch(EmptyHostAction.Retry)
        val recorded = subject.recordedActions()
        assertTrue(recorded[0] is EmptyHostAction.ApplyActionLabel)
        assertTrue(recorded[1] is EmptyHostAction.Retry)
        assertEquals(2, recorded.size)
    }
}
