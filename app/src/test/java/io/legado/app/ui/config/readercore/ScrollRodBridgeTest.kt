package io.legado.app.ui.config.readercore

import io.legado.app.core.host.scrollrod.RodMark
import io.legado.app.ui.config.readercore.bridge.ScrollRodBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 卷轴余量桥：空态 / 评估镜像 / 数据缺失落 INVALID。 */
class ScrollRodBridgeTest {

    @Test
    fun `initial state marks ok`() {
        val bridge = ScrollRodBridge()
        assertEquals(RodMark.OK, bridge.mark())
        assertEquals(0, bridge.stats().snapshot()["eventTotal"])
    }

    @Test
    fun `evaluate echoes rod dimensions`() {
        val bridge = ScrollRodBridge()
        bridge.evaluate(width = 20, rodLen = 300, exposedEnd = 10, nowMs = 1_000L)
        val snapshot = bridge.snapshot()
        assertEquals(20, snapshot.width)
        assertEquals(300, snapshot.rodLen)
        assertTrue((bridge.stats().snapshot()["evaluateCount"] ?: 0) >= 1)
    }

    @Test
    fun `data missing lands invalid`() {
        val bridge = ScrollRodBridge()
        bridge.dataMissing("缺测量数据")
        assertEquals(RodMark.INVALID, bridge.mark())
    }
}
