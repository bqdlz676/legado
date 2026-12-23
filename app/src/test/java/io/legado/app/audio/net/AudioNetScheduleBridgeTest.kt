package io.legado.app.audio.net

import org.junit.Assert.assertEquals
import org.junit.Test

/** [AudioNetScheduleBridge] 调度归并裁决纯 JVM 验收。 */
class AudioNetScheduleBridgeTest {

    @Test
    fun `离线回落最保守参数`() {
        val params = AudioNetScheduleBridge.resolve(
            online = false,
            transport = AudioNetPolicy.TRANSPORT_CELLULAR,
            isWifi = false,
            cellular = CellularClass.FOUR_G,
        )
        assertEquals(AudioNetPolicy.offlineParams(), params)
        assertEquals(NetTier.UNKNOWN, AudioNetScheduleBridge.tier(false, 0, false, CellularClass.FOUR_G))
    }

    @Test
    fun `在线 WiFi 归 WiFi 档`() {
        val params = AudioNetScheduleBridge.resolve(
            online = true,
            transport = AudioNetPolicy.TRANSPORT_WIFI,
            isWifi = false,
            cellular = CellularClass.TWO_G,
        )
        assertEquals(AudioNetPolicy.paramsOf(NetTier.WIFI), params)
        assertEquals(NetTier.WIFI, AudioNetScheduleBridge.tier(true, AudioNetPolicy.TRANSPORT_WIFI, false, CellularClass.TWO_G))
    }

    @Test
    fun `蜂窝按代际分档`() {
        assertEquals(
            NetTier.FOUR_G,
            AudioNetScheduleBridge.tier(true, AudioNetPolicy.TRANSPORT_CELLULAR, false, CellularClass.FOUR_G),
        )
        assertEquals(
            NetTier.THREE_G,
            AudioNetScheduleBridge.tier(true, AudioNetPolicy.TRANSPORT_CELLULAR, false, CellularClass.THREE_G),
        )
        assertEquals(
            NetTier.TWO_G,
            AudioNetScheduleBridge.tier(true, AudioNetPolicy.TRANSPORT_CELLULAR, false, CellularClass.TWO_G),
        )
    }

    @Test
    fun `蜂窝代际未知落最保守档`() {
        val tier = AudioNetScheduleBridge.tier(true, AudioNetPolicy.TRANSPORT_CELLULAR, false, CellularClass.UNKNOWN)
        assertEquals(NetTier.UNKNOWN, tier)
        assertEquals(AudioNetPolicy.offlineParams(), AudioNetPolicy.paramsOf(tier))
    }
}
