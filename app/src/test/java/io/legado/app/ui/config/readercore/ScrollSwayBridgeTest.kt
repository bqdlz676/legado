package io.legado.app.ui.config.readercore

import io.legado.app.core.host.scrollsway.SwayMark
import io.legado.app.ui.config.readercore.bridge.ScrollSwayBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 摆动惯性桥：空态 / 评估镜像 / 数据缺失落 INVALID。 */
class ScrollSwayBridgeTest {

    @Test
    fun `initial state marks ok`() {
        val bridge = ScrollSwayBridge()
        assertEquals(SwayMark.OK, bridge.mark())
        assertEquals(0, bridge.stats().snapshot()["eventTotal"])
    }

    @Test
    fun `evaluate echoes speed and damping`() {
        val bridge = ScrollSwayBridge()
        bridge.evaluate(speed = 400, damping = 8, nowMs = 1_000L)
        val snapshot = bridge.snapshot()
        assertEquals(400, snapshot.speed)
        assertEquals(8, snapshot.damping)
        assertTrue((bridge.stats().snapshot()["evaluateCount"] ?: 0) >= 1)
    }

    @Test
    fun `data missing lands invalid`() {
        val bridge = ScrollSwayBridge()
        bridge.dataMissing("缺手势数据")
        assertEquals(SwayMark.INVALID, bridge.mark())
    }
}
