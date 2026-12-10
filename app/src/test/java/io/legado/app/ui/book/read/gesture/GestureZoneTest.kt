package io.legado.app.ui.book.read.gesture

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * FU-301 [zoneOf] 纯函数单测：五分区命中、分界线归属口径、极窄屏保底、退化尺寸兜底。
 * 其中边界归属断言 4 条（#6–#9），与 KDoc 口径一一对应。
 */
class GestureZoneTest {

    private val config = ZoneConfig(sideBand = 40f, topBand = 40f, bottomBand = 40f)
    private val w = 400f
    private val h = 600f

    @Test
    fun `左上角点归左侧竖带 竖带优先于横带`() {
        assertEquals(Zone.LEFT, zoneOf(0f, 0f, w, h, config))
    }

    @Test
    fun `顶部横带中央归顶部`() {
        assertEquals(Zone.TOP, zoneOf(200f, 10f, w, h, config))
    }

    @Test
    fun `右侧竖带归右侧`() {
        assertEquals(Zone.RIGHT, zoneOf(390f, 300f, w, h, config))
    }

    @Test
    fun `底部横带归底部`() {
        assertEquals(Zone.BOTTOM, zoneOf(200f, 590f, w, h, config))
    }

    @Test
    fun `视图正中归中央区`() {
        assertEquals(Zone.CENTER, zoneOf(200f, 300f, w, h, config))
    }

    @Test
    fun `边界口径 左分界 x==sideBand 不归左侧 归中央`() {
        // x == 40f 恰在左分界：按口径归右侧 / 中央侧，不命中 LEFT。
        assertEquals(Zone.CENTER, zoneOf(40f, 300f, w, h, config))
    }

    @Test
    fun `边界口径 右分界 x==w-sideBand 归右侧`() {
        // x == 360f 恰在右分界：按口径归右侧。
        assertEquals(Zone.RIGHT, zoneOf(360f, 300f, w, h, config))
    }

    @Test
    fun `边界口径 上分界 y==topBand 不归顶部 归中央`() {
        // y == 40f 恰在上分界：按口径归中央 / 下侧侧，不命中 TOP。
        assertEquals(Zone.CENTER, zoneOf(200f, 40f, w, h, config))
    }

    @Test
    fun `边界口径 下分界 y==h-bottomBand 归底部`() {
        // y == 560f 恰在下分界：按口径归底部。
        assertEquals(Zone.BOTTOM, zoneOf(200f, 560f, w, h, config))
    }

    @Test
    fun `极窄屏中央点优先扩占中央区`() {
        // w=80 < 3×sideBand=120，进入极窄口径；中央点仍归中央。
        val narrow = ZoneConfig(sideBand = 40f, topBand = 40f, bottomBand = 40f)
        assertEquals(Zone.CENTER, zoneOf(40f, 300f, 80f, h, narrow))
    }

    @Test
    fun `极窄屏左侧保底15%内归左侧`() {
        val narrow = ZoneConfig(sideBand = 40f, topBand = 40f, bottomBand = 40f)
        // 左保底 = 80 × 0.15 = 12px；x=10 落在保底带内。
        assertEquals(Zone.LEFT, zoneOf(10f, 300f, 80f, h, narrow))
    }

    @Test
    fun `极窄屏右侧保底15%内归右侧`() {
        val narrow = ZoneConfig(sideBand = 40f, topBand = 40f, bottomBand = 40f)
        // 右保底 = 80 × 0.15 = 12px；x=70 落在保底带内。
        assertEquals(Zone.RIGHT, zoneOf(70f, 300f, 80f, h, narrow))
    }

    @Test
    fun `退化宽度归零返回中央 不抛异常`() {
        assertEquals(Zone.CENTER, zoneOf(10f, 10f, 0f, h, config))
    }

    @Test
    fun `负横坐标仍归左侧竖带 不崩溃`() {
        assertEquals(Zone.LEFT, zoneOf(-1f, -1f, w, h, config))
    }

    @Test
    fun `常规屏上分界下方紧邻点归中央区`() {
        assertEquals(Zone.CENTER, zoneOf(200f, 41f, w, h, config))
    }
}
