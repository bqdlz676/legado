package io.legado.app.ui.map.sandbox

import io.legado.app.ui.map.MapMode
import io.legado.app.ui.map.MapShellEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 西游记名著沙盘落地验收：书景目录归一（key / 书名 / 脏值）→ 舆图入口带 bookKey 落沙盘 →
 * 真实资产 xiyou.json 零丢弃零悬空、全人物 / 全地点有事件或居所可讲，防止「JSON 躺着但点不进」。
 * 宿主 JVM 纯逻辑测试，不依赖 android.Context。
 */
class LiteratureBookCatalogTest {

    @Test
    fun `目录四书 key 稳定 书名可反查`() {
        assertEquals(4, LiteratureBookCatalog.ALL.size)
        assertEquals("xiyou", LiteratureBookCatalog.byKey("xiyou")?.key)
        assertEquals("西游记", LiteratureBookCatalog.byKey("xiyou")?.title)
        assertEquals("xiyou", LiteratureBookCatalog.keyForTitle("西游记"))
        assertEquals("xiyou", LiteratureBookCatalog.keyForTitle("《西游记》"))
        assertEquals("xiyou", LiteratureBookCatalog.keyForTitle("西游记（明）吴承恩"))
        assertEquals("honglou", LiteratureBookCatalog.keyForTitle("红楼梦"))
        assertNull(LiteratureBookCatalog.keyForTitle("三体"))
        assertNull(LiteratureBookCatalog.keyForTitle(""))
        assertNull(LiteratureBookCatalog.keyForTitle(null))
    }

    @Test
    fun `入口 key 归一 容忍空白大小写与书名 未登记返回 null`() {
        assertEquals("xiyou", LiteratureBookCatalog.normalizeKey(" XIYOU "))
        assertEquals("xiyou", LiteratureBookCatalog.normalizeKey("西游记"))
        assertEquals("xiyou", LiteratureBookCatalog.normalizeKey("《西游记》"))
        assertNull(LiteratureBookCatalog.normalizeKey("unknown"))
        assertNull(LiteratureBookCatalog.normalizeKey("   "))
        assertNull(LiteratureBookCatalog.normalizeKey(null))
    }

    @Test
    fun `只带 bookKey 进舆图 默认落沙盘并保留书景`() {
        val req = MapShellEntry.resolve(bookKey = "xiyou")
        assertEquals(MapMode.SANDBOX, req.view)
        assertEquals(MapShellEntry.Region.CN, req.region)
        assertEquals("xiyou", req.bookKey)
        // 书名同样可作入口值；未登记书 key 不许把脏值带进壳。
        assertEquals("xiyou", MapShellEntry.resolve(bookKey = "西游记").bookKey)
        assertNull(MapShellEntry.resolve(bookKey = "unknown").bookKey)
    }

    @Test
    fun `西游记真实资产 可装载且零丢弃零悬空`() {
        val scene = loadAsset("app/src/main/assets/sandbox/xiyou.json", "xiyou")
        assertNotNull(scene)
        scene!!
        assertTrue("场景应可用", scene.usable)
        assertEquals("西游记", scene.bookTitle)
        assertEquals("xiyou", scene.bookKey)
        assertEquals(0, scene.report.dropped)
        assertEquals(0, scene.report.danglingRefs)
        assertEquals(0, scene.report.unknownTypes)
        assertTrue("地点应 ≥14，实得 ${scene.report.placeCount}", scene.report.placeCount >= 14)
        assertTrue("人物应 ≥16，实得 ${scene.report.personCount}", scene.report.personCount >= 16)
        assertTrue("事件应 ≥19，实得 ${scene.report.eventCount}", scene.report.eventCount >= 19)
    }

    @Test
    fun `西游记全人物全地点有事件可讲 主场景卡可出人物与事件`() {
        val scene = loadAsset("app/src/main/assets/sandbox/xiyou.json", "xiyou")!!
        val eventPersonIds = scene.events.flatMap { it.personIds }.toSet()
        val eventPlaceIds = scene.events.flatMap { it.placeIds }.toSet()
        val homePlaceIds = scene.persons.mapNotNull { it.homePlaceId }.toSet()
        val orphanPersons = scene.persons.filter { it.id !in eventPersonIds }
        val orphanPlaces = scene.places.filter { it.id !in eventPlaceIds && it.id !in homePlaceIds }
        assertTrue("无事件人物：${orphanPersons.map { it.name }}", orphanPersons.isEmpty())
        assertTrue("无事件且无居所地点：${orphanPlaces.map { it.name }}", orphanPlaces.isEmpty())

        val huaguo = LiteratureSceneAdapter.card(scene, "xy_huaguoshan")
        assertNotNull("花果山应出信息卡", huaguo)
        assertTrue("花果山应挂石猴出世", huaguo!!.events.any { it.name == "石猴出世" })
        val huoyan = LiteratureSceneAdapter.card(scene, "xy_huoyanshan")!!
        assertTrue("火焰山应挂三调芭蕉扇", huoyan.events.any { it.name == "三调芭蕉扇" })
        assertTrue(
            "火焰山应出铁扇公主 / 牛魔王 / 红孩儿",
            huoyan.persons.map { it.name }.containsAll(listOf("铁扇公主", "牛魔王", "红孩儿")),
        )
        val lingshan = LiteratureSceneAdapter.card(scene, "xy_lingshan")!!
        assertTrue(
            "灵山应出如来 / 观音 / 唐僧",
            lingshan.persons.map { it.name }.containsAll(listOf("如来佛祖", "观音菩萨", "唐僧")),
        )
    }

    @Test
    fun `全部地点刻度在平面量程内 贴片槽只认已登记资产`() {
        val scene = loadAsset("app/src/main/assets/sandbox/xiyou.json", "xiyou")!!
        val marks = LiteratureSceneAdapter.marks(scene)
        assertEquals(scene.places.size, marks.size)
        marks.forEach { m ->
            assertTrue("${m.name} nx 越界 ${m.nx}", m.nx in 0f..1f)
            assertTrue("${m.name} ny 越界 ${m.ny}", m.ny in 0f..1f)
        }
        val slots = LiteratureSceneAdapter.patchSlots(scene)
        assertTrue("应至少有一处贴片槽", slots.isNotEmpty())
        assertTrue(slots.all { it.patchRef == "xiyou_mountain.png" })
        assertFalse(slots.any { it.patchRef.contains("..") })
    }

    private fun loadAsset(path: String, bookKey: String): LiteratureScene? =
        SandboxSkeleton.load(projectPath(path).readText(), bookKey)

    private fun projectPath(path: String): File {
        var root = File(requireNotNull(System.getProperty("user.dir")))
        repeat(6) {
            val candidate = File(root, path)
            if (candidate.exists()) return candidate
            root = root.parentFile ?: error("Project root not found for: $path")
        }
        error("Project path not found: $path")
    }
}
