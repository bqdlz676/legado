package io.legado.app.ui.tool.party

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D19 四渡赤水合规闸门验收：非史实标注逐字一致、phase 数量、结论展示闸门。
 * 规格：D19 ③；F-25 反事实仅四渡赤水；路线 §7.3 缺标注结论不展示。
 */
class ChishuiGuardTest {

    private fun scenario(disclaimer: String, phaseCount: Int = 4) = ChishuiGuard.ChishuiScenario(
        sides = listOf("中央红军", "国民党军"),
        phases = (1..phaseCount).map {
            ChishuiGuard.ChishuiPhase(name = "第 $it 渡赤水", crossings = emptyList(), armies = emptyList())
        },
        disclaimer = disclaimer,
    )

    @Test
    fun `标注逐字一致且四 phase 校验通过`() {
        val result = ChishuiGuard.validate(scenario(ChishuiGuard.DISCLAIMER))
        assertTrue(result.ok)
        assertTrue(result.reasons.isEmpty())
    }

    @Test
    fun `标注缺失或不符 校验不通过并给出理由`() {
        val result = ChishuiGuard.validate(scenario("推演仅供参考"))
        assertFalse(result.ok)
        assertTrue(result.reasons.any { it.contains("标注") })
    }

    @Test
    fun `phase 数量不符 校验不通过`() {
        val result = ChishuiGuard.validate(scenario(ChishuiGuard.DISCLAIMER, phaseCount = 3))
        assertFalse(result.ok)
        assertTrue(result.reasons.any { it.contains("phase 数量") })
    }

    @Test
    fun `结论带非史实标注才允许展示`() {
        val text = "反事实推演结果。${ChishuiGuard.DISCLAIMER}"
        assertTrue(ChishuiGuard.conclusionLabelPresent(text))
        assertFalse(ChishuiGuard.conclusionLabelPresent("推演结果，未加标注"))
        assertFalse(ChishuiGuard.conclusionLabelPresent(null))
    }

    @Test
    fun `场景解析保留兵力空缺 不填估算值`() {
        val raw: Map<String, Any?> = mapOf(
            "disclaimer" to ChishuiGuard.DISCLAIMER,
            "sides" to listOf(mapOf("name" to "中央红军")),
            "phases" to listOf(
                mapOf(
                    "name" to "一渡赤水",
                    "crossings" to listOf("土城浑溪口"),
                    "armies" to listOf(
                        mapOf("id" to "red-1", "name" to "红一军团", "side" to "red", "strength" to null),
                    ),
                ),
            ),
        )
        val parsed = ChishuiGuard.parse(raw)
        requireNotNull(parsed)
        val army = parsed.phases.single().armies.single()
        assertNull(army.strength)
    }
}
