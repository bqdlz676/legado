package io.legado.app.audio.focus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [FocusSession] 专注闭环纯 JVM 验收。 */
class FocusSessionTest {

    @Test
    fun `完整闭环：选场景 → 计时 → 确认结算`() {
        val session = FocusSession(FocusSession.InMemoryFocusStore(0))
        assertTrue(session.choose(FocusScenario("read", "阅读")))
        assertTrue(session.start(25))
        session.tick(120)
        assertTrue(session.requestEnd())
        val result = session.end(confirmed = true)
        assertTrue(result!!.recorded)
        assertEquals(2, result.minutes)
        assertEquals(1, result.milestone)
        assertTrue(result.shareCard.recorded)
        assertEquals("阅读", result.shareCard.scenarioLabel)
    }

    @Test
    fun `过短不记成绩并给鼓励`() {
        val session = FocusSession(FocusSession.InMemoryFocusStore(0))
        session.choose(FocusScenario("read", "阅读"))
        session.start(25)
        session.tick(30)
        session.requestEnd()
        val result = session.end(confirmed = true)
        assertFalse(result!!.recorded)
        assertEquals(0, result.minutes)
        assertNull(result.milestone)
        assertEquals("这次专注时长较短，再坚持一小会儿就记入成绩啦", result.encouragement)
        assertFalse(result.shareCard.recorded)
    }

    @Test
    fun `结束确认可取消继续`() {
        val session = FocusSession(FocusSession.InMemoryFocusStore(0))
        session.choose(FocusScenario("read", "阅读"))
        session.start(25)
        session.tick(60)
        assertTrue(session.requestEnd())
        assertNull(session.end(confirmed = false))
        assertEquals(FocusPhase.RUNNING, session.phase)
        session.tick(60)
        session.requestEnd()
        val result = session.end(confirmed = true)
        assertTrue(result!!.recorded)
        assertEquals(2, result.minutes)
    }

    @Test
    fun `第 N 次成就阈值命中`() {
        // 历史已有 2 次 → 本次为第 3 次，命中里程碑 3。
        val session = FocusSession(FocusSession.InMemoryFocusStore(2))
        session.choose(FocusScenario("read", "阅读"))
        session.start(10)
        session.tick(120)
        session.requestEnd()
        val result = requireNotNull(session.end(confirmed = true)) { "确认结束应产出结算" }
        assertEquals(3, result.milestone)
    }

    @Test
    fun `未达阈值不给里程碑`() {
        val session = FocusSession(FocusSession.InMemoryFocusStore(4))
        session.choose(FocusScenario("read", "阅读"))
        session.start(10)
        session.tick(120)
        session.requestEnd()
        val result = requireNotNull(session.end(confirmed = true)) { "确认结束应产出结算" }
        assertNull(result.milestone)
    }

    @Test
    fun `中途放弃不计成绩`() {
        val session = FocusSession(FocusSession.InMemoryFocusStore(0))
        session.choose(FocusScenario("read", "阅读"))
        session.start(10)
        session.abandon()
        assertEquals(FocusPhase.ABANDONED, session.phase)
        assertEquals(0, session.elapsedSeconds)
    }
}
