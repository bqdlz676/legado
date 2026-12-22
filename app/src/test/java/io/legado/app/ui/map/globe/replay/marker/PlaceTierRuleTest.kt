package io.legado.app.ui.map.globe.replay.marker

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 附录 F 三级城池规则单测：关隘渡口不打柱、近景才浮出；都城全局可见打柱。纯 JVM。
 */
class PlaceTierRuleTest {

    @Test
    fun `都城打柱且全局可见`() {
        assertTrue(PlaceTierRule.hasPillar(PlaceTier.CAPITAL))
        assertFalse(PlaceTierRule.onlyVisibleWhenZoomed(PlaceTier.CAPITAL))
    }

    @Test
    fun `郡邑打柱但近景浮出`() {
        assertTrue(PlaceTierRule.hasPillar(PlaceTier.NORMAL))
        assertTrue(PlaceTierRule.onlyVisibleWhenZoomed(PlaceTier.NORMAL))
    }

    @Test
    fun `关隘渡口不打柱只画脉冲点`() {
        assertFalse(PlaceTierRule.hasPillar(PlaceTier.PASS_FERRY))
        assertTrue(PlaceTierRule.onlyVisibleWhenZoomed(PlaceTier.PASS_FERRY))
    }
}
