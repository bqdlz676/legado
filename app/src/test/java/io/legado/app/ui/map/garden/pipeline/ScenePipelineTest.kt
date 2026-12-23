package io.legado.app.ui.map.garden.pipeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MAP-BUILD-01 管线门面单测：同种子复现、坏区块隔离其余可渲染、版本号透传、规则按槽位取。纯 JVM。
 */
class ScenePipelineTest {

    @Test
    fun `同种子两次生成同结果`() {
        val a = ScenePipeline.build(seed = 7, chunksX = 2, chunksY = 2)
        val b = ScenePipeline.build(seed = 7, chunksX = 2, chunksY = 2)
        assertEquals(a, b)
    }

    @Test
    fun `坏区块隔离后其余区块照常渲染`() {
        val scene = ScenePipeline.build(seed = 11, chunksX = 2, chunksY = 2)
        val isolated = ScenePipeline.isolateBrokenChunk(scene, 0)
        assertEquals(scene.chunks.size, isolated.chunks.size)
        assertEquals(scene.chunks.size - 1, ScenePipeline.renderableChunkCount(isolated))
        assertTrue(isolated.renderableModules().isNotEmpty())
    }

    @Test
    fun `数据版本号透传`() {
        val scene = ScenePipeline.build(seed = 3, chunksX = 1, chunksY = 1)
        assertEquals(ScenePipeline.DATA_VERSION, scene.dataVersion)
    }

    @Test
    fun `特征规则按槽位收口`() {
        assertTrue(FeatureRules.forSlot("water").any { it.key == "bridge" })
        assertTrue(FeatureRules.forSlot("courtyard").any { it.key == "vegetation" })
        assertTrue(FeatureRules.forSlot("nonexistent").isEmpty())
    }
}
