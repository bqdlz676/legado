package io.legado.app.ui.config.diag

import io.legado.app.core.host.reviewthread.ThreadPost
import io.legado.app.core.host.volumetristate.VolumeMode
import io.legado.app.ui.config.diag.bridge.BindingThreadBridge
import io.legado.app.ui.config.diag.bridge.BindthreadBridge
import io.legado.app.ui.config.diag.bridge.CpcbaseBridge
import io.legado.app.ui.config.diag.bridge.PomefruitBridge
import io.legado.app.ui.config.diag.bridge.ReviewthreadBridge
import io.legado.app.ui.config.diag.bridge.VolumeTriStateBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 基础与工具件诊断域桥接缝单测（纯 JVM，无容器 / 时钟依赖）。
 *
 * 四类等价断言：
 *  - 状态：core Ready / Degraded / Empty / Failed（音量域无 Empty）经桥回读一致；
 *  - 边界：非法线径、零帖、退化多边形、过密籽格、未知父帖、矛盾增益等边界由 core 收口；
 *  - 桥确实被调：core 累计统计可观测（eventTotal / successCount / invalidCount 等）；
 *  - 空态：零值 / 未输入参数时落 Empty，不产生伪造结论。
 */
class ToolsDiagTest {

    @Test
    fun `binding thread ready after valid holes and bridge calls core`() {
        val bridge = BindingThreadBridge()
        bridge.inspect(holes = listOf(0.2f, 0.5f, 0.8f), pullDelta = 0.2f)
        assertEquals("Ready", bridge.stageName())
        val stats = bridge.stats()
        assertTrue((stats["successCount"] ?: 0L) >= 1L)
        assertTrue(bridge.diag().summary.contains("孔 3"))
    }

    @Test
    fun `bindthread rejects illegal diameter and empty quire`() {
        val illegal = BindthreadBridge()
        illegal.resolve(quires = 6, pagesPerSig = 8, threadDiameter = 0)
        assertEquals("Failed", illegal.stageName())
        assertEquals("bind.thread.illegal_diameter", illegal.reason())
        assertEquals(1L, illegal.stats()["failedCount"])

        val empty = BindthreadBridge()
        empty.resolve(quires = 0, pagesPerSig = 8, threadDiameter = 4)
        assertEquals("Empty", empty.stageName())
        assertEquals("bind.thread.no_quire", empty.reason())
        assertEquals(1L, empty.stats()["emptyCount"])
    }

    @Test
    fun `cpcbase marks degenerate polygon degraded and too few failed`() {
        val degenerate = CpcbaseBridge()
        degenerate.measure(
            xs = listOf(0, 1, 2),
            ys = listOf(0, 1, 2),
            scalePermille = 1000,
            nowMs = 1000L,
        )
        assertEquals("Degraded", degenerate.stageName())

        val tooFew = CpcbaseBridge()
        tooFew.measure(xs = listOf(0, 1), ys = listOf(0, 1), scalePermille = 1000, nowMs = 1000L)
        assertEquals("Failed", tooFew.stageName())
        assertEquals("cpcbase-points-too-few", tooFew.reason())
        assertEquals(1L, tooFew.stats()["invalidCount"])
    }

    @Test
    fun `pomefruit zero input lands empty and dense layout degrades`() {
        val empty = PomefruitBridge()
        empty.inspect(fruitDiameter = 0, seedCount = 9, nowMs = 1000L)
        assertEquals("Empty", empty.stageName())

        val dense = PomefruitBridge()
        dense.inspect(fruitDiameter = 5, seedCount = 9, nowMs = 1000L)
        assertEquals("Degraded", dense.stageName())
        assertTrue(dense.diag().summary.contains("格径 1"))
        assertEquals(1L, dense.stats()["denseCount"])
    }

    @Test
    fun `reviewthread keeps root depth and marks unknown parent orphan`() {
        val ready = ReviewthreadBridge()
        ready.build(
            posts = listOf(ThreadPost("1", "", "作者", "首帖"), ThreadPost("2", "1", "作者", "回复")),
            foldThreshold = 2,
            nowMs = 1000L,
        )
        assertEquals("Ready", ready.stageName())
        assertTrue(ready.diag().summary.contains("最深 1"))

        val orphan = ReviewthreadBridge()
        orphan.build(
            posts = listOf(ThreadPost("1", "", "作者", "首帖"), ThreadPost("2", "99", "作者", "孤根")),
            foldThreshold = 2,
            nowMs = 1000L,
        )
        assertEquals("Degraded", orphan.stageName())
        assertEquals(1L, orphan.stats()["orphanCount"])
    }

    @Test
    fun `volume toggles cycle and invalid persisted record falls back`() {
        val bridge = VolumeTriStateBridge()
        bridge.toggle()
        assertEquals("SFX_ONLY", bridge.diag().summary.substringAfter("模式 ").substringBefore(" ·"))

        val persisted = VolumeTriStateBridge()
        persisted.fromPersist(emptyMap(), fallback = VolumeMode.FULL)
        assertEquals("Degraded", persisted.stageName())
        assertTrue(persisted.reason().isBlank())

        val broken = VolumeTriStateBridge()
        broken.fromPersist(
            mapOf("mode" to "FULL", "bgmGain" to "0.9", "sfxGain" to "0.5", "userMusicActive" to "false"),
            fallback = VolumeMode.FULL,
        )
        assertEquals("Failed", broken.stageName())
        assertEquals("persisted gains violate invariant", broken.reason())
    }
}
