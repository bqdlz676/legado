package io.legado.app.ui.map.globe.mesh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 三轨释放对账台账单测（纯 JVM，不触 Android / GL）：三轨归零、重复释放幂等、
 * 未登记句柄忽略、releaseAll 销账、同句柄换轨。
 */
class DisposeLedgerTest {

    @Test
    fun `三轨登记后全部释放均归零`() {
        val ledger = DisposeLedger()
        ledger.register("sphere-geo", DisposeTrack.GEOMETRY)
        ledger.register("day-sat", DisposeTrack.TEXTURE)
        ledger.register("ocean-mat", DisposeTrack.MATERIAL)
        assertFalse(ledger.disposedAll())

        ledger.release("sphere-geo", DisposeTrack.GEOMETRY)
        ledger.release("day-sat", DisposeTrack.TEXTURE)
        ledger.release("ocean-mat", DisposeTrack.MATERIAL)

        assertTrue(ledger.disposedAll())
        assertEquals(0, ledger.outstanding(DisposeTrack.GEOMETRY))
        assertEquals(0, ledger.outstanding(DisposeTrack.TEXTURE))
        assertEquals(0, ledger.outstanding(DisposeTrack.MATERIAL))
    }

    @Test
    fun `重复释放幂等且未登记句柄忽略`() {
        val ledger = DisposeLedger()
        ledger.register("day-sat", DisposeTrack.TEXTURE)
        // 重复释放不叠计数；未登记句柄释放直接忽略。
        repeat(3) { ledger.release("day-sat", DisposeTrack.TEXTURE) }
        ledger.release("ghost-handle", DisposeTrack.GEOMETRY)

        assertEquals(1, ledger.releasedCount(DisposeTrack.TEXTURE))
        assertEquals(0, ledger.outstanding(DisposeTrack.TEXTURE))
        assertEquals(0, ledger.releasedCount(DisposeTrack.GEOMETRY))
        assertTrue(ledger.disposedAll())
    }

    @Test
    fun `releaseAll 销账全部在册资源`() {
        val ledger = DisposeLedger()
        ledger.register("sphere-geo", DisposeTrack.GEOMETRY)
        ledger.register("night-city", DisposeTrack.TEXTURE)
        ledger.register("cloud-mat", DisposeTrack.MATERIAL)
        ledger.register("label-atlas", DisposeTrack.TEXTURE)

        assertFalse(ledger.disposedAll())
        assertTrue(ledger.releaseAll())
        assertTrue(ledger.disposedAll())
    }

    @Test
    fun `同句柄换轨旧轨记一次释放`() {
        val ledger = DisposeLedger()
        ledger.register("handle-a", DisposeTrack.GEOMETRY)
        ledger.register("handle-a", DisposeTrack.MATERIAL)

        assertEquals(0, ledger.outstanding(DisposeTrack.GEOMETRY))
        assertEquals(1, ledger.outstanding(DisposeTrack.MATERIAL))
        ledger.release("handle-a", DisposeTrack.MATERIAL)
        assertTrue(ledger.disposedAll())
    }
}
