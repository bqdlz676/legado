package io.legado.app.core.text.layout.headmargin

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 翻页稳定性单测：同卷同文 same、同卷变文 drift、换卷 volumeSwitch。纯 JVM 夹具。
 */
class StableTest {

    private fun band(text: String): Band = Band.of("HEAD", 30f, text, lineHeightPx = 20f)

    // 卷未变且文字一致：same。
    @Test
    fun `unchanged text within volume is same`() {
        val stable = Stable.stable(band("红楼梦　第一卷"), band("红楼梦　第一卷"), volumeChanged = false)
        assertEquals(StableState.SAME, stable.state)
    }

    // 卷未变但文字变了：drift，同卷漂移交上层告警。
    @Test
    fun `changed text within volume is drift`() {
        val stable = Stable.stable(band("红楼梦　第一卷"), band("红楼梦　第二卷"), volumeChanged = false)
        assertEquals(StableState.DRIFT, stable.state)
        assertEquals("红楼梦　第一卷", stable.prevText)
        assertEquals("红楼梦　第二卷", stable.nextText)
    }

    // volumeChanged = true：即便文字不同也判 volumeSwitch，正常切换允许变。
    @Test
    fun `volume change allows text difference as volume switch`() {
        val stable = Stable.stable(band("红楼梦　第一卷"), band("水浒传　第一回"), volumeChanged = true)
        assertEquals(StableState.VOLUME_SWITCH, stable.state)
    }

    // 换卷且文字恰好相同：仍按 volumeSwitch 记，不回落到 same。
    @Test
    fun `volume switch with equal text stays volume switch`() {
        val stable = Stable.stable(band("题名"), band("题名"), volumeChanged = true)
        assertEquals(StableState.VOLUME_SWITCH, stable.state)
    }
}
