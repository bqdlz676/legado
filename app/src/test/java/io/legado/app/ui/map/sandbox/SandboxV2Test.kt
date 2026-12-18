package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 名著沙盘 v2 纯 JVM 单测：读取器 / 识别链 / 降级与空态 / 地形补丁。
 *
 * 为什么内联 JSON 而不读 assets：JVM 单测没有 Android 资源加载器，读 assets 只能进 androidTest；
 * 读取器的契约就是「吃一段字符串」，内联 fixture 正好测契约本身。四份真实文件的语法与引用完整性
 * 由 `data_scripts/check-sandbox-skeleton.py` 把关（那是数据面的检查，不是代码面的）。
 *
 * 规格出处：
 * - 读取器兜底五条 → `docs/规格-名著沙盘v2-骨架schema.md` §五
 * - 识别链 L1–L4 → `docs/规格-名著沙盘空间-v2.md` §六
 * - 降级五档与空态文案 → 同文件 §三、§五
 * - 垂直换算 0.0857 → `SyntheticTerrainElevation.DEFAULT_METERS_TO_WORLD`
 */
class SandboxV2Test {

    private fun json(places: String, persons: String = "[]", events: String = "[]"): String = """
        {
          "schemaVersion": 1,
          "bookKey": "honglou",
          "bookTitle": "红楼梦",
          "identity": { "synthetic": true },
          "places": $places,
          "persons": $persons,
          "events": $events
        }
    """.trimIndent()

    private fun onePlace(
        id: String = "p1",
        type: String = "garden",
        parent: String? = null,
        geometry: String? = null,
    ): String {
        val p = if (parent == null) "null" else "\"$parent\""
        val g = if (geometry == null) "" else ", \"geometry\": $geometry"
        return """[{ "id": "$id", "name": "某处", "type": "$type", "x": 1.0, "y": 2.0, "parentId": $p$g }]"""
    }

    /** 装载成功即断言非空并返回非空引用，避免后续每条都写 `!!`。 */
    private fun loadOk(text: String): LiteratureScene {
        val s = SandboxSkeleton.load(text, "honglou")
        assertNotNull(s)
        return s!!
    }

    // ── 读取器：顶层判据 ──

    @Test
    fun `缺 schemaVersion 返回 null 不抛`() {
        assertNull(SandboxSkeleton.load("""{"bookKey":"honglou","places":[]}""", "honglou"))
    }

    @Test
    fun `bookKey 与文件名不符返回 null`() {
        assertNull(SandboxSkeleton.load(json("[]"), "sanguo"))
    }

    @Test
    fun `坏 JSON 返回 null 不抛`() {
        assertNull(SandboxSkeleton.load("{不是 json", "honglou"))
    }

    @Test
    fun `空文件不抛`() {
        assertNull(SandboxSkeleton.load("", "honglou"))
    }

    @Test
    fun `正常装载给出计数且可用`() {
        val s = loadOk(json(onePlace()))
        assertEquals(1, s.places.size)
        assertEquals("garden", s.places[0].type)
        assertTrue(s.usable)
        assertEquals(0, s.report.dropped)
        assertEquals(0, s.report.danglingRefs)
        assertEquals(0, s.report.unknownTypes)
    }

    // ── 读取器：单条兜底 ──

    @Test
    fun `type 不在白名单落 other 并计数`() {
        val s = loadOk(json(onePlace(type = "spaceship")))
        assertEquals("other", s.places[0].type)
        assertEquals(1, s.report.unknownTypes)
    }

    @Test
    fun `parentId 悬空置空并计数，本点保留`() {
        val s = loadOk(json(onePlace(parent = "ghost")))
        assertEquals(1, s.places.size)
        assertNull(s.places[0].parentId)
        assertEquals(1, s.report.danglingRefs)
    }

    @Test
    fun `缺 name 的单条被丢弃并计数`() {
        val s = loadOk(json("""[{ "id": "p1", "type": "garden" }]"""))
        assertEquals(0, s.places.size)
        assertEquals(1, s.report.dropped)
        assertFalse(s.usable)
    }

    @Test
    fun `persons 与 events 整表缺失按空表处理`() {
        val noTables = """
            {"schemaVersion":1,"bookKey":"honglou","bookTitle":"红楼梦",
             "places":[{"id":"p1","name":"某处","type":"garden","x":0,"y":0}]}
        """.trimIndent()
        val s = loadOk(noTables)
        assertEquals(1, s.places.size)
        assertEquals(0, s.persons.size)
        assertEquals(0, s.events.size)
    }

    @Test
    fun `identity 缺失按示意处理`() {
        val noIdentity = """
            {"schemaVersion":1,"bookKey":"honglou","places":[{"id":"p1","name":"某处","type":"garden","x":0,"y":0}]}
        """.trimIndent()
        assertTrue(loadOk(noIdentity).report.synthetic)
    }

    @Test
    fun `geometry kind 非法整体按 null`() {
        val s = loadOk(json(onePlace(geometry = """{"kind":"circle","pts":[[0,0],[1,1]]}""")))
        assertNull(s.places[0].geometry)
    }

    @Test
    fun `geometry 点数不足按 null`() {
        val s = loadOk(json(onePlace(geometry = """{"kind":"polygon","pts":[[0,0]]}""")))
        assertNull(s.places[0].geometry)
    }

    @Test
    fun `geometry 合法被解析`() {
        val s = loadOk(json(onePlace(geometry = """{"kind":"polygon","pts":[[0,0],[1,0],[1,1]]}""")))
        val g = s.places[0].geometry
        assertNotNull(g)
        assertEquals("polygon", g!!.kind)
        assertEquals(3, g.points.size)
    }

