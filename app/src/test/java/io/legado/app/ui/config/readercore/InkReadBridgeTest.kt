package io.legado.app.ui.config.readercore

import io.legado.app.core.host.inkread.InkPoint
import io.legado.app.core.host.inkread.InkStroke
import io.legado.app.core.host.inkread.ReadMark
import io.legado.app.core.host.inkread.ReadStage
import io.legado.app.ui.config.readercore.bridge.InkReadBridge
import org.junit.Assert.assertEquals
import org.junit.Test

/** 手写墨迹读取桥：空态 / 笔画镜像 / 数据缺失落 Failed。 */
class InkReadBridgeTest {

    @Test
    fun `initial state sits empty`() {
        val bridge = InkReadBridge()
        assertEquals(ReadStage.Empty, bridge.stage())
        assertEquals(ReadMark.PLAIN, bridge.lastMark())
        assertEquals(0, bridge.stats().snapshot()["eventTotal"])
    }

    @Test
    fun `dataReady echoes stroke id and point count`() {
        val bridge = InkReadBridge()
        val state = bridge.dataReady(
            InkStroke("s1", listOf(InkPoint(0, 0), InkPoint(10, 10), InkPoint(20, 20))),
            thresholdSq = 100L,
            resampleCount = 5,
        )
        assertEquals("s1", state.strokeId)
        assertEquals(3, state.originalCount)
    }

    @Test
    fun `data missing lands failed`() {
        val bridge = InkReadBridge()
        bridge.dataMissing("无笔画数据")
        assertEquals(ReadStage.Failed, bridge.stage())
        assertEquals(ReadMark.INVALID, bridge.lastMark())
    }
}
