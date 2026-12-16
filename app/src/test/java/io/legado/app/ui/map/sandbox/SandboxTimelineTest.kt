package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 沙盘时间轴纯函数单测（切片-06 §时间轴与阶段切换）：阶段索引边界派生、
 * 无阶段定义的等分兜底、战役 JSON `duration` / `phases` 解析与缺省回落。
 * 纯 JVM，不引 Android / Compose。
 */
class SandboxTimelineTest {

    private val phases = listOf(
        CampaignPhase(label = "合围", note = "n1", start = 0, end = 10),
        CampaignPhase(label = "楚歌", note = "n2", start = 10, end = 20),
        CampaignPhase(label = "突围", note = "n3", start = 20, end = 30),
    )

    @Test
    fun `回合落在半开区间边界对应正确阶段`() {
        assertEquals(0, SandboxTimeline.phaseIndexForTurn(0.0, phases))
        assertEquals(0, SandboxTimeline.phaseIndexForTurn(9.9, phases))
        assertEquals(1, SandboxTimeline.phaseIndexForTurn(10.0, phases))
        assertEquals(1, SandboxTimeline.phaseIndexForTurn(19.9, phases))
        assertEquals(2, SandboxTimeline.phaseIndexForTurn(20.0, phases))
        // 末段 end 闭：满回合仍落末段，不越界到不存在的下一段。
        assertEquals(2, SandboxTimeline.phaseIndexForTurn(30.0, phases))
    }

    @Test
    fun `回合越界与非有限值钳到首尾段不抛异常`() {
        assertEquals(0, SandboxTimeline.phaseIndexForTurn(-5.0, phases))
        assertEquals(2, SandboxTimeline.phaseIndexForTurn(35.0, phases))
        assertEquals(0, SandboxTimeline.phaseIndexForTurn(Double.NaN, phases))
        assertEquals(0, SandboxTimeline.phaseIndexForTurn(Double.POSITIVE_INFINITY, phases))
    }

    @Test
    fun `阶段空表索引返回负一`() {
        assertEquals(-1, SandboxTimeline.phaseIndexForTurn(5.0, emptyList()))
    }

    @Test
    fun `无阶段定义按总回合等分兜底`() {
        val fallback = SandboxTimeline.fallbackPhases(totalRounds = 30, segmentCount = 4)
        assertEquals(4, fallback.size)
        assertEquals(0, fallback.first().start)
        assertEquals(30, fallback.last().end)
        assertTrue(fallback.all { it.end > it.start })
    }

    @Test
    fun `总回合或段数非法返回空表不画伪点`() {
        assertTrue(SandboxTimeline.fallbackPhases(totalRounds = 0, segmentCount = 4).isEmpty())
        assertTrue(SandboxTimeline.fallbackPhases(totalRounds = 30, segmentCount = 0).isEmpty())
        assertTrue(SandboxTimeline.fallbackPhases(totalRounds = -1, segmentCount = 4).isEmpty())
    }

    @Test
    fun `等分兜底段数不超过总回合数 不产生零宽段`() {
        val fallback = SandboxTimeline.fallbackPhases(totalRounds = 3, segmentCount = 4)
        assertEquals(3, fallback.size)
        assertTrue(fallback.all { it.end > it.start })
        assertEquals(3, fallback.last().end)
        val pair = SandboxTimeline.fallbackPhases(totalRounds = 2, segmentCount = 4)
        assertEquals(2, pair.size)
        assertTrue(pair.all { it.end > it.start })
    }

    @Test
    fun `解析战役 JSON 回合上限与阶段单源取用`() {
        val campaign = CampaignTerrainParser.parse(campaignJson(duration = 30, phases = null))
        assertTrue(campaign != null)
        assertEquals(30, campaign!!.durationRounds)
        assertEquals(3, campaign.phases.size)
        assertEquals("楚歌", campaign.phases[1].label)
        assertEquals(10, campaign.phases[1].start)
        assertEquals(20, campaign.phases[1].end)
        assertEquals("n2", campaign.phases[1].note)
    }

    @Test
    fun `缺 duration 回合上限回落到阶段最大 end`() {
        val campaign = CampaignTerrainParser.parse(campaignJson(duration = null, phases = null))
        assertTrue(campaign != null)
        assertEquals(30, campaign!!.durationRounds)
    }

    @Test
    fun `缺 phases 阶段表为空回合上限仍取 duration`() {
        val json = campaignJson(duration = 12, phases = "[]")
        val campaign = CampaignTerrainParser.parse(json)
        assertTrue(campaign != null)
        assertEquals(12, campaign!!.durationRounds)
        assertTrue(campaign.phases.isEmpty())
    }

    @Test
    fun `duration 与 phases 都缺时回合上限为零`() {
        val campaign = CampaignTerrainParser.parse(campaignJson(duration = null, phases = "[]"))
        assertTrue(campaign != null)
        assertEquals(0, campaign!!.durationRounds)
        assertTrue(campaign.phases.isEmpty())
    }

    @Test
    fun `残缺 JSON 解析返 null 不抛异常`() {
        assertNull(CampaignTerrainParser.parse(null))
        assertNull(CampaignTerrainParser.parse(""))
        assertNull(CampaignTerrainParser.parse("{not-json"))
    }

    private fun campaignJson(duration: Int?, phases: String?): String {
        val phasesBlock = phases ?: """[
            {"phase":"合围","note":"n1","start":0,"end":10},
            {"phase":"楚歌","note":"n2","start":10,"end":20},
            {"phase":"突围","note":"n3","start":20,"end":30}
        ]"""
        val durationBlock = if (duration == null) "" else """"duration": $duration,"""
        return """
            {
              "id": "t",
              "title": "测试",
              "era": "",
              $durationBlock
              "terrainFocus": {"center": [117.2, 33.5]},
              "terrain": {"heightPixels": [52, 52, 52, 52], "minEl": 11, "maxEl": 153},
              "phases": $phasesBlock
            }
        """.trimIndent()
    }
}
