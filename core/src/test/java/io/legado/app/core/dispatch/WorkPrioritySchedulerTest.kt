package io.legado.app.core.dispatch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [WorkPriorityScheduler] 运行时优先级调度单测（纯 JVM，无真实线程 / 时钟）。
 *
 * 断言回源生产件 KDoc：阅读/首帧占位让路、3D 不可见停绘、转场压后台、后台串行互斥、
 * 暂停恢复不丢任务且保持原序；每条标注改坏推演（红点）。
 */
class WorkPrioritySchedulerTest {

    private fun reading(id: String) = WorkTask(id = id, priority = WorkPriority.READING)

    private fun scene(id: String) = WorkTask(id = id, priority = WorkPriority.SCENE_3D)

    private fun background(id: String, kind: BackgroundKind) =
        WorkTask(id = id, priority = WorkPriority.BACKGROUND, backgroundKind = kind)

    @Test
    fun `空状态全空队列决策让路且原因空队列`() {
        // 红点：空队列兜底造出任务条目，或原因枚举串档，断言会红。
        val scheduler = WorkPriorityScheduler()
        val decision = scheduler.decide(RuntimeState())
        assertTrue(decision is Decision.Yield)
        assertEquals(YieldReason.QUEUE_EMPTY, (decision as Decision.Yield).reason)
    }

    @Test
    fun `阅读态时可见3D与后台任务全部让路`() {
        // 红点：阅读态仍放行 3D / 后台，执行类型或原因断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(scene("s1"))
        scheduler.enqueue(background("b1", BackgroundKind.DOWNLOAD))
        val decision = scheduler.decide(RuntimeState(inReading = true))
        assertTrue(decision is Decision.Yield)
        assertEquals(YieldReason.READING_OCCUPIED, (decision as Decision.Yield).reason)
        assertEquals(1, scheduler.counters().getValue(WorkPriority.SCENE_3D).yielded)
    }

    @Test
    fun `首帧未有结论前3D与后台让路`() {
        // 红点：首帧未结论即放低优先级任务，执行类型断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(scene("s1"))
        scheduler.enqueue(background("b1", BackgroundKind.EXTRACT))
        val decision = scheduler.decide(RuntimeState(firstFramePending = true))
        assertTrue(decision is Decision.Yield)
        assertEquals(YieldReason.READING_OCCUPIED, (decision as Decision.Yield).reason)
    }

    @Test
    fun `阅读任务优先于3D与后台执行`() {
        // 红点：三档同排时未把阅读档放首位，执行任务 id / 原因断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(reading("r1"))
        scheduler.enqueue(scene("s1"))
        scheduler.enqueue(background("b1", BackgroundKind.DOWNLOAD))
        val decision = scheduler.decide(RuntimeState(scene3dVisible = true))
        assertTrue(decision is Decision.Execute)
        val executed = decision as Decision.Execute
        assertEquals("r1", executed.task.id)
        assertEquals(DecisionReason.EXECUTE_READING, executed.reason)
    }

    @Test
    fun `3D可见时绘制优先于后台`() {
        // 红点：可见 3D 被后台插队，执行任务 id / 原因断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(scene("s1"))
        scheduler.enqueue(background("b1", BackgroundKind.DOWNLOAD))
        val decision = scheduler.decide(RuntimeState(scene3dVisible = true))
        assertTrue(decision is Decision.Execute)
        assertEquals("s1", (decision as Decision.Execute).task.id)
    }

    @Test
    fun `3D不可见时停绘不产出绘制帧`() {
        // 红点：不可见仍放行 3D 绘制帧，执行类型断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(scene("s1"))
        val decision = scheduler.decide(RuntimeState(scene3dVisible = false))
        assertTrue(decision is Decision.Yield)
        assertEquals(YieldReason.SCENE_HIDDEN, (decision as Decision.Yield).reason)
        assertEquals(1, scheduler.counters().getValue(WorkPriority.SCENE_3D).yielded)
        assertNull(scheduler.lastExecutedPriority)
    }

    @Test
    fun `3D不可见时后台任务仍可执行`() {
        // 红点：不可见把后台一并压住，后台执行断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(scene("s1"))
        scheduler.enqueue(background("b1", BackgroundKind.DOWNLOAD))
        val decision = scheduler.decide(RuntimeState(scene3dVisible = false))
        assertTrue(decision is Decision.Execute)
        assertEquals("b1", (decision as Decision.Execute).task.id)
    }

    @Test
    fun `转场翻页期间后台任务让路`() {
        // 红点：转场中后台仍被放行，原因 / 执行类型断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(background("b1", BackgroundKind.DOWNLOAD))
        val decision = scheduler.decide(RuntimeState(transitionActive = true))
        assertTrue(decision is Decision.Yield)
        assertEquals(YieldReason.TRANSITION_YIELD, (decision as Decision.Yield).reason)
        assertEquals(1, scheduler.counters().getValue(WorkPriority.BACKGROUND).yielded)
    }

