package io.legado.app.ui.map.build

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneResumeTest {

    private val coords = listOf(ChunkCoord(0, 0), ChunkCoord(1, 0), ChunkCoord(0, 1))

    @Test
    fun `resume keeps ok chunks and only regenerates non-ok`() {
        val pipeline = SceneGenPipeline()
        val fresh = pipeline.generate(31L, coords) as SceneResult.Generated
        val chunks = fresh.artifacts.associate {
            it.coord.summaryKey to ChunkSaveEntry(it.state, it.summary)
        }
        // 把其中一块标记 Failed，模拟上次中断在半路
        val broken = chunks.toMutableMap()
        broken["1:0"] = ChunkSaveEntry(ChunkState.Failed, null)
        val save = SceneSave(DataVersion.CURRENT, 31L, broken)

        val resume = SceneResume(pipeline).resume(save, coords, 31L)

        assertEquals(setOf("0:0", "0:1"), resume.kept.map { it.coord.summaryKey }.toSet())
        resume.kept.forEach { kept ->
            val original = fresh.artifacts.first { it.coord == kept.coord }
            assertEquals(original.summary, kept.summary)
        }
        assertEquals(listOf(ChunkCoord(1, 0)), resume.requested)
        assertEquals(ChunkState.Ok, resume.regenerated.first { it.coord == ChunkCoord(1, 0) }.state)
    }

    @Test
    fun `resume does not request already ok chunks`() {
        val save = SceneSave(
            DataVersion.CURRENT,
            5L,
            coords.associate { it.summaryKey to ChunkSaveEntry(ChunkState.Ok, "stub") },
        )
        val resume = SceneResume(SceneGenPipeline()).resume(save, coords, 5L)
        assertTrue(resume.requested.isEmpty())
        assertTrue(resume.regenerated.isEmpty())
        assertEquals(coords.size, resume.kept.size)
    }

    @Test
    fun `stale and default chunks are regenerated`() {
        val save = SceneSave(
            DataVersion.CURRENT,
            9L,
            mapOf(
                "0:0" to ChunkSaveEntry(ChunkState.Stale, "old"),
                "1:0" to ChunkSaveEntry(ChunkState.Default, null),
                "0:1" to ChunkSaveEntry(ChunkState.Ok, "keep"),
            ),
        )
        val resume = SceneResume(SceneGenPipeline()).resume(save, coords, 9L)
        assertEquals(setOf(ChunkCoord(0, 0), ChunkCoord(1, 0)), resume.requested.toSet())
        assertEquals(listOf(ChunkCoord(0, 1)), resume.kept.map { it.coord })
    }
}
