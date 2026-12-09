package io.legado.app.ui.config.backuptool

import io.legado.app.core.host.importqueue.ImportMark
import io.legado.app.core.host.importqueue.ImportStage
import io.legado.app.core.host.importqueue.ImportTask
import io.legado.app.ui.config.backuptool.bridge.ImportQueueBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 导入队列槽位入口单测：经 [ImportQueueBridge] 对 core `importqueue` Host 做行为断言。
 *
 * 四类覆盖：
 *  - 状态流转：入队 → 启动 → 完成收口，runningId 置位后清空，doneCount 对账；
 *  - 边界：同路径重复不入队；非运行任务收口被拒收；空标识 / 空路径计非法；
 *  - 桥确实被调：事件经桥进入 Host，事件总数可观测；
 *  - 空态：初始队列为空、无运行槽；复位后回到空载。
 *
 * 数值按 core 实现真实输出手算；改坏行为即变红。
 */
class ImportQueueBridgeTest {

    private fun task(id: String, path: String, name: String = "n-$id") =
        ImportTask(id = id, path = path, name = name)

    @Test
    fun `enqueue start finish completes running slot`() {
        val bridge = ImportQueueBridge()
        bridge.enqueue(listOf(task("a", "/p/a", "书库备份")))
        assertEquals(ImportStage.Ready, bridge.stage())
        bridge.start("a")
        assertEquals("a", bridge.state().runningId)
        bridge.finish("a")
        assertNull(bridge.state().runningId)
        assertEquals(1, bridge.state().doneCount)
        assertEquals(ImportMark.FINISHED, bridge.lastMark())
    }

    @Test
    fun `duplicate path rejected and non running finish rejected`() {
        val bridge = ImportQueueBridge()
        bridge.enqueue(listOf(task("a", "/p/a")))
        bridge.enqueue(listOf(task("a2", "/p/a", "重复")))
        assertEquals(1, bridge.state().tasks.size)
        assertEquals(1, bridge.stats().duplicateCount)

        bridge.enqueue(listOf(task("b", "/p/b")))
        bridge.start("a")
        bridge.finish("b")
        assertEquals(1, bridge.stats().rejectedCount)
        assertEquals(ImportMark.REJECTED, bridge.lastMark())
        assertEquals(0, bridge.state().doneCount)
    }

    @Test
    fun `blank identity counts invalid without enqueue`() {
        val bridge = ImportQueueBridge()
        bridge.enqueue(listOf(task("  ", "/p/x", "空标识")))
        assertEquals(1, bridge.stats().invalidCount)
        assertTrue(bridge.state().tasks.isEmpty())
    }

    @Test
    fun `bridge dispatches events into core host`() {
        val bridge = ImportQueueBridge()
        bridge.enqueue(listOf(task("a", "/p/a")))
        bridge.start("a")
        bridge.finish("a")
        val snap = bridge.stats().snapshot()
        assertTrue((snap["eventTotal"] ?: 0) >= 3)
        assertEquals(1, bridge.state().doneCount)
    }

    @Test
    fun `initial queue empty and reset clears snapshot`() {
        val bridge = ImportQueueBridge()
        assertEquals(ImportStage.Empty, bridge.stage())
        assertNull(bridge.state().runningId)
        bridge.enqueue(listOf(task("a", "/p/a")))
        bridge.reset()
        assertEquals(ImportStage.Empty, bridge.stage())
        assertTrue(bridge.state().tasks.isEmpty())
        assertNull(bridge.state().runningId)
    }

    @Test
    fun `start another task preempts current back to queued`() {
        val bridge = ImportQueueBridge()
        bridge.enqueue(listOf(task("a", "/p/a"), task("b", "/p/b")))
        bridge.start("a")
        bridge.start("b")
        assertEquals("b", bridge.state().runningId)
        assertEquals(1, bridge.stats().preemptedCount)
        assertEquals(ImportMark.PREEMPTED, bridge.lastMark())
        assertEquals(ImportStage.Degraded, bridge.stage())
    }
}