    @Test
    fun `事件引用不存在的地点被剔除并计数`() {
        val events = """[{ "id": "e1", "name": "某事", "placeIds": ["p1", "nowhere"],
            "personIds": [], "order": 1 }]"""
        val s = loadOk(json(onePlace(), events = events))
        assertEquals(listOf("p1"), s.events[0].placeIds)
        assertEquals(1, s.report.danglingRefs)
    }

    // ── 识别链 L1–L4 ──

    @Test
    fun `L1 别名全等命中`() {
        assertEquals("honglou", SandboxBookIdentity.identify(BookIdentityInput("红楼梦")))
        assertEquals("honglou", SandboxBookIdentity.identify(BookIdentityInput("《石头记》")))
        assertEquals("sanguo", SandboxBookIdentity.identify(BookIdentityInput("三国志通俗演义")))
    }

    @Test
    fun `排除词挡住研究著作与同名史书`() {
        assertNull(SandboxBookIdentity.identify(BookIdentityInput("红楼梦研究")))
        assertNull(SandboxBookIdentity.identify(BookIdentityInput("三国志")))
        assertNull(SandboxBookIdentity.identify(BookIdentityInput("水浒后传")))
    }

    @Test
    fun `L2 核心词加作者双证`() {
        assertEquals(
            "honglou",
            SandboxBookIdentity.identify(BookIdentityInput("红楼残梦", author = "曹雪芹")),
        )
        // 只有核心词、没有作者，不下结论
        assertNull(SandboxBookIdentity.identify(BookIdentityInput("红楼残梦")))
    }

    @Test
    fun `L3 简介专名双证`() {
        assertEquals(
            "honglou",
            SandboxBookIdentity.identify(
                BookIdentityInput("某旧抄", description = "大观园 贾宝玉 林黛玉"),
            ),
        )
    }

    @Test
    fun `L4 手动覆盖优先于排除词`() {
        assertEquals(
            "sanguo",
            SandboxBookIdentity.identify(BookIdentityInput("三国志", manualKey = "sanguo")),
        )
    }

    @Test
    fun `识别不出返回 null 不猜`() {
        assertNull(SandboxBookIdentity.identify(BookIdentityInput("一本无关的书")))
        assertNull(SandboxBookIdentity.identify(BookIdentityInput("")))
    }

    // ── 降级与空态 ──

    @Test
    fun `帧耗时未超阈值不降级`() {
        assertNull(SandboxFallback.stepFor(frameMs = 12f, consecutiveOver = 5))
    }

    @Test
    fun `超 16ms 连续 3 帧落第 1 档`() {
        val step = SandboxFallback.stepFor(frameMs = 17f, consecutiveOver = 3)
        assertNotNull(step)
        assertEquals(1, step!!.order)
    }

    @Test
    fun `超 30ms 落第 5 档并切平面图`() {
        val step = SandboxFallback.stepFor(frameMs = 31f, consecutiveOver = 3)
        assertNotNull(step)
        assertEquals(5, step!!.order)
    }

    @Test
    fun `连续帧数不够不降级`() {
        assertNull(SandboxFallback.stepFor(frameMs = 31f, consecutiveOver = 1))
    }

    @Test
    fun `内存超线直接落第 5 档`() {
        val step = SandboxFallback.stepFor(frameMs = 8f, consecutiveOver = 0, memoryMb = 130)
        assertNotNull(step)
        assertEquals(5, step!!.order)
    }

    @Test
    fun `空态三文案逐字`() {
        assertEquals(
            "沙盘数据未安装，此为示意底图",
            SandboxFallback.emptyText(SandboxEmptyReason.ASSET_MISSING),
        )
        assertEquals(
            "沙盘数据未安装，此为示意底图 · 暂无地点数据",
            SandboxFallback.emptyText(SandboxEmptyReason.PLACES_EMPTY),
        )
        assertEquals(
            "数据不完整，已显示可识别部分",
            SandboxFallback.emptyText(SandboxEmptyReason.FIELDS_DROPPED),
        )
    }

    @Test
    fun `空态判定按装载结果分流`() {
        assertEquals(SandboxEmptyReason.ASSET_MISSING, SandboxFallback.emptyReasonOf(null, 0))
        assertEquals(
            SandboxEmptyReason.PLACES_EMPTY,
            SandboxFallback.emptyReasonOf(loadOk(json("[]")), 0),
        )
        val ok = loadOk(json(onePlace()))
        assertEquals(SandboxEmptyReason.FIELDS_DROPPED, SandboxFallback.emptyReasonOf(ok, 2))
        assertNull(SandboxFallback.emptyReasonOf(ok, 0))
    }

    // ── 地形补丁 ──

    @Test
    fun `无补丁时高度恒为 0 不抛`() {
        assertEquals(0.0, SyntheticTerrainElevation.flat().heightAt(0.5, 0.5), 1e-9)
    }

    @Test
    fun `灰度 255 落在量程上限乘垂直换算`() {
        // 2×2 全 255：采样点应等于 maxM * metersToWorld = 120 * 0.0857
        val buf = FloatArray(4) { 255f }
        val elev = SyntheticTerrainElevation(buf, 2, 2, 0.0, 1.0, 0.0, 1.0)
        assertEquals(120.0 * 0.0857, elev.heightAt(0.5, 0.5), 1e-6)
    }

    @Test
    fun `出界采样返回 0 不 clamp`() {
        val buf = FloatArray(4) { 255f }
        val elev = SyntheticTerrainElevation(buf, 2, 2, 0.0, 1.0, 0.0, 1.0)
        assertEquals(0.0, elev.heightAt(-0.5, 0.5), 1e-9)
        assertEquals(0.0, elev.heightAt(0.5, 1.5), 1e-9)
    }
}
