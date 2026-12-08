package io.legado.app.core.timeline.topic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TopicTimelineLoader] 装载归一单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖：空 topic 降级、只有 world 锚点、缺字段一律 null 不填默认值、坏行丢弃留痕、
 * 党史侧 detail / 坐标兜底与类别归一。每条用例标注「改坏哪条解析规则会让它红」。
 */
class TopicTimelineLoaderTest {

    /** 马克思样本：event / world / 章节各一条，world 坐标与月日缺考。 */
    private val marxSample = """
        {
          "schemaVersion": 2,
          "topic": "marx",
          "entries": [
            {"id":"marx-1818-ev0","person":"marx","year":1818,"date":"1818-05-05","month":5,"city":"特里尔","lon":6.6414,"lat":49.7567,"title":"生于特里尔","detail":"生于特里尔。","kind":"event","source":"S1","confidence":"high"},
            {"id":"world-1821-拿破仑","person":"world","year":1821,"date":null,"month":null,"city":null,"lon":null,"lat":null,"title":"拿破仑去世","detail":"病逝圣赫勒拿。","kind":"world","source":"S6","confidence":"low"},
            {"id":"marx-1848-sec","person":"marx","year":1848,"city":"布鲁塞尔","lon":4.3525,"lat":50.8467,"title":"宣言前言","detail":"前言。","kind":"章节","source":"S2a","confidence":"low"}
          ]
        }
    """.trimIndent()

    /** 党史样本：detail 缺考回落 summary；坐标带 lng 兜底。 */
    private val cpcSample = """
        {
          "schemaVersion": 1,
          "topic": "cpc",
          "events": [
            {"id":"ev-001","title":"中共一大召开","year":1921,"month":7,"day":23,"place":"上海","lat":31.23,"lng":121.47,"summary":"一大召开。","source":"党史","confidence":"high","date":"1921-07-23","lon":121.47,"kind":"会议","area_ref":null}
          ]
        }
    """.trimIndent()

    /** 装配两份样本。 */
    private fun load(marx: String? = marxSample, cpc: String? = cpcSample) =
        TopicTimelineLoader.fromTexts(marx, cpc)

    /** 空 topic：两份文本缺失按空表降级，不崩、不造占位条目。 */
    @Test
    fun `空topic 两份缺失 空表降级不崩`() {
        // 红点：缺件时抛异常或补默认条目，用例红。
        val loader = TopicTimelineLoader.fromTexts(null, null)
        assertEquals("空表条目为空", 0, loader.entries.size)
        assertEquals("马克思坏行 0", 0, loader.skipped["marx"])
        assertEquals("党史坏行 0", 0, loader.skipped["cpc"])
    }

    /** 只有 world 锚点：类别归一为 WORLD，缺考字段保持 null。 */
    @Test
    fun `只有world锚点 类别归一 缺考字段为null`() {
        // 红点：world 被误判成 EVENT，或缺考坐标被补 0 / 空串，断言红。
        val loader = load(marx = """
            {
              "schemaVersion": 2,
              "topic": "marx",
              "entries": [
                {"id":"world-1821-拿破仑","person":"world","year":1821,"title":"拿破仑去世","kind":"world"}
              ]
            }
        """.trimIndent(), cpc = null)
        assertEquals("仅一条 world 锚点", 1, loader.entries.size)
        val entry = loader.entries.first()
        assertEquals(TimelineKind.WORLD, entry.kind)
        assertNull("月缺考为 null", entry.month)
        assertNull("日缺考为 null", entry.day)
        assertNull("地点缺考为 null", entry.place)
        assertNull("经度缺考为 null", entry.lon)
        assertNull("纬度缺考为 null", entry.lat)
        assertNull("出处缺考为 null", entry.source)
    }

    /** 缺字段不填默认值：null 槽位原样透传，不补空串 / 零年。 */
    @Test
    fun `缺字段 一律null 不补默认值`() {
        val loader = load()
        val world = loader.entries.first { it.id == "world-1821-拿破仑" }
        assertNull("world 月份 null", world.month)
        assertNull("world 日期 null", world.day)
        assertNull("world 经度 null", world.lon)
        assertNull("world 纬度 null", world.lat)
        assertTrue("标题非空锚点保留", world.title.isNotEmpty())
    }

    /** 坏行：缺 id 或标题的记录丢弃并计坏行，不进条目表。 */
    @Test
    fun `坏行 丢弃留痕 不进条目表`() {
        // 红点：坏行被塞进条目表，或坏行计数漏计，断言红。
        val loader = load(marx = """
            {
              "schemaVersion": 2,
              "topic": "marx",
              "entries": [
                {"year":1818,"title":"缺 id 的记录","kind":"event"},
                {"id":"marx-ok","year":1848,"title":"合法条目","kind":"work"}
              ]
            }
        """.trimIndent(), cpc = null)
        assertEquals("合法条目入册", 1, loader.entries.size)
        assertEquals("一条坏行留痕", 1, loader.skipped["marx"])
    }

    /** 党史归一：类别恒为 EVENT；detail 缺考回落 summary；经度回落 lng。 */
    @Test
    fun `党史条目 类别EVENT detail回落summary 经度回落lng`() {
        // 红点：党史 kind 被原样保留成自由文案，或 detail / 经度兜底丢失，断言红。
        val loader = load()
        val cpc = loader.entries.first { it.topic == "cpc" }
        assertEquals(TimelineKind.EVENT, cpc.kind)
        assertEquals("detail 缺考回落 summary", "一大召开。", cpc.detail)
        val cpcLon = cpc.lon
        val cpcLat = cpc.lat
        assertNotNull("经度回落 lng", cpcLon)
        assertNotNull("纬度保留", cpcLat)
        assertEquals("经度回落 lng", 121.47, cpcLon!!, 0.0001)
        assertEquals("纬度保留", 31.23, cpcLat!!, 0.0001)
        assertEquals("日字段保留", 23, cpc.day)
    }

    /** 两侧条目合并顺序：马克思在前，党史在后。 */
    @Test
    fun `两侧合并 马克思在前党史在后`() {
        val loader = load()
        assertEquals("合计四条", 4, loader.entries.size)
        assertTrue(loader.entries.take(3).all { it.topic == "marx" })
        assertTrue(loader.entries.drop(3).all { it.topic == "cpc" })
    }
}
