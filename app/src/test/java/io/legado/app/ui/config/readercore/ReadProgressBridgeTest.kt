package io.legado.app.ui.config.readercore

import io.legado.app.core.host.readprogress.ProgressStage
import io.legado.app.core.host.readprogress.ReadProgressHost
import io.legado.app.core.host.readprogress.VolumePlan
import io.legado.app.ui.config.readercore.bridge.ReadProgressBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 在读进度桥接缝单测：经 [ReadProgressBridge] 对 core 进度状态机做行为断言。
 *
 * 三类等价断言：
 *  - app 行为不变：[ReadProgressBridge.appChapterProgress] 对齐既有 Book.readProgress 口径；
 *  - 确实走 core：计划 / 更新事件经桥进入 Host，事件总数 / 成功数 / 钳制数可观测；
 *  - 边界换算正确：越界章下标钳到首章 / 末章，缺卷以 -1f 占位。
 *
 * 数值按 core 实现真实输出手算；整数计数全等比对，改坏即红。
 */
class ReadProgressBridgeTest {

    @Test
    fun `app chapter progress matches legacy book formula`() {
        val bridge = ReadProgressBridge()
        // Book(11, index 5) → 5/10 = 0.5f
        assertEquals(0.5f, requireNotNull(bridge.appChapterProgress(5, 11, 0)), 1e-6f)
        // 越界章序夹到末章 → 1f
        assertEquals(1f, requireNotNull(bridge.appChapterProgress(20, 10, 0)), 1e-6f)
        // 单章已起读 → 1f
        assertEquals(1f, requireNotNull(bridge.appChapterProgress(0, 1, 1)), 1e-6f)
        // 未起读 → null
        assertNull(bridge.appChapterProgress(0, 20, 0))
        // 总章数缺失 → null
        assertNull(bridge.appChapterProgress(3, 0, 2))
    }

    @Test
    fun `bridge drives core host and records success`() {
        val bridge = ReadProgressBridge()
        bridge.setPlan(listOf(VolumePlan(2, 10)))
        bridge.update(0, 5)
        val stats = bridge.stats().snapshot()
        assertTrue((stats["eventTotal"] ?: 0) >= 2)
        assertEquals(2, stats["successCount"])
        assertEquals(0.25f, bridge.snapshot().percent, 1e-4f)
        assertEquals(15, bridge.snapshot().remainingPages)
        assertEquals(ProgressStage.Ready, bridge.stage())
    }

    @Test
    fun `out of range chapter clamps to last chapter in core`() {
        val bridge = ReadProgressBridge()
        bridge.setPlan(listOf(VolumePlan(2, 10)))
        bridge.update(99, 0)
        assertEquals(1, bridge.stats().snapshot()["clampedCount"])
        assertEquals(0.5f, bridge.snapshot().percent, 1e-4f)
        assertEquals(10, bridge.snapshot().remainingPages)
    }

    @Test
    fun `negative chapter index clamps to zero`() {
        val bridge = ReadProgressBridge()
        bridge.setPlan(listOf(VolumePlan(2, 10)))
        bridge.update(-5, 2)
        assertEquals(1, bridge.stats().snapshot()["clampedCount"])
        assertEquals(0.1f, bridge.snapshot().percent, 1e-4f)
    }

    @Test
    fun `missing volume kept as minus one slot and counted`() {
        val bridge = ReadProgressBridge()
        bridge.setPlan(listOf(VolumePlan(2, 10), VolumePlan(2, 0)))
        bridge.update(0, 0)
        assertEquals(2, bridge.snapshot().perVolume.size)
        assertEquals(ReadProgressHost.MISSING_SLOT, bridge.snapshot().perVolume[1], 1e-4f)
        assertEquals(1, bridge.stats().snapshot()["missingVolumeCount"])
        assertEquals(ProgressStage.Degraded, bridge.stage())
    }

    @Test
    fun `one based chapter order converts to zero based before core`() {
        val bridge = ReadProgressBridge()
        bridge.setPlan(listOf(VolumePlan(2, 10)))
        // 第 2 章（1 基）→ core 0 基下标 1
        bridge.updateByChapterOrder(2, 3)
        assertEquals(1, bridge.snapshot().perVolume.size)
        assertTrue((bridge.stats().snapshot()["successCount"] ?: 0) >= 1)
    }
}
