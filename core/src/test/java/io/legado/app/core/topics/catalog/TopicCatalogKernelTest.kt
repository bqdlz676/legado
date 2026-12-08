package io.legado.app.core.topics.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 专题数据内核单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 断言回源生产件口径：极小 JSON 对象 / 数组 / 嵌套读取；尾逗号与 BOM 容错；畸形返
 * Malformed 不抛；坏件只降级该专题；缺年份排末尾标 noYear；缺坐标标 noGeo 不丢；
 * 时间线按年升序；统计与输入一致。每条用例标注「改坏哪条规则会红」。
 */
class TopicCatalogKernelTest {

    /** 内存假源：按相对路径给文本；未登记路径返 null，模拟缺件。 */
    private class FakeSource(
        private val blobs: Map<String, String?>,
        private val dirs: List<String>,
    ) : TopicSource {
        override fun readText(relPath: String): String? = blobs[relPath]
        override fun listTopicDirs(): List<String> = dirs
    }

    private fun goodManifest(): String = """
        {
          "schemaVersion": 1,
          "topic": "demo",
          "title": "演示专题",
          "counts": {"nodes": 3, "unresolved": 2},
          "files": [
            {"path": "app/src/main/assets/topics/demo/events.json", "rows": 3, "bytes": 120, "sha256": "abc"},
            {"path": "app/src/main/assets/topics/demo/demo_unresolved.tsv", "rows": 2, "bytes": 10, "sha256": null}
          ]
        }
    """.trimIndent()

    // ① 极小 JSON：对象 / 数组 / 嵌套 / 字符串 / 数字 / 布尔 / null 全读出。
    @Test
    fun jsonReadsObjectArrayNested() {
        val text = """
            {"obj": {"nested": [1, 2.5, true, null, "甲"]}, "arr": ["x", -3]}
        """.trimIndent()
        when (val outcome = TopicJson.parse(text)) {
            is JsonOutcome.Malformed -> fail("不应畸形：${outcome.reason}")
            is JsonOutcome.Ok -> {
                val root = TopicJson.obj(outcome.value)
                val nested = TopicJson.arr(TopicJson.obj(root["obj"])["nested"])
                assertEquals(1.0, requireNotNull(TopicJson.num(nested[0])) { "不应为空" }, 0.0)
                assertEquals(2.5, requireNotNull(TopicJson.num(nested[1])) { "不应为空" }, 0.0)
                assertEquals(true, TopicJson.bool(nested[2]))
                assertNull(nested[3])
                assertEquals("甲", TopicJson.str(nested[4]))
                assertEquals("x", TopicJson.str(TopicJson.arr(root["arr"])[0]))
            }
        }
    }

    // ② 尾逗号与 BOM 容错：对象 / 数组尾逗号放过，开头 BOM 剥除，杂散控制字符跳过。
    @Test
    fun jsonToleratesTrailingCommaAndBom() {
        val text = "\uFEFF{\"a\": [1, 2, ], \"b\": {\"c\": \"中\", }, }\u0000"
        when (val outcome = TopicJson.parse(text)) {
            is JsonOutcome.Malformed -> fail("容错件不应畸形：${outcome.reason}")
            is JsonOutcome.Ok -> {
                val root = TopicJson.obj(outcome.value)
                assertEquals(2, TopicJson.arr(root["a"]).size)
                assertEquals("中", TopicJson.str(TopicJson.obj(root["b"])["c"]))
            }
        }
    }

    // ③ 畸形 JSON 返 Malformed（带偏移与原因），不抛异常穿透。
    @Test
    fun jsonMalformedReturnsErrorNotThrow() {
        val badInputs = listOf(
            "{\"a\": ",                 // 意外结束
            "[1, 2",                    // 数组未闭合
            "{\"k\": \"未闭合}",         // 字符串未闭合
            "{\"k\": \\x}",              // 未知转义
            "{\"k\": tru}",              // 字面量拼写不符
            "{\"a\": 1} 残留",          // 尾部残留
        )
        for (bad in badInputs) {
            var threw = false
            val outcome = try {
                TopicJson.parse(bad)
            } catch (t: Throwable) {
                threw = true
                null
            }
            assertFalse("畸形件不得抛穿透：$bad", threw)
            requireNotNull(outcome) { "不应为空" }
            assertTrue("应判畸形：$bad", outcome is JsonOutcome.Malformed)
            assertTrue((outcome as JsonOutcome.Malformed).reason.isNotEmpty())
        }
    }

