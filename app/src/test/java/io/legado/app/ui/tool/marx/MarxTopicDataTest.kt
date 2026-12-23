package io.legado.app.ui.tool.marx

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * [MarxTopicData] 适配层纯函数单测（纯 JVM，只用 org.junit，不依赖 Compose / Context）。
 *
 * 覆盖：条目 id 前缀归人物、年龄计算、概念标签解析回退、概念 JSON 双年份 / 双摘录字段回落、
 * 生卒表解析、段 id 前缀归人物、章节目录解析（85 条全读入 / 源序稳定 / 缺城市兜底 / 坏 JSON 空表）。
 * 每条用例标注「改坏哪条规则会让它红」。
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

    private val chapterJson = """
        {
          "entries": [
            {"id": "sec-1", "kind": "章节", "title": "异化劳动", "work": "1844 年经济学哲学手稿", "year": 1844, "city": "巴黎"},
            {"id": "sec-2", "kind": "章节", "title": "私有财产与共产主义", "work": "德意志意识形态", "year": 1845, "city": ""},
            {"id": "ev-1", "kind": "event", "title": "不应收录", "work": "x", "year": 1845, "city": "柏林"}
          ]
        }
    """.trimIndent()

    /** 读真实 timeline.json 资产：先走 classLoader 资源，回落模块相对路径（单测工作目录为 app/ 模块）。 */
    private fun loadRealTimelineText(): String? =
        javaClass.classLoader
            ?.getResourceAsStream("topics/marx/timeline.json")
            ?.bufferedReader(Charsets.UTF_8)
            ?.use { it.readText() }
            ?: listOf(
                File("src/main/assets/topics/marx/timeline.json"),
                File("app/src/main/assets/topics/marx/timeline.json"),
            ).firstOrNull { it.isFile }?.readText(Charsets.UTF_8)

    /** 真实资产：85 条章节全读入，序号 1..85 连续，两次解析源序稳定；章节名 / 卷次不空。 */
    @Test
    fun parseChaptersRealAsset_allLoadedSourceStable() {
        val text = loadRealTimelineText() ?: error("timeline.json 资产应可读")
        val first = parseChapters(text)
        assertEquals(85, first.size)
        // 序号 1..85 连续递增，按资产源序不重排
        assertEquals((1..85).toList(), first.map { it.ordinal })
        // 两次解析序稳定：id 序列逐字一致
        val second = parseChapters(text)
        assertEquals(first.map { it.id }, second.map { it.id })
        // 章节名 / 所属卷次均回源，不留空
        assertTrue(first.all { it.title.isNotBlank() })
        assertTrue(first.all { !it.work.isNullOrBlank() })
    }

    /** 真实资产：缺 city 的章节不丢弃，地点回落封闭兜底文案；有 city 的保留原文不被覆盖。 */
    @Test
    fun parseChaptersMissingCity_fallsBackToClosedCopy() {
        val text = loadRealTimelineText() ?: error("timeline.json 资产应可读")
        // 原始 JSON 中章节且 city 空白的条数（绕过解析兜底，直接回源对账）
        val root = JsonParser.parseString(text)
        val arr = root.asJsonObject.getAsJsonArray("entries")
        var rawMissingCity = 0
        for (i in 0 until arr.size()) {
            val el = arr[i] ?: continue
            if (!el.isJsonObject) continue
            val obj = el.asJsonObject
            val kind = obj.get("kind")
            if (kind == null || !kind.isJsonPrimitive || kind.asString != "章节") continue
            val city = obj.get("city")
            val cityBlank = city == null || !city.isJsonPrimitive || city.asString.isBlank()
            if (cityBlank) rawMissingCity++
        }
        val chapters = parseChapters(text)
        val fallback = chapters.filter { it.place == PLACE_UNKNOWN }
        assertEquals(rawMissingCity, fallback.size)
        // 有 city 的条目保留原文，不被兜底串顶替
        chapters.filter { it.place != PLACE_UNKNOWN }.forEach {
            assertTrue(it.place.isNotBlank())
        }
    }

    /** 合成样本：kind 过滤只收章节；缺 city 落兜底，有 city 留原文；序号按收录序递增。 */
    @Test
    fun parseChaptersSynthetic_cityFallbackAndKindFilter() {
        val chapters = parseChapters(chapterJson)
        assertEquals(2, chapters.size)
        assertEquals("sec-1", chapters[0].id)
        assertEquals(1, chapters[0].ordinal)
        assertEquals("巴黎", chapters[0].place)
        assertEquals("sec-2", chapters[1].id)
        assertEquals(2, chapters[1].ordinal)
        assertEquals(PLACE_UNKNOWN, chapters[1].place)
    }

    /** 坏 JSON / 空文本 / 非数组 entries 一律返空表，不抛异常穿透。 */
    @Test
    fun parseChaptersBadJson_emptyListNoThrow() {
        assertEquals(emptyList<MarxChapterView>(), parseChapters(null))
        assertEquals(emptyList<MarxChapterView>(), parseChapters(""))
        assertEquals(emptyList<MarxChapterView>(), parseChapters("not-json"))
        assertEquals(emptyList<MarxChapterView>(), parseChapters("{\"entries\":{}}"))
        assertEquals(emptyList<MarxChapterView>(), parseChapters("{\"entries\":[\"x\"]}"))
    }

    private fun chapter(
        id: String,
        ordinal: Int,
        title: String,
        work: String?,
    ) = MarxChapterView(
        id = id,
        ordinal = ordinal,
        title = title,
        work = work,
        year = null,
        place = PLACE_UNKNOWN,
    )

    /** 卷分组：同 work 归组且保持源序；null / 空白 work 落兜底卷；组内章数派生一致。 */
    @Test
    fun groupChaptersByWork_groupsInSourceOrderWithFallback() {
        val chapters = listOf(
            chapter("a1", 1, "章一", "手稿"),
            chapter("a2", 2, "章二", "宣言"),
            chapter("a3", 3, "章三", "手稿"),
            chapter("a4", 4, "章四", null),
            chapter("a5", 5, "章五", "  "),
        )
        val groups = groupChaptersByWork(chapters)
        assertEquals(3, groups.size)
        assertEquals("手稿", groups[0].workLabel)
        assertEquals(listOf("a1", "a3"), groups[0].chapters.map { it.id })
        assertEquals(2, groups[0].chapterCount)
        assertEquals("宣言", groups[1].workLabel)
        assertEquals(listOf("a2"), groups[1].chapters.map { it.id })
        assertEquals(1, groups[1].chapterCount)
        assertEquals(WORK_UNKNOWN, groups[2].workLabel)
        assertEquals(listOf("a4", "a5"), groups[2].chapters.map { it.id })
        // 空表返空表，不造空卷头
        assertTrue(groupChaptersByWork(emptyList()).isEmpty())
    }

    /** 卷分组定位：按章节 id 命中所属卷；未命中返 null，不猜卷名。 */
    @Test
    fun groupOfChapter_hitByIdOrNull() {
        val chapters = listOf(
            chapter("a1", 1, "章一", "手稿"),
            chapter("a2", 2, "章二", "宣言"),
        )
        val groups = groupChaptersByWork(chapters)
        assertEquals("手稿", groupOfChapter(chapters[0], groups)?.workLabel)
        assertEquals("宣言", groupOfChapter(chapters[1], groups)?.workLabel)
        assertNull(groupOfChapter(chapter("zz", 9, "缺章", "手稿"), groups))
    }

    /** 真实资产：85 章全部分卷归组，各组章数之和等于总章数，卷名不留空白。 */
    @Test
    fun groupChaptersRealAsset_coversAllChapters() {
        val text = loadRealTimelineText() ?: error("timeline.json 资产应可读")
        val chapters = parseChapters(text)
        val groups = groupChaptersByWork(chapters)
        assertEquals(chapters.size, groups.sumOf { it.chapterCount })
        assertTrue(groups.all { it.workLabel.isNotBlank() })
        assertTrue(groups.all { it.chapters.isNotEmpty() })
    }
}
