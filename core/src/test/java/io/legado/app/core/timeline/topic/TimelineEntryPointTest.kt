package io.legado.app.core.timeline.topic

import io.legado.app.core.data.parse.ParseTestAssets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TimelineEntryPoint] 门面接线自证与跨源一致性单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖：门面转发窗口 / 行迹 / 人物三件、1848 年时间轴条目与行迹段同源同值断言、
 * 真实资产集成测（缺包跳过不 fail）。每条用例标注「改坏哪条接线规则会让它红」。
 */
class TimelineEntryPointTest {

    /** 马克思时间轴样本：含 1848 章节条目。 */
    private val marxTimeline = """
        {
          "schemaVersion": 2,
          "topic": "marx",
          "entries": [
            {"id":"marx-1818-ev0","year":1818,"month":5,"city":"特里尔","lon":6.6414,"lat":49.7567,"title":"生于特里尔","detail":"生于特里尔。","kind":"event","source":"S1","confidence":"high"},
            {"id":"marx-1848-ev0","year":1848,"city":"布鲁塞尔","lon":4.3525,"lat":50.8467,"title":"宣言在伦敦出版","detail":"宣言出版。","kind":"event","source":"S1","confidence":"high"},
            {"id":"marx-1848-sec","year":1848,"city":"布鲁塞尔","lon":4.3525,"lat":50.8467,"title":"宣言前言","detail":"前言。","kind":"章节","source":"S2a","confidence":"low"}
          ]
        }
    """.trimIndent()

    /** 党史事件样本。 */
    private val cpcEvents = """
        {
          "schemaVersion": 1,
          "topic": "cpc",
          "events": [
            {"id":"ev-001","title":"中共一大召开","year":1921,"month":7,"day":23,"place":"上海","lat":31.23,"lng":121.47,"summary":"一大召开。","source":"党史","confidence":"high","lon":121.47,"kind":"会议"}
          ]
        }
    """.trimIndent()

    /** 马克思路线样本：1848 布鲁塞尔 → 科隆段。 */
    private val marxRoutes = """
        {
          "schemaVersion": 2,
          "topic": "marx",
          "routes": [
            {"id":"route-marx-7","from_city":"布鲁塞尔","to_city":"科隆","from_lon":4.3525,"from_lat":50.8467,"to_lon":6.9528,"to_lat":50.9364,"year":1848,"month":3,"reason":"赴会","source":"S5f","confidence":"low"}
          ]
        }
    """.trimIndent()

    /** 长征节点样本。 */
    private val marchNodes = """
        {
          "schemaVersion": 1,
          "topic": "cpc",
          "nodes": [
            {"id":"lm-001","date":"1934-10-10","place":"瑞金","lon":116.02,"lat":25.88,"event":"出发"},
            {"id":"lm-002","date":"1934-10-17","place":"于都","lon":115.39,"lat":25.96,"event":"集结"}
          ]
        }
    """.trimIndent()

    /** 人物出场样本。 */
    private val personEvents = """
        {
          "schema": 1,
          "books": [
            {"book":"罗贯中·三国演义","chapters":120,"people":1,"events":[
              {"book":"罗贯中·三国演义","chapter":1,"personId":"l1-0201","surface":"刘备","aliasOf":null,"source":"第1回","hits":1}
            ]}
          ]
        }
    """.trimIndent()

    /** 装配门面：五份文本一次注入。 */
    private fun load() = TimelineEntryPoint.fromTexts(
        marxTimeline, cpcEvents, marxRoutes, marchNodes, personEvents,
    )

    /** 门面转发：窗口 / 行迹 / 人物三件句柄可取，转发查询不丢条目。 */
    @Test
    fun `门面装配 三件句柄可取转发查询`() {
        // 红点：门面未持有三件引用（死链路），或转发丢条目，断言红。
        val point = load()
        assertEquals("窗口句柄可取", 4, point.window().entryCount())
        assertEquals("行迹句柄可取", 2, point.routeLine().segments.size)
        assertEquals("人物句柄可取", 1, point.presence().bookKeys.size)
        assertEquals("刘备首末回 1", 1, point.presenceOf("刘备", "三国演义")?.firstChapter)
        assertEquals("第 1 回人物清单", listOf("刘备"), point.personsIn("罗贯中·三国演义", 1))
    }

    /**
     * 跨源一致性硬线：1848 年时间轴条目与该年行迹段同源同值。
     * 两侧年份字段取自同一批注入文本；条目年 == 段起讫年 == 1848，且两侧非空。
     */
    @Test
    fun `一八四八年 时间轴条目与行迹段同源同值`() {
        // 红点：条目年与段年各算一套、出现 1848 只在一侧命中，一致性断言红。
        val point = load()
        val entries = point.entriesAt(1848)
        val segments = point.segmentsAtYear(1848)
        assertTrue("1848 时间轴条目非空", entries.isNotEmpty())
        assertTrue("1848 行迹段非空", segments.isNotEmpty())
        assertTrue("条目年份同源 1848", entries.all { it.year == 1848 })
        assertTrue("段起年同源 1848", segments.all { it.fromYear == 1848 })
        assertTrue("段止年同源 1848", segments.all { it.toYear == 1848 })
    }

    /** 区间转发：1800–1900 收到 1848 条目，排除 1921 党史条目。 */
    @Test
    fun `区间转发 跨世纪收条目排外`() {
        val point = load()
        val inRange = point.entriesBetween(1800, 1900)
        assertTrue(inRange.any { it.year == 1848 })
        assertTrue(inRange.none { it.year == 1921 })
    }

    /** 集成测：真实资产注入；任一文件未随包则跳过，不 fail。 */
    @Test
    fun `集成测 真实资产 一八四八两侧对账`() {
        val marxTimeline = ParseTestAssets.readText("topics/marx/timeline.json")
        val cpcEvents = ParseTestAssets.readText("topics/cpc/events.json")
        val marxRoutes = ParseTestAssets.readText("topics/marx/routes.json")
        val marchNodes = ParseTestAssets.readText("topics/cpc/long_march.json")
        // 人物出场资产已迁移到 people/events/ 分片目录（_index.json + 分片），旧单文件
        // people/person_events.json 已退役删除；本集成测只对账「时间轴 ↔ 行迹」两侧，
        // 人物侧由 PersonPresence / EventsQueryLoader 专测覆盖，此处按空表注入不参与对账。
        val allPresent = marxTimeline != null && cpcEvents != null &&
            marxRoutes != null && marchNodes != null
        if (allPresent) {
            val point = TimelineEntryPoint.fromTexts(marxTimeline, cpcEvents, marxRoutes, marchNodes, null)
            val entries = point.entriesAt(1848)
            val segments = point.segmentsAtYear(1848)
            assertTrue("真实马克思时间轴 1848 有条目", entries.isNotEmpty())
            assertTrue("真实马克思路线 1848 有段", segments.isNotEmpty())
            assertTrue("集成条目年份同源", entries.all { it.year == 1848 })
            assertTrue("集成段年同源", segments.all { it.fromYear == 1848 && it.toYear == 1848 })
        } else {
            // 缺件降级口径：任一资产文本缺失，对应件按空表装配，门面不返 null、不抛异常
            // （TimelineEntryPoint.kt:11-12,62-75）；空表查询落空表。
            val fallback = TimelineEntryPoint.fromTexts(null, null, null, null, null)
            assertTrue("缺件降级 时间轴落空表", fallback.entriesAt(1848).isEmpty())
            assertTrue("缺件降级 行迹落空表", fallback.segmentsAtYear(1848).isEmpty())
        }
    }
}
