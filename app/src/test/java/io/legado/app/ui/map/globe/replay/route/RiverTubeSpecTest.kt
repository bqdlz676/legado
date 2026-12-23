package io.legado.app.ui.map.globe.replay.route

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 附录 F 河流管体规格单测：宽度派生半径、分段与相位夹紧、非法参数收口。纯 JVM。
 */
class RiverTubeSpecTest {

    @Test
    fun `默认规格由宽度派生半径`() {
        val spec = RiverTubeSpec.defaultFor(width = 2.0, seedPhase = 0.3)
        assertEquals(0.5, spec.radius, 1e-9)
        assertEquals(8, spec.radialSegments)
        assertEquals(0.3, spec.flowPhase, 1e-9)
    }

    @Test
    fun `相位夹紧到 0 1`() {
        val spec = RiverTubeSpec.defaultFor(width = 2.0, seedPhase = 4.0)
        assertEquals(1.0, spec.flowPhase, 1e-9)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `零宽度拒绝`() {
        RiverTubeSpec(width = 0.0, radius = 0.1, radialSegments = 8, flowSpeed = 0.1, flowPhase = 0.0, shimmer = true)
    }
}