    @Test
    fun `转场期间可见3D仍优先于后台`() {
        // 红点：转场把 3D 也一起压住，执行类型断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(scene("s1"))
        scheduler.enqueue(background("b1", BackgroundKind.EXTRACT))
        val decision = scheduler.decide(RuntimeState(transitionActive = true, scene3dVisible = true))
        assertTrue(decision is Decision.Execute)
        assertEquals("s1", (decision as Decision.Execute).task.id)
    }

    @Test
    fun `后台解压与下载互斥串行不并行`() {
        // 红点：两类后台同时放行，或槽位未占用导致第二条直接执行，断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(background("dl", BackgroundKind.DOWNLOAD))
        scheduler.enqueue(background("ex", BackgroundKind.EXTRACT))
        val first = scheduler.decide(RuntimeState())
        assertTrue(first is Decision.Execute)
        assertEquals("dl", (first as Decision.Execute).task.id)
        assertEquals("dl", scheduler.activeBackground())
        val second = scheduler.decide(RuntimeState())
        assertTrue(second is Decision.Yield)
        assertEquals(YieldReason.BACKGROUND_BUSY, (second as Decision.Yield).reason)
        assertEquals(1, scheduler.counters().getValue(WorkPriority.BACKGROUND).executed)
        assertEquals(1, scheduler.counters().getValue(WorkPriority.BACKGROUND).yielded)
    }

    @Test
    fun `后台任务跑完释放槽位后下一个放行`() {
        // 红点：完成后未释放串行槽，第二条一直 BUSY，执行断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(background("dl", BackgroundKind.DOWNLOAD))
        scheduler.enqueue(background("ex", BackgroundKind.EXTRACT))
        scheduler.decide(RuntimeState())
        scheduler.completeBackground("dl")
        assertNull(scheduler.activeBackground())
        val decision = scheduler.decide(RuntimeState())
        assertTrue(decision is Decision.Execute)
        assertEquals("ex", (decision as Decision.Execute).task.id)
    }

    @Test
    fun `暂停后台任务不丢失仍在队列`() {
        // 红点：暂停即移除任务，快照 / 原因断言会红。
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

    @Test
    fun `恢复暂停任务后队列保持原序`() {
        // 红点：恢复时把任务挪到队尾，顺序断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(background("b1", BackgroundKind.DOWNLOAD))
        scheduler.enqueue(background("b2", BackgroundKind.EXTRACT))
        scheduler.pause("b1")
        scheduler.resume("b1")
        assertEquals(listOf("b1", "b2"), scheduler.snapshot(WorkPriority.BACKGROUND))
        val decision = scheduler.decide(RuntimeState())
        assertTrue(decision is Decision.Execute)
        assertEquals("b1", (decision as Decision.Execute).task.id)
    }

    @Test
    fun `暂停队首后后续未暂停任务被选中`() {
        // 红点：暂停队首阻塞同档后续任务，第二条执行断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(background("b1", BackgroundKind.DOWNLOAD))
        scheduler.enqueue(background("b2", BackgroundKind.EXTRACT))
        scheduler.pause("b1")
        val decision = scheduler.decide(RuntimeState())
        assertTrue(decision is Decision.Execute)
        assertEquals("b2", (decision as Decision.Execute).task.id)
    }

    @Test
    fun `执行让路计数按优先级分别累计`() {
        // 红点：计数串档或只记执行不记让路，分档数字断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(reading("r1"))
        scheduler.enqueue(scene("s1"))
        scheduler.enqueue(background("b1", BackgroundKind.DOWNLOAD))
        scheduler.decide(RuntimeState(scene3dVisible = true))
        scheduler.decide(RuntimeState(scene3dVisible = true))
        scheduler.decide(RuntimeState())
        scheduler.decide(RuntimeState(transitionActive = true))
        val counters = scheduler.counters()
        assertEquals(1, counters.getValue(WorkPriority.READING).executed)
        assertEquals(1, counters.getValue(WorkPriority.SCENE_3D).executed)
        assertEquals(1, counters.getValue(WorkPriority.BACKGROUND).executed)
        assertEquals(1, counters.getValue(WorkPriority.BACKGROUND).yielded)
    }

    @Test
    fun `取消任务后不再被选中并释放在跑槽`() {
        // 红点：取消不移除在跑槽，或旧条目残留被再次选中，断言会红。
        val scheduler = WorkPriorityScheduler()
        scheduler.enqueue(background("b1", BackgroundKind.DOWNLOAD))
        scheduler.enqueue(background("b2", BackgroundKind.EXTRACT))
        scheduler.decide(RuntimeState())
        scheduler.cancel("b1")
        assertNull(scheduler.activeBackground())
        assertEquals(listOf("b2"), scheduler.snapshot(WorkPriority.BACKGROUND))
        val decision = scheduler.decide(RuntimeState())
        assertTrue(decision is Decision.Execute)
        assertEquals("b2", (decision as Decision.Execute).task.id)
    }

    @Test
    fun `不可见无场景任务且后台为空决策空队列`() {
        // 红点：不可见且无后台时误判场景暂停或串原因，断言会红。
        val scheduler = WorkPriorityScheduler()
        val decision = scheduler.decide(RuntimeState(scene3dVisible = false))
        assertTrue(decision is Decision.Yield)
        assertEquals(YieldReason.QUEUE_EMPTY, (decision as Decision.Yield).reason)
    }
}
