package io.legado.app.ui.config.readercore

import io.legado.app.core.host.scrollunroll.UnrollMark
import io.legado.app.ui.config.readercore.bridge.ScrollUnrollBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 卷轴展开桥：空态 / 评估镜像 / 数据缺失落 INVALID。 */
class ScrollUnrollBridgeTest {

    @Test
    fun `initial state marks ok`() {
        val bridge = ScrollUnrollBridge()
        assertEquals(UnrollMark.OK, bridge.mark())
        assertEquals(0, bridge.stats().snapshot()["eventTotal"])
    }

    @Test
    fun `evaluate echoes lengths`() {
        val bridge = ScrollUnrollBridge()
        bridge.evaluate(totalLen = 10_000, unrolledLen = 3_000, axleDiameter = 40, nowMs = 1_000L)
        val snapshot = bridge.snapshot()
        assertEquals(10_000, snapshot.totalLen)
        assertEquals(3_000, snapshot.unrolledLen)
        assertTrue((bridge.stats().snapshot()["evaluateCount"] ?: 0) >= 1)
    }

    @Test
    fun `data missing lands invalid`() {
        val bridge = ScrollUnrollBridge()
        bridge.dataMissing("缺卷轴数据")
        assertEquals(UnrollMark.INVALID, bridge.mark())
    }
}
