package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 名著场景只读适配层单测（GAP-P0-20261218-03 小单1，纯 JVM，不引 Android / Compose 运行时）。
 *
 * 覆盖：坐标归一化与钳制、贴片槽筛选、人物/事件关联、悬空引用剔除、null 场景兜底、
 * 解析失败 / bookKey 不符返 null、命中容圈、路径穿越守卫；另有源码静态护栏约束两模型不合并、
 * 适配层不依赖 Android、本单不接季节 / 3D / 阅读页。
 */
class LiteratureSceneAdapterTest {

    /** 夹具：四条地点 / 三个人物 / 两个事件，内含悬空父址、悬空居所、越界坐标。 */
    private val fixture = """
        {
          "schemaVersion": 1,
          "bookKey": "honglou",
          "bookTitle": "红楼梦",
          "identity": { "synthetic": true },
          "places": [
            { "id": "p_root", "name": "大观园", "type": "garden", "x": 50.0, "y": 50.0, "elevation": 0.0, "parentId": null, "patchRef": "honglou_daguanyuan.png", "sourceChapter": 16, "sourceQuote": null, "tags": ["总览"] },
            { "id": "p_yihong", "name": "怡红院", "type": "garden", "x": 62.0, "y": 44.0, "elevation": 6.0, "parentId": "p_root", "patchRef": null, "sourceChapter": 17, "sourceQuote": null, "tags": ["居所"] },
            { "id": "p_xiao", "name": "潇湘馆", "type": "garden", "x": 38.0, "y": 40.0, "elevation": 5.0, "parentId": "p_root", "patchRef": null, "sourceChapter": 17, "sourceQuote": null, "tags": ["竹林"] },
            { "id": "p_lost", "name": "悬空院", "type": "other", "x": 200.0, "y": -10.0, "elevation": 0.0, "parentId": "nope", "patchRef": null, "sourceChapter": null, "sourceQuote": null, "tags": [] }
          ],
          "persons": [
            { "id": "u_baoyu", "name": "贾宝玉", "aliases": ["宝玉"], "role": "protagonist", "homePlaceId": "p_yihong", "disambiguationKey": null, "sourceChapter": 3, "sourceQuote": null },
            { "id": "u_daiyu", "name": "林黛玉", "aliases": ["黛玉"], "role": "protagonist", "homePlaceId": "p_xiao", "disambiguationKey": null, "sourceChapter": 3, "sourceQuote": null },
            { "id": "u_orphan", "name": "悬空人", "aliases": [], "role": "other", "homePlaceId": "nope", "disambiguationKey": null, "sourceChapter": null, "sourceQuote": null }
          ],
          "events": [
            { "id": "e_17", "name": "元妃省亲", "year": null, "yearNote": "第十七至十八回", "placeIds": ["p_root"], "personIds": ["u_baoyu"], "order": 17, "sourceChapter": 17, "sourceQuote": null },
            { "id": "e_23", "name": "共读西厢", "year": null, "yearNote": "第二十三回", "placeIds": ["p_xiao"], "personIds": ["u_baoyu", "u_daiyu"], "order": 23, "sourceChapter": 23, "sourceQuote": null }
          ]
        }
    """.trimIndent()

    private fun loadFixture(): LiteratureScene? = SandboxSkeleton.load(fixture, "honglou")

    @Test
    fun `地点坐标归一化到 0 到 1 且越界钳制`() {
        val scene = requireNotNull(loadFixture())
        val marks = LiteratureSceneAdapter.marks(scene)
        assertEquals(4, marks.size)
        val root = marks.first { it.id == "p_root" }
        assertEquals(0.5f, root.nx, 1e-6f)
        assertEquals(0.5f, root.ny, 1e-6f)
        val lost = marks.first { it.id == "p_lost" }
        // x=200 → 上钳 1.0；y=-10 → 下钳 0.0，不抛异常、不出画布。
        assertEquals(1.0f, lost.nx, 1e-6f)
        assertEquals(0.0f, lost.ny, 1e-6f)
    }

    @Test
    fun `贴片槽只收有贴片引用的地点并拼资产路径`() {
        val scene = requireNotNull(loadFixture())
        val slots = LiteratureSceneAdapter.patchSlots(scene)
        assertEquals(1, slots.size)
        val slot = slots.first()
        assertEquals("honglou_daguanyuan.png", slot.patchRef)
        assertEquals("sandbox/patches/honglou_daguanyuan.png", slot.assetPath)
    }

