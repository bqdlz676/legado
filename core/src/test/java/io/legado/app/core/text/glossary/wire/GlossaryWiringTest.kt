package io.legado.app.core.text.glossary.wire

import io.legado.app.core.data.source.AssetSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets

/**
 * [GlossaryWiring] 单测：同入参两次装配结果一致；人物事件分片只读索引、不回退旧单文件。
 */
class GlossaryWiringTest {

    private val allusionPath = "lexicon/allusion/allusion_lemma.tsv"
    private val allusionContent =
        "# allusion_id\tallusion\tlemma\tlemma_id\tmatch_type\tconfidence\tsource\n" +
            "al:00001\t阿鼻地狱\t阿鼻地狱\tci:001\texact\thigh\tzh_ci.bin\n"

    private fun sourceOf(files: Map<String, String>): AssetSource = object : AssetSource {
        override fun open(path: String): InputStream? =
            files[path]?.let { ByteArrayInputStream(it.toByteArray(StandardCharsets.UTF_8)) }

        override fun exists(path: String): Boolean = files.containsKey(path)

        override fun bytes(path: String): Long = files[path]?.length?.toLong() ?: -1L

        override fun list(prefix: String): List<String> = emptyList()
    }

    /** ⑥ 同入参两次 build：扫描命中清单一致（装配幂等，缓存未介入也不重建出分叉结果）。 */
    @Test
    fun `two builds with same input produce consistent scanner results`() {
        val files = mapOf(allusionPath to allusionContent)

        val first = GlossaryWiring.build(sourceOf(files))
        val second = GlossaryWiring.build(sourceOf(files))
        val text = "阿鼻地狱出自佛经"

        assertEquals(
            first.highlight(text).map { it.matchedTerm },
            second.highlight(text).map { it.matchedTerm },
        )
    }

    /** ⑦ 分片路径常量指向 people/events/_index.json，而非旧人物事件单文件。 */
    @Test
    fun `person events shard constant points at index not legacy single file`() {
        assertEquals("people/events/_index.json", GlossaryWiring.PERSON_EVENTS_INDEX_PATH)
        assertFalse(
            GlossaryWiring.LEGACY_PERSON_EVENTS_PATH == GlossaryWiring.PERSON_EVENTS_INDEX_PATH,
        )
    }

    /** ⑦ 假源只备索引：定位只读索引；体检 / 装配全程不触碰旧全量单文件路径。 */
    @Test
    fun `fake source reads only shard index and never legacy full file`() {
        val accessed = mutableListOf<String>()
        val files = mapOf(GlossaryWiring.PERSON_EVENTS_INDEX_PATH to "{\"shard_count\":775}")
        val recording = object : AssetSource {
            override fun open(path: String): InputStream? {
                accessed += "open:$path"
                return files[path]?.let { ByteArrayInputStream(it.toByteArray(StandardCharsets.UTF_8)) }
            }

            override fun exists(path: String): Boolean {
                accessed += "exists:$path"
                return files.containsKey(path)
            }

            override fun bytes(path: String): Long = files[path]?.length?.toLong() ?: -1L

            override fun list(prefix: String): List<String> = emptyList()
        }

        assertEquals(
            GlossaryWiring.PERSON_EVENTS_INDEX_PATH,
            GlossaryWiring.resolvePersonEventsIndex(recording),
        )
        GlossaryWiring.check(recording)

        assertTrue(accessed.any { it.contains(GlossaryWiring.PERSON_EVENTS_INDEX_PATH) })
        assertTrue(accessed.none { it.endsWith(GlossaryWiring.LEGACY_PERSON_EVENTS_PATH) })
    }

    /** 索引不在场：定位返 null，同样不回退旧单文件。 */
    @Test
    fun `missing shard index resolves null without legacy fallback`() {
        assertNull(GlossaryWiring.resolvePersonEventsIndex(sourceOf(emptyMap())))
    }
}
