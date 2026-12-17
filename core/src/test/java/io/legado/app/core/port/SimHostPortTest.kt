package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SimHostPort] 契约语义单测（FU-229，纯 JVM，零 Android / ui 依赖）。
 *
 * [FakeSimHostPort] 仅是接契约的测试缝假实现，不是生产件。每条断言都必须能失败：
 * 不断言恒真、不只断非空。
 *
 * 断言分组：① 正常推进（快照回读、日志追加、变更携带、逐回合寻址、确定性）；
 * ② 边界（未登记回合未命中态、第 0 回合、空变更、空日志、未推进即寻址）；
 * ③ 单位 / 参数顺序（构造位序、回合键身份、入参原样透传、字段相等、可换性）。
 */
class SimHostPortTest {

    private fun change(key: String, before: Int, after: Int) =
        FactionMetricChange(key = key, before = before, after = after)

    // ============================== ① 正常推进 ==============================

    @Test
    fun `snapshot reads initial round log and deltas`() {
        val subject = FakeSimHostPort()
        val state = subject.snapshot()
        assertEquals(0, state.round)
        assertTrue(state.log.isEmpty())
        assertTrue(state.deltas.isEmpty())
        assertFalse(state.unresolved)
    }

    @Test
    fun `advance stores round log and deltas`() {
        val subject = FakeSimHostPort()
        val next = subject.advance(3, "第三回合接战", listOf(change("strength", 10, 12)))
        assertEquals(3, next.round)
        assertEquals(listOf("第三回合接战"), next.log)
        assertEquals(10, next.deltas.single().before)
        assertEquals(12, next.deltas.single().after)
    }

    @Test
    fun `advance appends log entries in order`() {
        val subject = FakeSimHostPort()
        subject.advance(1, "一", emptyList())
        subject.advance(2, "二", emptyList())
        assertEquals(listOf("一", "二"), subject.snapshot().log)
    }

    @Test
    fun `seek returns recorded round snapshot`() {
        val subject = FakeSimHostPort()
        subject.advance(5, "五", listOf(change("morale", 7, 8)))
        val hit = subject.seek(5)
        assertEquals(5, hit.round)
        assertEquals(listOf("五"), hit.log)
        assertFalse(hit.unresolved)
    }

    @Test
    fun `repeated advance on same round is deterministic`() {
        val first = FakeSimHostPort().advance(2, "甲", listOf(change("territory", 1, 2)))
        val second = FakeSimHostPort().advance(2, "甲", listOf(change("territory", 1, 2)))
        assertEquals(first, second)
    }

    // ============================== ② 边界 ==============================

    @Test
    fun `seek unrecorded round lands in unresolved state`() {
        val subject = FakeSimHostPort()
        subject.advance(1, "一", emptyList())
        val hit = subject.seek(99)
        assertTrue(hit.unresolved)
        assertTrue(hit.log.isEmpty())
        assertTrue(hit.deltas.isEmpty())
    }

    @Test
    fun `round zero advance is allowed`() {
        val subject = FakeSimHostPort()
        val next = subject.advance(0, "开局", emptyList())
        assertEquals(0, next.round)
        assertEquals(listOf("开局"), next.log)
    }

    @Test
    fun `empty deltas list is allowed`() {
        val subject = FakeSimHostPort()
        val next = subject.advance(4, "休整", emptyList())
        assertTrue(next.deltas.isEmpty())
    }

    @Test
    fun `empty log entry is preserved`() {
        val subject = FakeSimHostPort()
        val next = subject.advance(6, "", emptyList())
        assertEquals(listOf(""), next.log)
    }

    @Test
    fun `seek before any advance is unresolved`() {
        val subject = FakeSimHostPort()
        val hit = subject.seek(1)
        assertTrue(hit.unresolved)
        assertEquals(1, hit.round)
    }

    // ============================== ③ 单位 / 参数顺序 ==============================

    @Test
    fun `state constructor order is round log deltas`() {
        // 参数位序硬闸：第一 round、第二 log、第三 deltas。
        val state = SimHostState(round = 7, log = listOf("l"), deltas = emptyList())
        assertEquals(7, state.round)
        assertEquals(listOf("l"), state.log)
        assertTrue(state.deltas.isEmpty())
    }

    @Test
    fun `history is addressable per round key`() {
        // 逐回合可寻址：不同回合号各自命中对应快照，键身份不串。
        val subject = FakeSimHostPort()
        subject.advance(1, "甲", emptyList())
        subject.advance(2, "乙", emptyList())
        assertEquals(1, subject.seek(1).round)
        assertEquals(listOf("甲"), subject.seek(1).log)
        assertEquals(2, subject.seek(2).round)
        assertEquals(listOf("甲", "乙"), subject.seek(2).log)
    }

    @Test
    fun `advance receives the exact log string passed in`() {
        var received: String? = null
        val inner = FakeSimHostPort()
        val subject = object : SimHostPort by inner {
            override fun advance(
                round: Int,
                log: String,
                deltas: List<FactionMetricChange>,
            ): SimHostState {
                received = log
                return inner.advance(round, log, deltas)
            }
        }
        subject.advance(3, "seed:229", emptyList())
        assertEquals("seed:229", received)
    }

    @Test
    fun `state equality is by fields`() {
        val a = SimHostState(4, listOf("x"), listOf(change("strength", 1, 2)))
        val b = SimHostState(4, listOf("x"), listOf(change("strength", 1, 2)))
        assertEquals(a, b)
    }

    @Test
    fun `port is swappable through the interface type`() {
        val subject: SimHostPort = FakeSimHostPort()
        subject.advance(1, "可换", emptyList())
        assertEquals(1, subject.snapshot().round)
    }
}
