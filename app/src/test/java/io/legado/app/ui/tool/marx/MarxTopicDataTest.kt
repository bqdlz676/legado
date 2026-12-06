package io.legado.app.ui.tool.marx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [MarxTopicData] 适配层纯函数单测（纯 JVM，只用 org.junit，不依赖 Compose / Context）。
 *
 * 覆盖：条目 id 前缀归人物、年龄计算、概念标签解析回退、概念 JSON 双年份 / 双摘录字段回落、
 * 生卒表解析、段 id 前缀归人物。每条用例标注「改坏哪条规则会让它红」。
 */
class MarxTopicDataTest {

    private val conceptJson = """
        {
          "concepts": [
            {
              "id": "c1", "label": "剩余价值", "work": "资本论", "firstYear": 1867,
              "quote": "摘录甲", "prev": [], "next": ["c2"],
              "source": "S1", "license": "PUBLIC-WEB-FACT", "confidence": "high"
            },
            {
              "id": "c2", "label": "资本积累", "first_year": 1863,
              "excerpt": "摘录乙", "prev": ["c1"], "next": []
            }
          ]
        }
    """.trimIndent()

    private val personsJson = """
        {
          "persons": {
            "marx": {"birthYear": 1818, "deathYear": 1883},
            "engels": {"birthYear": 1820, "deathYear": 1895}
          }
        }
    """.trimIndent()

    /** id 前缀归人物：engels-/world- 可辨，其余回落 marx；前缀判错会把恩格斯条目并进马克思轴。 */
    @Test
    fun personPrefixMapping() {
        assertEquals("marx", personOfEntryId("marx-1818-ev0"))
        assertEquals("engels", personOfEntryId("engels-1820-ev0"))
        assertEquals("world", personOfEntryId("world-1818-xx0"))
    }

    /** 年龄 = 年 - 生年；任一端缺考返 null，不补零岁。 */
    @Test
    fun ageComputation() {
        assertEquals(30, ageOf(1848, 1818))
        assertNull(ageOf(null, 1818))
        assertNull(ageOf(1848, null))
    }

    /** 标签解析：索引命中取中文标签；未命中回退原 id，不补编概念名。 */
    @Test
    fun labelResolveFallback() {
        val concepts = parseConcepts(conceptJson)
        assertEquals("剩余价值", labelOf("c1", concepts))
        assertEquals("missing-id", labelOf("missing-id", concepts))
    }

    /** 概念解析：first_year / excerpt 旧字段名回落；空文本返空表。 */
    @Test
    fun parseConceptsFieldFallback() {
        val concepts = parseConcepts(conceptJson)
        assertEquals(2, concepts.size)
        val c1 = concepts.first { it.id == "c1" }
        assertEquals("资本论", c1.work)
        assertEquals(1867, c1.firstYear)
        assertEquals("摘录甲", c1.quote)
        assertEquals(listOf("c2"), c1.next)

        val c2 = concepts.first { it.id == "c2" }
        assertEquals(1863, c2.firstYear)
        assertEquals("摘录乙", c2.quote)
        assertEquals(listOf("c1"), c2.prev)

        assertEquals(emptyList<MarxConceptView>(), parseConcepts(null))
        assertEquals(emptyList<MarxConceptView>(), parseConcepts("not-json"))
    }

    /** 生卒表解析：birthYear / deathYear 落槽；缺考字段为 null。 */
    @Test
    fun parsePersonsBirthDeath() {
        val persons = parsePersons(personsJson)
        assertEquals(1818, persons["marx"]?.birthYear)
        assertEquals(1883, persons["marx"]?.deathYear)
        assertEquals(1820, persons["engels"]?.birthYear)
        assertEquals(1895, persons["engels"]?.deathYear)
        assertNull(parsePersons(null)["marx"])
    }

    /** 段 id 前缀归人物：route-engels-* 归恩格斯，其余归马克思。 */
    @Test
    fun routeSegmentPersonMapping() {
        assertEquals("engels", routePersonOfSegmentId("route-engels-12"))
        assertEquals("marx", routePersonOfSegmentId("route-marx-3"))
    }
}
