package io.legado.app.core.lock.gesture

import io.legado.app.core.lock.gesture.state.LockEvent
import io.legado.app.core.lock.gesture.state.LockFace
import io.legado.app.core.lock.gesture.state.LockMachine
import io.legado.app.core.lock.gesture.state.LockStateResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LockMachine] 应用锁四态转移表单测（纯 JVM 纯函数，不读时钟、不记连败）。
 *
 * 断言回源生产件转移表：五条合法边逐一可达；非法边不改态并留原因；冷却结束回
 * VERIFYING 而非 UNLOCKED；canTransit 正反预检；Rejected.current 与入参一致。
 */
class LockStateTest {

    private fun transit(current: LockFace, event: LockEvent): LockStateResult =
        LockMachine.transit(current, event)

    @Test
    fun `LOCKED 发起核验：转移到 VERIFYING`() {
        val r = transit(LockFace.LOCKED, LockEvent.BEGIN_VERIFY)
        assertTrue(r is LockStateResult.Transitioned)
        assertEquals(LockFace.VERIFYING, (r as LockStateResult.Transitioned).to)
        assertEquals(LockFace.LOCKED, r.from)
    }

    @Test
    fun `VERIFYING 核验通过：转移到 UNLOCKED`() {
        val r = transit(LockFace.VERIFYING, LockEvent.VERIFY_OK)
        assertTrue(r is LockStateResult.Transitioned)
        assertEquals(LockFace.UNLOCKED, (r as LockStateResult.Transitioned).to)
    }

    @Test
    fun `VERIFYING 核验失败：转移到 COOLDOWN`() {
        val r = transit(LockFace.VERIFYING, LockEvent.VERIFY_FAIL)
        assertTrue(r is LockStateResult.Transitioned)
        assertEquals(LockFace.COOLDOWN, (r as LockStateResult.Transitioned).to)
    }

    @Test
    fun `COOLDOWN 冷却结束：回到 VERIFYING，不直接放行`() {
        // 红点：冷却结束被直接落到 UNLOCKED，等于绕过核验；目标必须是 VERIFYING。
        val r = transit(LockFace.COOLDOWN, LockEvent.COOLDOWN_END)
        assertTrue(r is LockStateResult.Transitioned)
        assertEquals(LockFace.VERIFYING, (r as LockStateResult.Transitioned).to)
        assertFalse((r as LockStateResult.Transitioned).to == LockFace.UNLOCKED)
    }

    @Test
    fun `UNLOCKED 超时重锁：回到 LOCKED`() {
        val r = transit(LockFace.UNLOCKED, LockEvent.RELOCK)
        assertTrue(r is LockStateResult.Transitioned)
        assertEquals(LockFace.LOCKED, (r as LockStateResult.Transitioned).to)
    }

    @Test
    fun `非法：LOCKED 不接受核验通过事件，状态保持 LOCKED`() {
        val r = transit(LockFace.LOCKED, LockEvent.VERIFY_OK)
        assertTrue(r is LockStateResult.Rejected)
        assertEquals(LockFace.LOCKED, (r as LockStateResult.Rejected).current)
        assertTrue(r.reason.isNotBlank())
    }

    @Test
    fun `非法：UNLOCKED 不接受发起核验事件`() {
        val r = transit(LockFace.UNLOCKED, LockEvent.BEGIN_VERIFY)
        assertTrue(r is LockStateResult.Rejected)
        assertEquals(LockFace.UNLOCKED, (r as LockStateResult.Rejected).current)
    }

    @Test
    fun `非法：COOLDOWN 不接受核验通过事件`() {
        val r = transit(LockFace.COOLDOWN, LockEvent.VERIFY_OK)
        assertTrue(r is LockStateResult.Rejected)
        assertEquals(LockFace.COOLDOWN, (r as LockStateResult.Rejected).current)
    }

    @Test
    fun `非法：VERIFYING 不接受冷却结束事件`() {
        val r = transit(LockFace.VERIFYING, LockEvent.COOLDOWN_END)
        assertTrue(r is LockStateResult.Rejected)
        assertEquals(LockFace.VERIFYING, (r as LockStateResult.Rejected).current)
    }

    @Test
    fun `canTransit 正反预检：合法边为真，非法边为假`() {
        assertTrue(LockMachine.canTransit(LockFace.LOCKED, LockEvent.BEGIN_VERIFY))
        assertFalse(LockMachine.canTransit(LockFace.UNLOCKED, LockEvent.BEGIN_VERIFY))
    }

    @Test
    fun `非法转移不改态：Rejected.current 与入参完全一致`() {
        val r = transit(LockFace.COOLDOWN, LockEvent.RELOCK)
        assertTrue(r is LockStateResult.Rejected)
        assertEquals(LockFace.COOLDOWN, (r as LockStateResult.Rejected).current)
    }

    @Test
    fun `五条合法边的 from 均为入参当前态`() {
        val edge1 = transit(LockFace.LOCKED, LockEvent.BEGIN_VERIFY) as LockStateResult.Transitioned
        val edge2 = transit(LockFace.VERIFYING, LockEvent.VERIFY_OK) as LockStateResult.Transitioned
        val edge3 = transit(LockFace.VERIFYING, LockEvent.VERIFY_FAIL) as LockStateResult.Transitioned
        val edge4 = transit(LockFace.COOLDOWN, LockEvent.COOLDOWN_END) as LockStateResult.Transitioned
        val edge5 = transit(LockFace.UNLOCKED, LockEvent.RELOCK) as LockStateResult.Transitioned
        assertEquals(LockFace.LOCKED, edge1.from)
        assertEquals(LockFace.VERIFYING, edge2.from)
        assertEquals(LockFace.VERIFYING, edge3.from)
        assertEquals(LockFace.COOLDOWN, edge4.from)
        assertEquals(LockFace.UNLOCKED, edge5.from)
    }
}
