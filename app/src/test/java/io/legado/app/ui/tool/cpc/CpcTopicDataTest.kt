package io.legado.app.ui.tool.cpc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [CpcTopicData] 适配层纯函数单测（纯 JVM，只用 org.junit，不依赖 Compose / Context）。
 *
 * 覆盖：根据地字段落槽、赤水阶段字段落槽、起讫日期串拼法、坏 JSON / 空文本回落。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class CpcTopicDataTest {

    private val areasJson = """
        {
          "areas": [
            {
              "id": "base-jgs-1927", "name": "井冈山革命根据地", "year": 1927,
              "tier": 3, "note": "近似法 B 圈定", "source": "S1",
              "confidence": "high", "type": "polygon"
            }
          ]
        }
    """.trimIndent()

    private val phasesJson = """
        {
          "phases": [
            {
              "name": "一渡赤水", "fromYear": 1935, "fromMonth": 1, "fromDay": 29,
              "toYear": 1935, "toMonth": 1, "toDay": 29,
              "crossings": ["土城浑溪口", "蔡家沱"],
              "armies": [
                {"id": "red-1", "name": "红一军团", "side": "red", "objective": "随主力西渡赤水"}
              ],
              "objective": "甩开当面敌军", "intent": "寻求新机动方向",
              "result": "集结扎西整编", "disclaimer": "推演非史实"
            }
          ]
        }
    """.trimIndent()

    /** 根据地解析：年月日 / 层级 / 口径 / 出处 / 置信度 / 类型逐字段落槽。 */
    @Test
    fun parseAreasFields() {
        val areas = parseAreas(areasJson)
        assertEquals(1, areas.size)
        val area = areas.first()
        assertEquals("base-jgs-1927", area.id)
        assertEquals("井冈山革命根据地", area.name)
        assertEquals(1927, area.year)
        assertEquals(3, area.tier)
        assertEquals("近似法 B 圈定", area.note)
        assertEquals("S1", area.source)
        assertEquals("high", area.confidence)
        assertEquals("polygon", area.type)

        assertEquals(emptyList<CpcAreaView>(), parseAreas(null))
        assertEquals(emptyList<CpcAreaView>(), parseAreas("not-json"))
    }

    /** 赤水阶段解析：日期 / 渡口 / 部队 / 目标意图结果 / 声明逐字段落槽。 */
    @Test
    fun parsePhasesFields() {
        val phases = parsePhases(phasesJson)
        assertEquals(1, phases.size)
        val phase = phases.first()
        assertEquals("chishui-1", phase.id)
        assertEquals("一渡赤水", phase.name)
        assertEquals("1935-01-29", phase.dateRange)
        assertEquals(listOf("土城浑溪口", "蔡家沱"), phase.crossings)
        assertEquals(1, phase.armies.size)
        val army = phase.armies.first()
        assertEquals("red-1", army.id)
        assertEquals("红一军团", army.name)
        assertEquals("red", army.side)
        assertEquals("随主力西渡赤水", army.objective)
        assertEquals("甩开当面敌军", phase.objective)
        assertEquals("寻求新机动方向", phase.intent)
        assertEquals("集结扎西整编", phase.result)
        assertEquals("推演非史实", phase.disclaimer)

        assertEquals(emptyList<CpcPhaseView>(), parsePhases(null))
        assertEquals(emptyList<CpcPhaseView>(), parsePhases("not-json"))
    }

    /** 起讫日期串：起讫同日只落一个日期；不同日拼 `起 – 止`。 */
    @Test
    fun dateRangeFormat() {
        val sameDay = parsePhases(phasesJson).first().dateRange
        assertEquals("1935-01-29", sameDay)

        val diffJson = """
            {"phases": [{"name": "二渡赤水", "fromYear": 1935, "fromMonth": 2, "fromDay": 18,
              "toYear": 1935, "toMonth": 2, "toDay": 21}]}
        """.trimIndent()
        val diffDay = parsePhases(diffJson).first().dateRange
        assertEquals("1935-02-18 – 1935-02-21", diffDay)

        val missingJson = """
            {"phases": [{"name": "三渡赤水"}]}
        """.trimIndent()
        assertNull(parsePhases(missingJson).first().dateRange)
    }

    /** 阶段部队空表：armies 缺考时返空清单，不崩、不补假部队。 */
    @Test
    fun phaseArmiesFallback() {
        val json = """
            {"phases": [{"name": "四渡赤水", "crossings": [], "armies": []}]}
        """.trimIndent()
        val phase = parsePhases(json).first()
        assertEquals(emptyList<CpcArmySlot>(), phase.armies)
        assertEquals(emptyList<String>(), phase.crossings)
    }
}
