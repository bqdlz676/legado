package io.legado.app.ui.tool.topic

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 主题域数据面完整性闸（纯 JVM，只用 org.junit + Gson，不联网、不取时钟）。
 *
 * 锁住两类真实资产：
 * - 党史长征 `topics/cpc/long_march.json`：17 段、82 节点、troops 非空率与留空备注契约；
 * - 马克思年表 `topics/marx/timeline.json`：262 条、年份落在可信区间、日期 / 月份 / id 年份前缀自洽。
 *
 * 防回退：段数、节点数、兵力非空条数、年表条数、年份越界、id 前缀漂移、留空备注缺项，
 * 任一项被改坏都会让本用例红。
 */
class TopicDataIntegrityTest {

    /** 长征节点总数（资产冻结口径，与 long_march.json 平表一致）。 */
    private val expectedMarchNodes = 82

    /** 长征段总数（D17 壳 17 段箭头）。 */
    private val expectedMarchSegments = 17

    /** 已回源明载兵力 / 建制的节点条数；其余节点 troops 留 null 并带留空备注。 */
    private val expectedMarchTroopsFilled = 11

    /** 马克思年表条目总数（schema v2 entries 平表）。 */
    private val expectedMarxEntries = 262

    /** 年表可信年份区间：与脚本 YEAR_LO/YEAR_HI 对齐（马恩生平与同期世界史）。 */
    private val yearLower = 1818
    private val yearUpper = 1895

    /** 留空节点封闭备注文案（与资产 troopsNote 字段锁定一致）。 */
    private val missingNote = "未查到可靠出处"

    private fun repositoryRoot(): File {
        val userDirectory = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        return generateSequence(userDirectory) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }

    private fun loadAsset(relative: String): String {
        val file = File(repositoryRoot(), "app/src/main/assets/$relative")
        assertTrue("资产 $relative 必须存在", file.isFile)
        return file.readText(Charsets.UTF_8)
    }

    private fun marchRoot() =
        JsonParser.parseString(loadAsset("topics/cpc/long_march.json")).asJsonObject

    private fun marxRoot() =
        JsonParser.parseString(loadAsset("topics/marx/timeline.json")).asJsonObject

    /** 长征：17 段全读入、segIndex 1..17 升序；82 节点 id 唯一。 */
    @Test
    fun `长征段数为 17 且节点数为 82`() {
        val root = marchRoot()
        val segments = root.getAsJsonArray("segments")
        val nodes = root.getAsJsonArray("nodes")
        assertEquals(expectedMarchSegments, segments.size())
        assertEquals(expectedMarchNodes, nodes.size())

        val indexes = segments.map { it.asJsonObject.get("segIndex").asInt }
        assertEquals((1..expectedMarchSegments).toList(), indexes)

        val ids = nodes.map { it.asJsonObject.get("id").asString }
        assertEquals(ids.size, ids.distinct().size)
    }

    /** 长征：troops 非空率锁定；留空节点必带封闭备注，明载节点备注非空。 */
    @Test
    fun `长征 troops 非空率与留空备注契约闭合`() {
        val nodes = marchRoot().getAsJsonArray("nodes")
        var filled = 0
        var nulled = 0
        for (el in nodes) {
            val obj = el.asJsonObject
            val troops = obj.get("troops")
            val note = obj.get("troopsNote")?.takeIf { it.isJsonPrimitive }?.asString
            val hasTroops = troops != null && troops.isJsonPrimitive && troops.asString.isNotBlank()
            if (hasTroops) {
                filled += 1
                assertTrue("明载兵力节点备注非空", !note.isNullOrBlank())
            } else {
                nulled += 1
                assertEquals("留空节点备注封闭在册", missingNote, note)
            }
        }
        assertEquals(expectedMarchTroopsFilled, filled)
        assertEquals(expectedMarchNodes - expectedMarchTroopsFilled, nulled)
        assertEquals(expectedMarchNodes, filled + nulled)
        // 非空率 = 明载条数 / 节点总数；防止整表被清空或被估算值灌满。
        val nonEmptyRate = filled.toDouble() / expectedMarchNodes
        assertTrue("兵力非空率应大于 0", nonEmptyRate > 0.0)
        assertTrue("兵力非空率不应超过 1", nonEmptyRate <= 1.0)
    }

    /** 马克思年表：262 条全读入，id 唯一。 */
    @Test
    fun `马克思年表条数为 262 且 id 唯一`() {
        val entries = marxRoot().getAsJsonArray("entries")
        assertEquals(expectedMarxEntries, entries.size())
        val ids = entries.map { it.asJsonObject.get("id").asString }
        assertEquals(ids.size, ids.distinct().size)
    }

    /** 马克思年表：每条年份落在可信区间，date / month 与 year 自洽，id 年份前缀一致。 */
    @Test
    fun `年表年份区间与日期字段自洽`() {
        val entries = marxRoot().getAsJsonArray("entries")
        val prefixRegex = Regex("^(marx|engels|world)-(\\d{4})")
        for (el in entries) {
            val obj = el.asJsonObject
            val id = obj.get("id").asString
            val yearRaw = obj.get("year")?.takeIf { it.isJsonPrimitive }?.asString?.toIntOrNull()
            assertNotNull("条目 $id 年份不得缺考（缺考须按口径置 null 并备注）", yearRaw)
            val year = requireNotNull(yearRaw)
            assertTrue("条目 $id 年份 $year 超出 $yearLower-$yearUpper", year in yearLower..yearUpper)

            val date = obj.get("date")?.takeIf { it.isJsonPrimitive }?.asString
            if (date != null) {
                val parts = date.split("-")
                assertTrue("条目 $id 日期格式应含年", parts.size >= 2)
                assertEquals("条目 $id 日期年与 year 一致", year, parts[0].toInt())
                val monthRaw = obj.get("month")?.takeIf { it.isJsonPrimitive }?.asString?.toIntOrNull()
                if (monthRaw != null) {
                    assertEquals("条目 $id 日期月与 month 一致", monthRaw, parts[1].toInt())
                }
            }

            val match = prefixRegex.matchEntirely(id)
            assertTrue("条目 $id id 前缀不合 schema v2 口径", match != null)
            if (match != null) {
                assertEquals("条目 $id id 年份前缀与 year 一致", year, match.groupValues[2].toInt())
            }
        }
    }

    /** 马克思年表：人物生卒区间与 persons 元数据闭合（1818-1883 / 1820-1895）。 */
    @Test
    fun `人物生卒区间元数据闭合`() {
        val persons = marxRoot().getAsJsonObject("persons")
        val marx = persons.getAsJsonObject("marx")
        val engels = persons.getAsJsonObject("engels")
        assertEquals(1818, marx.get("birthYear").asInt)
        assertEquals(1883, marx.get("deathYear").asInt)
        assertEquals(1820, engels.get("birthYear").asInt)
        assertEquals(1895, engels.get("deathYear").asInt)
    }
}
