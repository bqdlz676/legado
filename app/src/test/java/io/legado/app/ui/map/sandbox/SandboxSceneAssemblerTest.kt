package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 场景装配单测。
 *
 * 这一层的价值全在「顺序」和「兜底」上，所以用例也照这两件事写：
 * 数据坏、画布坏、补丁坏、base 坏，以及四种坏法同时出现时还能不能给出可用结果。
 */
class SandboxSceneAssemblerTest {

    private fun place(
        id: String,
        x: Double,
        y: Double,
        type: String = "garden",
        elevation: Double = 0.0,
    ) = LiteraturePlace(
        id = id, name = id, type = type, x = x, y = y, elevation = elevation,
        parentId = null, patchRef = null, sourceChapter = null, sourceQuote = null,
        tags = emptyList(),
    )

    private fun scene(places: List<LiteraturePlace>, bookKey: String = "honglou") =
        LiteratureScene(
            bookKey = bookKey,
            bookTitle = bookKey,
            places = places,
            persons = emptyList(),
            events = emptyList(),
            report = LiteratureLoadReport(bookKey, places.size, 0, 0, 0, 0, 0, true),
        )

    private fun input(
        places: List<LiteraturePlace>,
        w: Float = 1000f,
        h: Float = 1000f,
        base: TerrainElevation = TerrainElevation.Flat,
        patch: SandboxSceneAssembler.PatchGray? = null,
        maxOnScreen: Int = 0,
    ) = SandboxSceneAssembler.Input(
        scene = scene(places), canvasW = w, canvasH = h,
        maxOnScreen = maxOnScreen, base = base, patch = patch,
    )

    @Test
    fun `无地点走空态`() {
        val a = SandboxSceneAssembler.assemble(input(emptyList()))
        assertFalse(a.usable)
        assertTrue(a.placed.isEmpty())
        assertTrue(a.heights.isEmpty())
    }

    @Test
    fun `画布非正走空态`() {
        val a = SandboxSceneAssembler.assemble(input(listOf(place("a", 0.5, 0.5)), w = 0f))
        assertFalse(a.usable)
    }

    @Test
    fun `单点落在画布中央`() {
        val a = SandboxSceneAssembler.assemble(input(listOf(place("a", 0.5, 0.5))))
        assertEquals(1, a.placed.size)
        assertEquals(500f, a.placed[0].cx, 0.5f)
        assertEquals(500f, a.placed[0].cy, 0.5f)
    }

    @Test
    fun `三点全部布上`() {
        val a = SandboxSceneAssembler.assemble(
            input(listOf(place("a", 0.2, 0.2), place("b", 0.5, 0.5), place("c", 0.8, 0.8))),
        )
        assertEquals(3, a.placed.size)
    }

    @Test
    fun `高度覆盖全部地点`() {
        val a = SandboxSceneAssembler.assemble(
            input(listOf(place("a", 0.2, 0.2), place("b", 0.6, 0.6))),
        )
        assertEquals(2, a.heights.size)
        assertTrue(a.heights.containsKey("a") && a.heights.containsKey("b"))
    }

    @Test
    fun `补丁有效时高度被抬高`() {
        val gray = IntArray(16 * 16) { 255 }
        val a = SandboxSceneAssembler.assemble(
            input(
                listOf(place("a", 0.5, 0.5)),
                patch = SandboxSceneAssembler.PatchGray(gray, 16, 16),
            ),
        )
        assertTrue("补丁应抬升地形", a.heights.getValue("a") > 1.0)
    }

    @Test
    fun `补丁尺寸非法时退回 base`() {
        val base = object : TerrainElevation {
            override fun heightAt(lat: Double, lng: Double) = 5.0
        }
        val a = SandboxSceneAssembler.assemble(
            input(
                listOf(place("a", 0.5, 0.5)),
                base = base,
                patch = SandboxSceneAssembler.PatchGray(IntArray(4), 0, 0),
            ),
        )
        assertEquals(5.0, a.heights.getValue("a"), 1e-9)
    }

    @Test
    fun `无补丁无 base 时高度等于地点抬升`() {
        val a = SandboxSceneAssembler.assemble(
            input(listOf(place("a", 0.5, 0.5, elevation = 3.0))),
        )
        assertEquals(3.0, a.heights.getValue("a"), 1e-9)
    }

    @Test
    fun `单点包围盒被撑开`() {
        val b = SandboxSceneAssembler.worldBounds(listOf(place("a", 0.5, 0.5)))
        assertTrue(b[1] - b[0] > 0.0)
        assertTrue(b[3] - b[2] > 0.0)
    }

    @Test
    fun `空包围盒给默认范围`() {
        val b = SandboxSceneAssembler.worldBounds(emptyList())
        assertEquals(1.0, b[1] - b[0], 1e-9)
    }

    @Test
    fun `坐标非有限值被跳过`() {
        val b = SandboxSceneAssembler.worldBounds(
            listOf(place("a", Double.NaN, 0.2), place("b", 0.4, 0.6)),
        )
        assertTrue(b[0].isFinite() && b[1].isFinite())
    }

    @Test
    fun `主建筑优先级高于水与关隘`() {
        val palace = SandboxSceneAssembler.priorityOf(place("p", 0.5, 0.5, type = "palace"))
        val garden = SandboxSceneAssembler.priorityOf(place("g", 0.5, 0.5, type = "garden"))
        val water = SandboxSceneAssembler.priorityOf(place("w", 0.5, 0.5, type = "water"))
        assertTrue(palace > garden)
        assertTrue(garden > water)
    }

    @Test
    fun `主建筑布点档位为主角`() {
        assertEquals("protagonist", SandboxSceneAssembler.roleOf(place("p", 0.5, 0.5, type = "palace")))
        assertEquals("supporting", SandboxSceneAssembler.roleOf(place("g", 0.5, 0.5, type = "garden")))
        assertEquals("other", SandboxSceneAssembler.roleOf(place("w", 0.5, 0.5, type = "water")))
    }

    @Test
    fun `同屏上限截断后余者进 hiddenIds`() {
        val places = (1..5).map { place("p$it", it / 10.0, it / 10.0) }
        val a = SandboxSceneAssembler.assemble(input(places, maxOnScreen = 3))
        assertEquals(3, a.placed.size)
        assertEquals(2, a.hiddenIds.size)
    }

    @Test
    fun `同输入两次装配结果一致`() {
        val places = listOf(place("a", 0.2, 0.3), place("b", 0.7, 0.4))
        val r1 = SandboxSceneAssembler.assemble(input(places))
        val r2 = SandboxSceneAssembler.assemble(input(places))
        assertEquals(r1.placed.map { it.id }, r2.placed.map { it.id })
        assertEquals(r1.heights, r2.heights)
    }

    @Test
    fun `快照带上书键与场景号`() {
        val a = SandboxSceneAssembler.assemble(
            SandboxSceneAssembler.Input(
                scene = scene(listOf(place("a", 0.5, 0.5)), bookKey = "sanguo"),
                canvasW = 800f, canvasH = 600f, sceneId = 42L,
            ),
        )
        assertEquals(42L, a.snapshot.sceneId)
        assertEquals("sanguo", a.snapshot.bookKey)
        assertFalse(a.snapshot.settling)
    }
}
