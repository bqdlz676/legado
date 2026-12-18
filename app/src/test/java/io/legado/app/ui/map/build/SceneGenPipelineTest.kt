package io.legado.app.ui.map.build

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneGenPipelineTest {

    private val coords = listOf(
        ChunkCoord(0, 0),
        ChunkCoord(1, 0),
        ChunkCoord(0, 1),
        ChunkCoord(2, 2),
    )

    @Test
    fun `same seed two generations produce identical summaries`() {
        val p1 = SceneGenPipeline()
        val p2 = SceneGenPipeline()
        val r1 = p1.generate(12345L, coords) as SceneResult.Generated
        val r2 = p2.generate(12345L, coords) as SceneResult.Generated
        assertEquals(r1.artifacts.size, r2.artifacts.size)
        r1.artifacts.zip(r2.artifacts).forEach { (a, b) ->
            assertEquals(a.coord.summaryKey, b.coord.summaryKey)
            assertEquals(a.summary, b.summary)
        }
    }

    @Test
    fun `different seeds produce different sample summaries`() {
        val r1 = SceneGenPipeline().generate(1L, coords) as SceneResult.Generated
        val r2 = SceneGenPipeline().generate(999L, coords) as SceneResult.Generated
        val s1 = r1.artifacts.map { it.summary }
        val s2 = r2.artifacts.map { it.summary }
        assertFalse(s1 == s2)
    }

    @Test
    fun `five stages fixed order and all present`() {
        val r = SceneGenPipeline().generate(3L, coords) as SceneResult.Generated
        r.artifacts.forEach { chunk ->
            assertEquals(Stage.ORDER, chunk.stages.map { it.stage })
            assertEquals(5, chunk.stages.size)
        }
    }

    @Test
    fun `faulty chunks isolated while others stay ok and regenerable`() {
        val faulty = setOf(ChunkCoord(1, 0), ChunkCoord(0, 1))
        val p = SceneGenPipeline(chunkFault = { it in faulty })
        val r = p.generate(8L, coords) as SceneResult.Generated
        val byKey = r.artifacts.associateBy { it.coord.summaryKey }
        faulty.forEach { assertEquals(ChunkState.Failed, byKey[it.summaryKey]!!.state) }
        val ok = r.okChunks
        assertTrue(ok.all { it.state == ChunkState.Ok })

        // 其余块可再生成且摘要稳定复现
        val p2 = SceneGenPipeline()
        val r2 = p2.generate(8L, coords) as SceneResult.Generated
        val ok2 = r2.artifacts.associateBy { it.coord.summaryKey }
        ok.forEach { chunk -> assertEquals(chunk.summary, ok2[chunk.coord.summaryKey]!!.summary) }
    }

    @Test
    fun `faulty chunk retried after fault removed recovers ok`() {
        val faulty = setOf(ChunkCoord(0, 0))
        val first = SceneGenPipeline(chunkFault = { it in faulty })
            .generate(5L, coords) as SceneResult.Generated
        assertEquals(ChunkState.Failed, first.artifacts.first { it.coord == ChunkCoord(0, 0) }.state)

        val second = SceneGenPipeline().generate(5L, coords) as SceneResult.Generated
        val recovered = second.artifacts.first { it.coord == ChunkCoord(0, 0) }
        assertEquals(ChunkState.Ok, recovered.state)
    }

    @Test
    fun `all chunks failed returns prebaked fallback`() {
        val p = SceneGenPipeline(chunkFault = { true })
        val r = p.generate(4L, coords)
        assertTrue(r is SceneResult.PrebakedFallback)
    }

    @Test
    fun `invalid artifact does not crash and falls back`() {
        // 第三条目返回错位阶段名，触发合法性校验；所有块被隔离，全程失败回落预烘焙包。
        val badEntries = SceneGenPipeline.defaultEntries().toMutableList()
        badEntries[2] = { _: StageArtifact?, _: ChunkCoord, rng: DeterministicRng ->
            StageArtifact(Stage.TERRAIN, mapOf("x" to rng.nextLong()), "错位")
        }
        val p = SceneGenPipeline(entries = badEntries)
        val r = p.generate(6L, coords)
        assertTrue(r is SceneResult.PrebakedFallback)
    }

    @Test
    fun `empty chunk range is safe`() {
        val r = SceneGenPipeline().generate(1L, emptyList())
        assertTrue(r is SceneResult.Generated)
        assertTrue((r as SceneResult.Generated).artifacts.isEmpty())
    }
}
