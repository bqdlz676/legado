package io.legado.app.ui.map.globe.astro.cosmo

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 附录 M 音效接线单测：槽位名透传、节气沿用既有槽位。纯 JVM。
 */
class AstroSfxWireTest {

    private class CapturePlayer : AstroSfxPlayer {
        val slots = mutableListOf<String>()
        override fun play(slotName: String) { slots += slotName }
    }

    @Test
    fun `星点击槽位透传`() {
        val p = CapturePlayer()
        AstroSfxWire.playStarClick(p)
        assertEquals(listOf(AstroSfxWire.STAR_CLICK_SLOT), p.slots)
    }

    @Test
    fun `星官点击槽位透传`() {
        val p = CapturePlayer()
        AstroSfxWire.playMansionClick(p)
        assertEquals(listOf(AstroSfxWire.MANSION_CLICK_SLOT), p.slots)
    }

    @Test
    fun `节气沿用既有 cosmo_jieqi 槽位`() {
        val p = CapturePlayer()
        AstroSfxWire.playJieqi(p)
        assertEquals(listOf(CosmoSfx.JIEQI_SLOT_NAME), p.slots)
    }
}