    // ④ 坏件只降级该专题：兄弟专题清单照常入表，互不牵连。
    @Test
    fun catalogDegradesOnlyBadTopic() {
        val blobs = mapOf(
            "demo/topic_demo_manifest.json" to goodManifest(),
            "broken/topic_broken_manifest.json" to "{\"topic\": ",
        )
        val catalog = TopicCatalog.load(FakeSource(blobs, listOf("demo", "broken")))
        assertEquals(2, catalog.size())

        val good = requireNotNull(catalog.topic("demo")) { "不应为空" }
        assertFalse(good.degraded)
        val goodManifest = requireNotNull(good.manifest) { "不应为空" }
        assertEquals("演示专题", goodManifest.title)
        assertEquals(3, goodManifest.declaredNodes)
        assertEquals(2, goodManifest.unresolvedCount)
        assertTrue(goodManifest.hasUnresolved)

        val bad = requireNotNull(catalog.topic("broken")) { "不应为空" }
        assertTrue(bad.degraded)
        val badReason = requireNotNull(bad.reason) { "不应为空" }
        assertTrue(badReason.startsWith("清单 JSON 畸形"))
        // 降级清单不污染正常专题统计
        assertEquals(1, catalog.degraded().size)
    }

    // ⑤ 缺年份节点排末尾并标 noYear；有年份节点在前，缺考节点一条不丢。
    @Test
    fun timelineMissingYearGoesLastAndFlagged() {
        val text = """
            {"entries": [
              {"id": "a", "title": "甲", "year": 1921, "place": "上海", "lon": 121.47, "lat": 31.23},
              {"id": "b", "title": "乙", "year": 1818, "city": "特里尔", "lon": 6.64, "lat": 49.75},
              {"id": "c", "title": "丙", "year": null},
              {"id": "d", "title": "丁", "year": 1900}
            ]}
        """.trimIndent()
        when (val result = TopicTimeline.load(text)) {
            is TimelineResult.Malformed -> fail("时间线不应畸形：${result.reason}")
            is TimelineResult.Ok -> {
                assertEquals(4, result.nodes.size)
                val yearless = result.nodes.filter { it.noYear }
                assertEquals(1, yearless.size)
                assertEquals("丙", yearless.first().title)
                // 缺年份节点必须在末尾
                assertEquals("丙", result.nodes.last().title)
                assertFalse(result.nodes.first().noYear)
            }
        }
    }

    // ⑥ 缺坐标站点标 noGeo 且不丢；有坐标站点照常标记。
    @Test
    fun routeMissingGeoFlaggedButKept() {
        val text = """
            {"routes": [
              {"id": "r1", "from_city": "特里尔", "to_city": "波恩",
               "from_lon": 6.64, "from_lat": 49.75, "to_lon": null, "to_lat": null},
              {"id": "r2", "from_city": "巴黎", "to_city": "伦敦",
               "from_lon": 2.35, "from_lat": 48.86, "to_lon": -0.12, "to_lat": 51.50}
            ]}
        """.trimIndent()
        when (val result = TopicRoute.load(text)) {
            is RouteResult.Malformed -> fail("路线不应畸形：${result.reason}")
            is RouteResult.Ok -> {
                assertEquals(4, result.stations.size)
                val flagged = result.stations.filter { it.noGeo }
                assertEquals(1, flagged.size)
                assertEquals("波恩", flagged.first().name)
                // 站点全量保留：顺序号 0..3 连续
                assertEquals(listOf(0, 1, 2, 3), result.stations.map { it.order })
                assertFalse(result.stations.first().noGeo)
            }
        }
    }

