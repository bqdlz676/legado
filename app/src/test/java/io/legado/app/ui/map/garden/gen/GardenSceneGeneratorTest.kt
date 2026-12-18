package io.legado.app.ui.map.garden.gen

import io.legado.app.ui.map.garden.module.GridBounds
import io.legado.app.ui.map.garden.module.ModuleConnector
import io.legado.app.ui.map.garden.module.PlacedModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 场景生成骨架单测：确定性复现、种子区分、合法性与无重叠、坏区块隔离、
 * 未知下标安全、回落预烘焙路径、数据版本透传。纯 JVM，无 Android 依赖。
 */
class GardenSceneGeneratorTest {

    private fun spec(seed: Long, chunksX: Int = 2, chunksY: Int = 2) =
        GardenGenSpec(seed = seed, chunksX = chunksX, chunksY = chunksY)

    @Test
    fun `same seed generates identical scene`() {
        val first = GardenSceneGenerator.generate(spec(42))
        val second = GardenSceneGenerator.generate(spec(42))
        assertEquals(first, second)
    }

    @Test
    fun `different seeds do not all produce the same scene`() {
        val scenes = (1..10).map { GardenSceneGenerator.generate(spec(it.toLong())) }
        val distinct = scenes.toSet().size
        assertTrue("10 个种子至少应出现两种结果，实际: $distinct", distinct > 1)
    }

    @Test
    fun `every placed module passes candidate validation inside its chunk`() {
        val scene = GardenSceneGenerator.generate(spec(7))
        val bounds = GridBounds(0, 0, 7, 7)
        for (chunk in scene.chunks) {
            val placed = mutableListOf<PlacedModule>()
            for (module in chunk.modules) {
                val result = ModuleConnector.validateCandidate(
                    module.spec,
                    module.anchor,
                    module.orientation,
                    placed,
                    bounds,
                )
                assertTrue("模块必须合法: ${module.spec.id} ${result.errors}", result.legal)
                placed.add(module)
            }
        }
    }

    @Test
    fun `modules within a chunk do not overlap`() {
        val scene = GardenSceneGenerator.generate(spec(13))
        for (chunk in scene.chunks) {
            for (i in chunk.modules.indices) {
                for (j in i + 1 until chunk.modules.size) {
                    val overlap = chunk.modules[i].occupied intersect chunk.modules[j].occupied
                    assertTrue(
                        "${chunk.modules[i].spec.id} 与 ${chunk.modules[j].spec.id} 重叠: $overlap",
                        overlap.isEmpty(),
                    )
                }
            }
        }
    }

    @Test
    fun `isolated chunk modules disappear from renderable list, others remain`() {
        val scene = GardenSceneGenerator.generate(spec(21, chunksX = 2, chunksY = 2))
        val isolated = GardenSceneGenerator.isolateBrokenChunk(scene, 0)
        val isolatedChunk = scene.chunks[0]
        val renderable = isolated.renderableModules()
        assertFalse(isolatedChunk.modules.any { it in renderable })
        val others = scene.chunks.drop(1).flatMap { it.modules }
        assertEquals(others, renderable)
    }

    @Test
    fun `isolating unknown index does not throw and returns original scene`() {
        val scene = GardenSceneGenerator.generate(spec(33))
        val negative = GardenSceneGenerator.isolateBrokenChunk(scene, -1)
        val beyond = GardenSceneGenerator.isolateBrokenChunk(scene, scene.chunks.size)
        assertSame(scene, negative)
        assertSame(scene, beyond)
    }

    @Test
    fun `normal generation path marks cameFromFallback false`() {
        val scene = GardenSceneGenerator.generateOrFallback(spec(55), prebaked = null)
        assertFalse(scene.cameFromFallback)
    }

    @Test
    fun `invalid spec falls back to supplied prebaked scene`() {
        val prebaked = GardenSceneGenerator.generate(spec(99))
        val fallback = GardenSceneGenerator.generateOrFallback(
            spec(seed = 1, chunksX = 0, chunksY = 2),
            prebaked,
        )
        assertTrue(fallback.cameFromFallback)
        assertEquals(prebaked.copy(cameFromFallback = true), fallback)
    }

    @Test
    fun `null prebaked falls back to builtin minimal scene with modules`() {
        val fallback = GardenSceneGenerator.generateOrFallback(
            spec(seed = 2, chunksX = 2, chunksY = 0),
            prebaked = null,
        )
        assertTrue(fallback.cameFromFallback)
        assertTrue("内置最小场景模块数必须大于 0", fallback.renderableModules().isNotEmpty())
    }

    @Test
    fun `data version propagates to every chunk`() {
        val scene = GardenSceneGenerator.generate(spec(66))
        assertEquals(GardenSceneGenerator.DATA_VERSION, scene.dataVersion)
        assertTrue(scene.chunks.all { it.dataVersion == scene.dataVersion })
    }

    @Test
    fun `renderable count equals total minus broken chunk`() {
        val scene = GardenSceneGenerator.generate(spec(77, chunksX = 3, chunksY = 2))
        val isolated = GardenSceneGenerator.isolateBrokenChunk(scene, 2)
        val brokenSize = scene.chunks[2].modules.size
        assertEquals(
            scene.renderableModules().size - brokenSize,
            isolated.renderableModules().size,
        )
    }

    @Test
    fun `builtin minimal scene is never blank`() {
        val builtin = BuiltinMinimalScene.scene
        assertTrue(builtin.renderableModules().size > 0)
    }
}
