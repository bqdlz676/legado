package io.legado.app.core.text.glossary.wire

import io.legado.app.core.data.source.AssetSource
import io.legado.app.core.data.source.DegradationLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets

/**
 * [GlossaryWiringCheck] 单测：表头漂移整源剔除、前三行坏行剔除；不合格源不阻断其余源出结果。
 */
class GlossaryWiringCheckTest {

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

    /** ③ 表头列数不足：该源被剔出 bundle，其余合格源照常装配出扫描结果。 */
    @Test
    fun `short header columns excludes that source while others stay usable`() {
        val files = mapOf(
            allusionPath to allusionContent,
            "people/person_relation.tsv" to "# only_one_column\n",
        )
        val report = GlossaryWiringCheck(sourceOf(files), DegradationLog()).verify()

        assertFalse(report.ok)
        assertTrue(report.excludedPaths.contains("people/person_relation.tsv"))
        assertFalse(report.excludedPaths.contains(allusionPath))
        val issue = report.issues.first { it.relPath == "people/person_relation.tsv" }
        assertEquals(GlossaryWiringCheck.Stage.HEADER_COLUMNS, issue.stage)

        val scanner = GlossaryWiring.build(sourceOf(files))
        assertTrue(scanner.highlight("阿鼻地狱出自佛经").any { it.matchedTerm == "阿鼻地狱" })
    }

    /** ④ 前三行含坏行：报告 ok=false，坏行源剔除；其余源仍能出命中结果。 */
    @Test
    fun `bad row among first three makes report not ok but scanner still yields results`() {
        val files = mapOf(
            allusionPath to allusionContent,
            "entity/sword.tsv" to
                "# id\tname\talias\tkind\tgloss\tplace\teraa\tbook\tline\tconfidence\tsource\tverify\n" +
                "sword-001\n",
        )
        val report = GlossaryWiringCheck(sourceOf(files), DegradationLog()).verify()

        assertFalse(report.ok)
        assertTrue(report.excludedPaths.contains("entity/sword.tsv"))
        val issue = report.issues.first { it.relPath == "entity/sword.tsv" }
        assertEquals(GlossaryWiringCheck.Stage.ROW_PARSE, issue.stage)

        val scanner = GlossaryWiring.build(sourceOf(files))
        assertTrue(scanner.highlight("阿鼻地狱出自佛经").any { it.matchedTerm == "阿鼻地狱" })
    }
}