    // ⑦ 时间线有序：有年份节点按年份升序，缺年份节点整体在末尾且保原相对顺序。
    @Test
    fun timelineSortedByYearAscending() {
        val text = """
            {"events": [
              {"id": "a", "title": "甲", "year": 1921},
              {"id": "b", "title": "乙", "year": 1818},
              {"id": "c", "title": "丙"},
              {"id": "d", "title": "丁", "year": 1900},
              {"id": "e", "title": "戊"}
            ]}
        """.trimIndent()
        when (val result = TopicTimeline.load(text)) {
            is TimelineResult.Malformed -> fail("时间线不应畸形：${result.reason}")
            is TimelineResult.Ok -> {
                val timed = result.nodes.filter { !it.noYear }.map { it.year }
                assertEquals(listOf(1818, 1900, 1921), timed)
                assertEquals(2, result.nodes.count { it.noYear })
                assertEquals("丙", result.nodes[3].title)
                assertEquals("戊", result.nodes[4].title)
            }
        }
    }

    // ⑧ 统计与输入一致：节点数 / 有时间节点 / 有坐标点 / 未解条数逐项对账。
    @Test
    fun statsMatchInput() {
        val manifest = TopicManifestResolver.from(
            TopicJson.obj(
                (TopicJson.parse(goodManifest()) as JsonOutcome.Ok).value,
            ),
        )
        val timeline = listOf(
            TimelineNode("a", "甲", 1921, 7, 23, "上海", 121.47, 31.23, "会议", noYear = false),
            TimelineNode("b", "乙", 1818, 5, 5, "特里尔", 6.64, 49.75, "event", noYear = false),
            TimelineNode("c", "丙", null, null, null, null, null, null, null, noYear = true),
        )
        val routes = listOf(
            RouteStation(0, "r1", "特里尔", 6.64, 49.75, noGeo = false),
            RouteStation(1, "r1", "波恩", null, null, noGeo = true),
            RouteStation(2, "r2", "巴黎", 2.35, 48.86, noGeo = false),
        )
        val stats = TopicStatsResolver.compute(manifest, timeline, routes)
        assertEquals(3, stats.nodeCount)
        assertEquals(2, stats.timedNodeCount)
        // 时间线带坐标 2 + 路线带坐标 2 = 4
        assertEquals(4, stats.geocodedPointCount)
        assertEquals(2, stats.unresolvedCount)
    }

    // ⑨ 长征节点数组直读：站点名 / 顺序号 / 坐标口径正确。
    @Test
    fun routeLongMarchNodesReadInOrder() {
        val text = """
            {"nodes": [
              {"id": "lm-1", "place": "瑞金", "lon": 116.02, "lat": 25.88},
              {"id": "lm-2", "place": "于都", "lon": 115.39, "lat": 25.96}
            ]}
        """.trimIndent()
        when (val result = TopicRoute.load(text)) {
            is RouteResult.Malformed -> fail("长征节点不应畸形：${result.reason}")
            is RouteResult.Ok -> {
                assertEquals(2, result.stations.size)
                assertEquals("瑞金", result.stations[0].name)
                assertEquals("于都", result.stations[1].name)
                assertEquals(0, result.stations[0].order)
                assertEquals(1, result.stations[1].order)
            }
        }
    }

    // ⑩ 清单缺件目录：读不出文本的专题降级为「清单缺件」，其余照常。
    @Test
    fun catalogMissingManifestDegradesEntry() {
        val blobs = mapOf("demo/topic_demo_manifest.json" to goodManifest())
        val catalog = TopicCatalog.load(FakeSource(blobs, listOf("demo", "ghost")))
        assertEquals(2, catalog.size())
        val ghost = requireNotNull(catalog.topic("ghost")) { "不应为空" }
        assertTrue(ghost.degraded)
        val ghostReason = requireNotNull(ghost.reason) { "不应为空" }
        assertTrue(ghostReason.startsWith("清单缺件"))
        requireNotNull(catalog.topic("demo")) { "不应为空" }
    }

    private fun fail(message: String): Nothing = throw AssertionError(message)
}
