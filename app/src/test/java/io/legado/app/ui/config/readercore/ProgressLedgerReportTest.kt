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
 * 阅读进度台账入口单测：经 [ReadProgressBridge] 对 core `readprogress` Host 做行为断言。
 *
 * 四类覆盖：
 *  - 空态：未设计划时 stage Empty、百分比 0、分卷占位为空；
 *  - 边界：缺卷以 -1f 占位且卷不丢；1 基章序入 core 前折算 0 基；
 *    末章 app 口径记 1f，core 钳在 (n-1)/n；
 *  - 桥确实被调：计划 / 更新事件经桥进入 Host，事件总数 / 成功数可观测；
 *  - 换算对照：core 快照与 app 章进度公式并排呈现，互不覆盖。
 *
 * 数值按 core 实现真实输出手算；整数计数全等比对，浮点走容差，改坏即红。
 */
class ProgressLedgerReportTest {

    @Test
    fun `fresh bridge starts empty without plan`() {
        val bridge = ReadProgressBridge()
        assertEquals(ProgressStage.Empty, bridge.stage())
        assertEquals(0f, bridge.snapshot().percent, 1e-4f)
        assertTrue(bridge.snapshot().perVolume.isEmpty())
        assertEquals(0, bridge.snapshot().remainingPages)
    }

    @Test
    fun `missing volume kept as minus one slot and counted`() {
        val bridge = ReadProgressBridge()
        bridge.setPlan(listOf(VolumePlan(2, 10), VolumePlan(2, 0)))
        bridge.update(0, 0)
        val snapshot = bridge.snapshot()
        assertEquals(2, snapshot.perVolume.size)
        assertEquals(ReadProgressHost.MISSING_SLOT, snapshot.perVolume[1], 1e-4f)
        assertEquals(1, bridge.stats().snapshot()["missingVolumeCount"])
        assertEquals(ProgressStage.Degraded, bridge.stage())
    }

    @Test
    fun `one based chapter order converts to zero based before core`() {
        val bridge = ReadProgressBridge()
        bridge.setPlan(listOf(VolumePlan(2, 10)))
        // 第 2 章（1 基）→ core 0 基下标 1，章内页 3。
        bridge.updateByChapterOrder(2, 3)
        // core 进度 = (1*10 + 3) / 20 = 0.65。
        assertEquals(0.65f, bridge.snapshot().percent, 1e-4f)
        // app 章进度公式：总章数 2，末章已起读 → 1f。
        assertEquals(1f, requireNotNull(bridge.appChapterProgress(1, 2, 3)), 1e-4f)
        assertTrue((bridge.stats().snapshot()["successCount"] ?: 0) >= 1)
    }

    @Test
    fun `app last chapter reads one while core clamps at n minus one over n`() {
        val bridge = ReadProgressBridge()
        bridge.setPlan(listOf(VolumePlan(2, 10)))
        // 末章末页：core 百分比 = 19/20 = 0.95，不记 1f。
        bridge.update(1, 9)
        assertTrue(bridge.snapshot().percent < 1f)
        assertEquals(0.95f, bridge.snapshot().percent, 1e-4f)
        // app 展示口径：末章读完记 1f。
        assertEquals(1f, requireNotNull(bridge.appChapterProgress(1, 2, 9)), 1e-4f)
    }

    @Test
    fun `bridge drives core host and records success events`() {
        val bridge = ReadProgressBridge()
        bridge.setPlan(listOf(VolumePlan(2, 10)))
        bridge.update(0, 5)
        val stats = bridge.stats().snapshot()
        assertTrue((stats["eventTotal"] ?: 0) >= 2)
        assertEquals(2, stats["successCount"])
        assertEquals(ProgressStage.Ready, bridge.stage())
    }

    @Test
    fun `data missing without plan stays empty with reason`() {
        val bridge = ReadProgressBridge()
        bridge.dataMissing("卷目录读取失败")
        assertEquals(ProgressStage.Empty, bridge.stage())
        assertNull(bridge.appChapterProgress(0, 0, 0))
    }
}
