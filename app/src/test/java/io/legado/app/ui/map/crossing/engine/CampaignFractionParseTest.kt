package io.legado.app.ui.map.crossing.engine

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 折损比例解析共享口径单测：事件 value 与火攻裁决共用 [CampaignController.parseFraction]，
 * 锁定空白 / 非法 / 越界回落到默认值、合法值直通、两端夹紧 0..1 的既有行为。
 * 纯 JVM 逻辑，不引 Compose / Android 运行时。
 */
class CampaignFractionParseTest {

    @Test
    fun `null 与非法串回落到默认比例`() {
        assertEquals(0.3, CampaignController.parseFraction(null, 0.3), 1e-9)
        assertEquals(0.3, CampaignController.parseFraction("not-a-number", 0.3), 1e-9)
        assertEquals(0.3, CampaignController.parseFraction("", 0.3), 1e-9)
    }

    @Test
    fun `合法比例原样直通`() {
        assertEquals(0.5, CampaignController.parseFraction("0.5", 0.3), 1e-9)
    }

    @Test
    fun `越界比例夹紧到 0 与 1`() {
        assertEquals(0.0, CampaignController.parseFraction("-0.4", 0.3), 1e-9)
        assertEquals(1.0, CampaignController.parseFraction("1.7", 0.3), 1e-9)
    }
}