    @Test
    fun `地点卡按居所关联人物、按地点关联事件`() {
        val scene = requireNotNull(loadFixture())

        val yihong = LiteratureSceneAdapter.card(scene, "p_yihong")
        assertNotNull(yihong)
        assertEquals(listOf("贾宝玉"), yihong!!.persons.map { it.name })
        assertTrue(yihong.events.isEmpty())

        val xiao = LiteratureSceneAdapter.card(scene, "p_xiao")
        assertNotNull(xiao)
        assertEquals(listOf("林黛玉"), xiao!!.persons.map { it.name })
        assertEquals(listOf("共读西厢"), xiao.events.map { it.name })

        val root = LiteratureSceneAdapter.card(scene, "p_root")
        assertNotNull(root)
        assertEquals(listOf("元妃省亲"), root!!.events.map { it.name })
        assertEquals("第十七至十八回", root.events.first().yearNote)
    }

    @Test
    fun `悬空人物不进任何地点卡`() {
        val scene = requireNotNull(loadFixture())
        scene.places.forEach { place ->
            val card = LiteratureSceneAdapter.card(scene, place.id)
            assertNotNull(card)
            assertFalse("悬空人不应出现在 ${place.name} 卡", card!!.persons.any { it.name == "悬空人" })
        }
    }

    @Test
    fun `null 场景返空表与空卡`() {
        assertTrue(LiteratureSceneAdapter.marks(null).isEmpty())
        assertTrue(LiteratureSceneAdapter.patchSlots(null).isEmpty())
        assertNull(LiteratureSceneAdapter.card(null, "p_root"))
        assertNull(LiteratureSceneAdapter.card(null, null))
    }

    @Test
    fun `解析失败或 bookKey 不符返 null 不抛`() {
        assertNull(SandboxSkeleton.load("{坏 json", "honglou"))
        assertNull(SandboxSkeleton.load(fixture, "sanguo"))
        assertNull(SandboxSkeleton.load("", "honglou"))
    }

    @Test
    fun `命中容圈内取标记圈外落空`() {
        val scene = requireNotNull(loadFixture())
        val marks = LiteratureSceneAdapter.marks(scene)
        val hit = LiteratureSceneAdapter.hitMark(marks, 0.5f, 0.5f)
        assertEquals("p_root", hit?.id)
        assertNull(LiteratureSceneAdapter.hitMark(marks, 0.02f, 0.02f))
    }

    @Test
    fun `贴片路径拒绝空引用与目录穿越分量`() {
        assertNull(LiteratureSceneAdapter.patchAssetPath(null))
        assertNull(LiteratureSceneAdapter.patchAssetPath(""))
        assertNull(LiteratureSceneAdapter.patchAssetPath("../x.png"))
        assertNull(LiteratureSceneAdapter.patchAssetPath("/abs.png"))
        assertNull(LiteratureSceneAdapter.patchAssetPath("sub/x.png"))
        assertEquals("sandbox/patches/a.png", LiteratureSceneAdapter.patchAssetPath("a.png"))
    }

    // ── 源码静态护栏：约束本单边界，防止后续改动悄悄合并模型 / 接禁项 ──────────────

    @Test
    fun `护栏：战役模型不引用名著模型两套不合并`() {
        val sceneSource = File(sourceRoot, "io/legado/app/ui/map/sandbox/SandboxScene.kt").readText()
        assertFalse("SandboxScene 不得引用 LiteratureScene", sceneSource.contains("LiteratureScene"))
    }

    @Test
    fun `护栏：适配层纯 JVM 不依赖 Android`() {
        val adapterSource = File(sourceRoot, "io/legado/app/ui/map/sandbox/LiteratureSceneAdapter.kt").readText()
        assertFalse("适配层不得 import android", adapterSource.contains("import android"))
        assertFalse("适配层不得 import androidx.compose", adapterSource.contains("import androidx.compose"))
    }

    @Test
    fun `护栏：本单不接季节 3D 模型与阅读页路由`() {
        val hostSource = File(sourceRoot, "io/legado/app/ui/map/sandbox/SandboxScreen.kt").readText()
        assertFalse(hostSource.contains("season"))
        assertFalse(hostSource.contains("weather"))
        assertFalse(hostSource.contains(".glb"))
        assertFalse(hostSource.contains("ReadBookActivity"))
        // 回原文按钮位必须预留（占位不接跳转），防止占位被后续改动漏掉。
        assertTrue(hostSource.contains("回原文"))
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }
}
