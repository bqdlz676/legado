package io.legado.app.core.text.glossary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [GlossaryScanner] 单测：跨源最长优先、等长冲突按 kind 序裁决，以及同一索引两轮扫描一致。
 */
class GlossaryScannerTest {

    private fun reader(rows: Map<String, List<String>>): LineReader = { relPath ->
        rows[relPath]?.asSequence() ?: emptySequence()
    }

    private fun bundle(): GlossaryCatalog.GlossaryBundle {
        val rows = mapOf(
            "lexicon/allusion/allusion_lemma.tsv" to listOf(
                "# allusion_id\tallusion\tlemma\tlemma_id\tmatch_type\tconfidence\tsource",
                "al:00001\t长安\t长安\tci:001\texact\thigh\tx",
            ),
            "map/ancient/ancient_coords.tsv" to listOf(
                "# name\tkind\tlon\tlat\tmethod\tanchor\tconfidence",
                "长安\tcounty\t108.9\t34.3\tmodern\t今长安\thigh",
                "长安城\tcounty\t108.9\t34.3\tmodern\t今长安城\thigh",
            ),
        )
        return GlossaryCatalog.load(reader(rows))
    }

    /** ③最长优先：「长安城」压住短词「长安」；等长同形时典故优先级高于地名。 */
    @Test
    fun `longest term wins before kind, equal span allusion outranks place`() {
        val scanner = GlossaryScanner(bundle())

        val cityHits = scanner.highlight("长安城")
        assertEquals(1, cityHits.size)
        assertEquals("长安城", cityHits.first().matchedTerm)
        assertEquals(GlossaryKind.PLACE, cityHits.first().kind)

        val plainHits = scanner.highlight("长安")
        assertEquals(1, plainHits.size)
        assertEquals("长安", plainHits.first().matchedTerm)
        assertEquals(GlossaryKind.ALLUSION, plainHits.first().kind)
    }

    /** ⑦不可变性：同一索引两轮扫描结果逐字段一致。 */
    @Test
    fun `two scans on same bundle agree field by field`() {
        val scanner = GlossaryScanner(bundle())
        val first = scanner.scan("长安长安城").hits
        val second = scanner.scan("长安长安城").hits
        assertEquals(first.map { it.toString() }, second.map { it.toString() })
        assertTrue(first.isNotEmpty())
    }
}
