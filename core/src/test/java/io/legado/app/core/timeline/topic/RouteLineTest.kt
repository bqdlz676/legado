package io.legado.app.core.timeline.topic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [RouteLine] 行迹折线单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖：坐标全 null 路线断档计数不崩、1848 年行迹段回读、长征节点连段与 null 节点
 * 跳点留痕、专题过滤、年份集合。每条用例标注「改坏哪条规则会让它红」。
 */
class RouteLineTest {

    /** 马克思样本：一段终点坐标 null（1835），一段双侧坐标齐（1848）。 */
    private val marxRoutes = """
        {
          "schemaVersion": 2,
          "topic": "marx",
          "cityRegistry": [{"city":"特里尔","lon":6.6414,"lat":49.7567}],
          "routes": [
            {"id":"route-marx-0","person":"marx","from_city":"特里尔","to_city":"波恩","from_lon":6.6414,"from_lat":49.7567,"to_lon":null,"to_lat":null,"year":1835,"month":10,"reason":"求学","source":"S5j","confidence":"medium"},
            {"id":"route-marx-7","person":"marx","from_city":"布鲁塞尔","to_city":"科隆","from_lon":4.3525,"from_lat":50.8467,"to_lon":6.9528,"to_lat":50.9364,"year":1848,"month":3,"reason":"赴会","source":"S5f","confidence":"low"}
          ]
        }
    """.trimIndent()

    /** 长征样本：三节点，中间节点坐标 null。 */
    private val marchNodes = """
        {
          "schemaVersion": 1,
          "topic": "cpc",
          "nodes": [
            {"id":"lm-001","date":"1934-10-10","place":"瑞金","lon":116.02,"lat":25.88,"event":"出发"},
            {"id":"lm-002","date":"1934-10-17","place":"于都","lon":null,"lat":null,"event":"集结"},
            {"id":"lm-003","date":"1934-10-20","place":"兴安","lon":110.67,"lat":25.58,"event":"湘江"}
          ]
        }
    """.trimIndent()

    /** 装配两份样本。 */
    private fun load(marx: String? = marxRoutes, march: String? = marchNodes) =
        RouteLine.fromTexts(marx, march)

    /** 坐标全 null 路线：两端点缺考记断档，不抛异常，点序列仍在。 */
    @Test
    fun `坐标全null路线 断档计数不崩`() {
        // 红点：null 坐标导致抛异常，或断档计数漏计、断线被画成实线，断言红。
        val line = RouteLine.fromTexts(
            """
            {"routes":[{"id":"r-gap","from_city":"甲","to_city":"乙","from_lon":null,"from_lat":null,"to_lon":null,"to_lat":null,"year":1840}]}
            """.trimIndent(),
            null,
        )
        assertEquals("一段空坐标路线", 1, line.segments.size)
        val segment = line.segments.first()
        assertEquals("该段标记断档", true, segment.hasGap)
        assertEquals("两个端点槽位缺考", 2, line.gapNodeCount)
        assertEquals("节点槽位总数 2", 2, line.nodeCount)
        assertEquals("折线点序列两个点", 2, line.polyline().size)
    }

    /** 1848 行迹段：起讫年均为 1848，可按年回读。 */
    @Test
    fun `一八四八年行迹段 起讫年命中`() {
        // 红点：段年解析错位，或 1848 段取不到，跨源一致性断言红。
        val segments = load().segmentsAtYear(1848)
        assertEquals("命中一段 1848 段", 1, segments.size)
        val segment = segments.first()
        assertEquals(1848, segment.fromYear)
        assertEquals(1848, segment.toYear)
        assertEquals("双侧坐标齐，不断档", false, segment.hasGap)
    }

    /** 长征节点连段：三节点成两段；null 节点跳过连线并计入断档。 */
    @Test
    fun `长征节点 相邻成段 null节点跳点留痕`() {
        val line = load()
        val march = line.segmentsOf("cpc")
        assertEquals("三节点两段", 2, march.size)
        // nodeCount 含马克思两段四个槽位 + 长征三节点；gap 含马克思缺考端点 + 长征 null 节点。
        assertEquals("节点总数 7", 7, line.nodeCount)
        assertEquals("两个断档节点", 2, line.gapNodeCount)
        assertEquals("首段起年 1934", 1934, march.first().fromYear)
        assertEquals("次段止年 1934", 1934, march.last().toYear)
        assertTrue("含 null 节点的段标记断档", march.any { it.hasGap })
    }

    /** 专题过滤：marx 两段、cpc 两段互不串线。 */
    @Test
    fun `专题过滤 两侧互不串线`() {
        val line = load()
        assertEquals(2, line.segmentsOf("marx").size)
        assertEquals(2, line.segmentsOf("cpc").size)
        assertEquals(0, line.segmentsOf("unknown").size)
    }

    /** 年份集合：两侧已落年份去重升序。 */
    @Test
    fun `年份集合 去重升序`() {
        val years = load().segmentYears()
        assertEquals(setOf(1835, 1848, 1934), years)
    }

    /** 登记册兜底：内联坐标缺考时回 cityRegistry 同名城；登记册仍缺考才记断档。 */
    @Test
    fun `登记册兜底 内联缺考回查城市坐标`() {
        // 红点：端点坐标只认内联、不回登记册，或兜底后仍误记双端断档，断言红。
        val line = RouteLine.fromTexts(
            """
            {
              "cityRegistry": [
                {"city":"特里尔","lon":6.6414,"lat":49.7567},
                {"city":"波恩","lon":null,"lat":null}
              ],
              "routes": [
                {"id":"r-reg","from_city":"特里尔","to_city":"波恩","from_lon":null,"from_lat":null,"to_lon":null,"to_lat":null,"year":1835}
              ]
            }
            """.trimIndent(),
            null,
        )
        val segment = line.segments.first()
        val startLon = segment.points.first().lon
        assertNotNull("起点坐标由登记册补回", startLon)
        assertEquals("起点坐标由登记册补回", 6.6414, startLon!!, 0.0001)
        assertEquals("终点登记册缺考仍记断档", true, segment.hasGap)
        assertEquals("仅终点一个缺考槽位", 1, line.gapNodeCount)
    }

    /** 缺件降级：两份文本缺失返空线，不崩。 */
    @Test
    fun `缺件降级 空线不崩`() {
        val line = RouteLine.fromTexts(null, null)
        assertEquals(0, line.segments.size)
        assertEquals(0, line.polyline().size)
        assertEquals(0, line.gapNodeCount)
    }
}
