package io.legado.app.core.dispatch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [WorkPriorityScheduler] 后台闸口（WiFi / 充电 / 空闲）与 fail-safe 冻结单测（纯 JVM）。
 *
 * 断言回源生产件 KDoc：后台三闸全满足且非转场、串行槽空闲才放行；任一闸不满足 Yield
 * [YieldReason.BACKGROUND_GATED]；调度异常冻结后后台 Yield [YieldReason.BACKGROUND_FROZEN]，
 * 阅读 / 首帧 / 可见 3D 照常执行（保前台）；冻结不丢队列，解冻恢复原序；冻结 / 解冻幂等。
 * 每条标注改坏推演（红点）。
 */
class WorkPrioritySchedulerGateTest {

    private fun reading(id: String) = WorkTask(id = id, priority = WorkPriority.READING)

    private fun scene(id: String) = WorkTask(id = id, priority = WorkPriority.SCENE_3D)

    private fun background(id: String, kind: BackgroundKind) =
        WorkTask(id = id, priority = WorkPriority.BACKGROUND, backgroundKind = kind)

    @Test
    fun `非WiFi时后台被闸口挡住并计入后台让路`() {
        // 红点：非 WiFi 仍放行后台，或原因串成 BUSY / GATED 计数未进后台档，断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(background("b1", BackgroundKind.DOWNLOAD))
        val decision = scheduler.decide(RuntimeState(onWifi = false))
        assertTrue(decision is Decision.Yield)
        assertEquals(YieldReason.BACKGROUND_GATED, (decision as Decision.Yield).reason)
        assertEquals(1, scheduler.counters().getValue(WorkPriority.BACKGROUND).yielded)
    }

    @Test
    fun `未充电时后台被闸口挡住并计入后台让路`() {
        // 红点：未充电仍放行后台，或闸口原因 / 计数断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(background("b1", BackgroundKind.EXTRACT))
        val decision = scheduler.decide(RuntimeState(charging = false))
        assertTrue(decision is Decision.Yield)
        assertEquals(YieldReason.BACKGROUND_GATED, (decision as Decision.Yield).reason)
        assertEquals(1, scheduler.counters().getValue(WorkPriority.BACKGROUND).yielded)
    }

    @Test
    fun `非空闲时后台被闸口挡住并计入后台让路`() {
        // 红点：设备繁忙仍放行后台，或闸口原因 / 计数断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(background("b1", BackgroundKind.DOWNLOAD))
        val decision = scheduler.decide(RuntimeState(idle = false))
        assertTrue(decision is Decision.Yield)
        assertEquals(YieldReason.BACKGROUND_GATED, (decision as Decision.Yield).reason)
        assertEquals(1, scheduler.counters().getValue(WorkPriority.BACKGROUND).yielded)
    }

    @Test
    fun `三闸全满足时后台正常放行`() {
        // 红点：闸口默认值误压后台，或满足条件仍 GATED，执行类型 / id 断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(background("b1", BackgroundKind.DOWNLOAD))
        val decision = scheduler.decide(
            RuntimeState(onWifi = true, charging = true, idle = true)
        )
        assertTrue(decision is Decision.Execute)
        assertEquals("b1", (decision as Decision.Execute).task.id)
        assertEquals(DecisionReason.EXECUTE_BACKGROUND, (decision as Decision.Execute).reason)
    }

    @Test
    fun `闸口不挡阅读任务执行`() {
        // 红点：闸口把阅读一并压住，执行类型 / 原因断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(reading("r1"))
        scheduler.enqueue(background("b1", BackgroundKind.DOWNLOAD))
        val decision = scheduler.decide(
            RuntimeState(onWifi = false, charging = false, idle = false)
        )
        assertTrue(decision is Decision.Execute)
        assertEquals("r1", (decision as Decision.Execute).task.id)
        assertEquals(DecisionReason.EXECUTE_READING, (decision as Decision.Execute).reason)
    }

    @Test
    fun `闸口不挡可见3D任务执行`() {
        // 红点：闸口把可见 3D 一并压住，执行类型 / id 断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(scene("s1"))
        scheduler.enqueue(background("b1", BackgroundKind.EXTRACT))
        val decision = scheduler.decide(
            RuntimeState(scene3dVisible = true, onWifi = false, charging = false, idle = false)
        )
        assertTrue(decision is Decision.Execute)
        assertEquals("s1", (decision as Decision.Execute).task.id)
    }

    @Test
    fun `冻结后后台让路而阅读与3D照常执行`() {
        // 红点：冻结把阅读 / 3D 一起压住，或后台仍被放行，执行类型 / 原因断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(reading("r1"))
        scheduler.enqueue(scene("s1"))
        scheduler.enqueue(background("b1", BackgroundKind.DOWNLOAD))
        scheduler.freezeBackgroundOnSchedulerFault()

        val readingDecision = scheduler.decide(RuntimeState(scene3dVisible = true))
        assertTrue(readingDecision is Decision.Execute)
        assertEquals("r1", (readingDecision as Decision.Execute).task.id)

        val sceneDecision = scheduler.decide(RuntimeState(scene3dVisible = true))
        assertTrue(sceneDecision is Decision.Execute)
        assertEquals("s1", (sceneDecision as Decision.Execute).task.id)

        val backgroundDecision = scheduler.decide(RuntimeState())
        assertTrue(backgroundDecision is Decision.Yield)
        assertEquals(YieldReason.BACKGROUND_FROZEN, (backgroundDecision as Decision.Yield).reason)
        assertEquals(1, scheduler.counters().getValue(WorkPriority.BACKGROUND).yielded)
    }

