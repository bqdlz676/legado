package io.legado.app.ui.map.build

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneSaveTest {

    private fun sampleSave(): SceneSave {
        val save = SceneSave.fresh(20261218L)
        val chunks = mapOf(
            "0:0" to ChunkSaveEntry(ChunkState.Ok, "sum-00"),
            "1:0" to ChunkSaveEntry(ChunkState.Failed, null),
            "0:1" to ChunkSaveEntry(ChunkState.Stale, "sum-01"),
        )
        return save.copy(chunks = chunks)
    }

    @Test
    fun `round trip json keeps dataVersion seed and states`() {
        val save = sampleSave()
        val json = save.toJson()
        val parsed = SceneSave.fromJson(json) as SaveParseResult.Ok
        assertEquals(DataVersion.CURRENT, parsed.save.dataVersion)
        assertEquals(20261218L, parsed.save.seed)
        assertEquals(ChunkState.Ok, parsed.save.stateOf(ChunkCoord(0, 0)))
        assertEquals(ChunkState.Failed, parsed.save.stateOf(ChunkCoord(1, 0)))
        assertEquals("sum-00", parsed.save.summaryOf(ChunkCoord(0, 0)))
    }

    @Test
    fun `generated chunk index lists only ok`() {
        val save = sampleSave()
        assertEquals(listOf("0:0"), save.generatedChunks)
    }

    @Test
    fun `blank and malformed json fail with reason`() {
        assertTrue(SceneSave.fromJson(null) is SaveParseResult.Fail)
        assertTrue(SceneSave.fromJson("") is SaveParseResult.Fail)
        assertTrue(SceneSave.fromJson("{not json") is SaveParseResult.Fail)
    }

    @Test
    fun `missing fields fail with reason`() {
        val noVersion = SceneSave.fromJson("""{"seed":1}""")
        assertTrue(noVersion is SaveParseResult.Fail)
        val noSeed = SceneSave.fromJson("""{"dataVersion":1}""")
        assertTrue(noSeed is SaveParseResult.Fail)
    }

    @Test
    fun `unknown higher version rejected with reason`() {
        val r = SceneSave.fromJson("""{"dataVersion":99,"seed":1}""")
        assertTrue(r is SaveParseResult.Fail)
        assertTrue((r as SaveParseResult.Fail).reason.contains("99"))
    }

    @Test
    fun `v0 legacy json migrates to v1`() {
        val v0 = """{"dataVersion":0,"seed":77,"chunkKeys":["0:0","1:0"]}"""
        val r = SceneSave.fromJson(v0) as SaveParseResult.Ok
        assertEquals(DataVersion.CURRENT, r.save.dataVersion)
        assertEquals(ChunkState.Ok, r.save.stateOf(ChunkCoord(0, 0)))
        assertNull(r.save.summaryOf(ChunkCoord(0, 0)))
        assertEquals(listOf("0:0", "1:0"), r.save.generatedChunks.sorted())
    }

    @Test
    fun `unknown state parses to default`() {
        val json = """{"dataVersion":1,"seed":1,"chunks":{"2:2":{"state":"Nonsense","summary":null}}}"""
        val r = SceneSave.fromJson(json) as SaveParseResult.Ok
        assertEquals(ChunkState.Default, r.save.stateOf(ChunkCoord(2, 2)))
    }

    @Test
    fun `default state safe for unknown chunk`() {
        val save = SceneSave.fresh(1L)
        assertEquals(ChunkState.Default, save.stateOf(ChunkCoord(9, 9)))
        assertNull(save.summaryOf(ChunkCoord(9, 9)))
    }
}