    @Test
    fun `冻结后已入队后台任务仍在队列不丢失`() {
        // 红点：冻结即移出队列，快照断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(background("b1", BackgroundKind.DOWNLOAD))
        scheduler.enqueue(background("b2", BackgroundKind.EXTRACT))
        scheduler.freezeBackgroundOnSchedulerFault()
        assertEquals(listOf("b1", "b2"), scheduler.snapshot(WorkPriority.BACKGROUND))
    }

    @Test
    fun `在跑后台任务冻结时退回队首不丢失`() {
        // 红点：冻结丢弃在跑任务，或未释放串行槽，快照 / 槽位断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(background("b1", BackgroundKind.DOWNLOAD))
        val first = scheduler.decide(RuntimeState())
        assertTrue(first is Decision.Execute)
        assertEquals("b1", scheduler.activeBackground())

        scheduler.freezeBackgroundOnSchedulerFault()
        assertEquals(listOf("b1"), scheduler.snapshot(WorkPriority.BACKGROUND))
        assertNull(scheduler.activeBackground())

        scheduler.unfreezeBackground()
        val decision = scheduler.decide(RuntimeState())
        assertTrue(decision is Decision.Execute)
        assertEquals("b1", (decision as Decision.Execute).task.id)
    }

    @Test
    fun `解冻后恢复原序执行`() {
        // 红点：解冻打乱队列顺序，或冻结条目丢失，第二条执行 id 断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(background("dl", BackgroundKind.DOWNLOAD))
        scheduler.enqueue(background("ex", BackgroundKind.EXTRACT))
        scheduler.freezeBackgroundOnSchedulerFault()
        val frozen = scheduler.decide(RuntimeState())
        assertTrue(frozen is Decision.Yield)
        assertEquals(YieldReason.BACKGROUND_FROZEN, (frozen as Decision.Yield).reason)

        scheduler.unfreezeBackground()
        val first = scheduler.decide(RuntimeState())
        assertTrue(first is Decision.Execute)
        assertEquals("dl", (first as Decision.Execute).task.id)
        scheduler.completeBackground("dl")
        val second = scheduler.decide(RuntimeState())
        assertTrue(second is Decision.Execute)
        assertEquals("ex", (second as Decision.Execute).task.id)
    }

    @Test
    fun `冻结与解冻重复调用幂等`() {
        // 红点：重复冻结 / 解冻抛错，或重复调用破坏队列状态，执行断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(background("b1", BackgroundKind.DOWNLOAD))
        scheduler.freezeBackgroundOnSchedulerFault()
        scheduler.freezeBackgroundOnSchedulerFault()
        scheduler.unfreezeBackground()
        scheduler.unfreezeBackground()
        val decision = scheduler.decide(RuntimeState())
        assertTrue(decision is Decision.Execute)
        assertEquals("b1", (decision as Decision.Execute).task.id)
    }

    @Test
    fun `回归转场翻页期间后台让路`() {
        // 红点：转场中后台仍被放行，原因 / 执行类型断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(background("b1", BackgroundKind.DOWNLOAD))
        val decision = scheduler.decide(RuntimeState(transitionActive = true))
        assertTrue(decision is Decision.Yield)
        assertEquals(YieldReason.TRANSITION_YIELD, (decision as Decision.Yield).reason)
        assertEquals(1, scheduler.counters().getValue(WorkPriority.BACKGROUND).yielded)
    }

    @Test
    fun `回归后台下载解压串行互斥不并行`() {
        // 红点：两类后台同时放行，或槽位未占用导致第二条直接执行，断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(background("dl", BackgroundKind.DOWNLOAD))
        scheduler.enqueue(background("ex", BackgroundKind.EXTRACT))
        val first = scheduler.decide(RuntimeState())
        assertTrue(first is Decision.Execute)
        assertEquals("dl", (first as Decision.Execute).task.id)
        val second = scheduler.decide(RuntimeState())
        assertTrue(second is Decision.Yield)
        assertEquals(YieldReason.BACKGROUND_BUSY, (second as Decision.Yield).reason)
    }

    @Test
    fun `回归暂停后台任务不执行且记暂停原因`() {
        // 红点：暂停即移除任务，或未暂停阻塞后续，快照 / 原因断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(background("b1", BackgroundKind.DOWNLOAD))
        scheduler.enqueue(background("b2", BackgroundKind.EXTRACT))
        scheduler.pause("b1")
        scheduler.pause("b2")
        val decision = scheduler.decide(RuntimeState())
        assertTrue(decision is Decision.Yield)
        assertEquals(YieldReason.PAUSED, (decision as Decision.Yield).reason)
        assertEquals(listOf("b1", "b2"), scheduler.snapshot(WorkPriority.BACKGROUND))
    }
}
