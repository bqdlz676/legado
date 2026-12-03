package io.legado.app.core.text.glossary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [GlossaryCatalog] 装配层单测：五源类别与条数、坏行 / 配额留痕、类别过滤口径。
 * 夹具用内存行序列注入，不读 assets、不跑引擎编译链。
 */
class GlossaryCatalogTest {

    private fun reader(rows: Map<String, List<String>>): LineReader = { relPath ->
        rows[relPath]?.asSequence() ?: emptySequence()
    }

    /** ①五源各一条小样本：装出正确类别，每类条数与总条数对齐。 */
    @Test
    fun `five sample rows load under correct kinds and counts`() {
        val rows = mapOf(
            "lexicon/allusion/allusion_lemma.tsv" to listOf(
                "# allusion_id\tallusion\tlemma\tlemma_id\tmatch_type\tconfidence\tsource",
                "al:00001\t阿鼻地狱\t阿鼻地狱\tci:001\texact\thigh\tzh_ci.bin",
            ),
            "person_alias.txt" to listOf(
                "# 别名\t归属\t类型\t国\t起年\t止年",
                "@卫\t卫侯\t爵称\t卫\t\t",
            ),
            "entity/sword.tsv" to listOf(
                "# id\tname\talias\tkind\tgloss\tplace\teraa\tbook\tline\tconfidence\tsource\tverify",
                "sword-001\t双股剑\t双股剑\t名器\t别二客\t蜀\t三国\t三国演义\t150\thigh\t三国\t150",
            ),
            "map/ancient/ancient_coords.tsv" to listOf(
                "# name\tkind\tlon\tlat\tmethod\tanchor\tconfidence",
                "万年县\tcounty\t117.002\t28.697\tmodern\t今地万年县\thigh",
            ),
            "entity/measure.tsv" to listOf(
                "# name\tkind\tdynasty\tvalue_in_base\tbase_unit\tnote\tconfidence",
                "亩（东汉）\tarea\t东汉\t489.7\tm²\t一步六尺\tmedium",
            ),
        )

        val bundle = GlossaryCatalog.load(reader(rows))
        assertEquals(5, bundle.stats.totalEntries)

        val byKind = bundle.stats.kinds.associateBy { it.kind }
        assertEquals(1, byKind.getValue(GlossaryKind.ALLUSION).entryCount)
        assertEquals(1, byKind.getValue(GlossaryKind.PERSON).entryCount)
        assertEquals(1, byKind.getValue(GlossaryKind.ENTITY).entryCount)
        assertEquals(1, byKind.getValue(GlossaryKind.PLACE).entryCount)
        assertEquals(1, byKind.getValue(GlossaryKind.MEASURE).entryCount)
    }

    /** ②坏行（缺列 / 短词）与空词条计入统计不抛；达配额截断标 truncatedOut。 */
    @Test
    fun `bad rows and quota truncation recorded without throwing`() {
        val source = GlossarySource(
            id = "fixture",
            kind = GlossaryKind.ENTITY,
            relPath = "fixture.tsv",
            termColumn = 1,
            idColumn = 0,
            quota = 2,
            minTermLen = 2,
        )
        val rows = listOf(
            "# id\tname",
            "only-one-column",
            "x\t单",
            "y\t\t",
            "e-1\t双股剑",
            "e-2\t青釭剑",
            "e-3\t青龙刀",
        )
        val outcome = GlossaryEntryLoader().load(source, reader(mapOf("fixture.tsv" to rows)))

        assertTrue("缺列与短词应计入坏行", outcome.loadErrors >= 2)
        assertTrue("空词条应计入 skippedEmpty", outcome.skippedEmpty >= 1)
        assertEquals(2, outcome.entries.size)
        assertTrue("打满配额且后续仍有行，应标截断", outcome.truncatedOut)
    }

    /** ④空 kinds 等于全量；指定单 kind 只装该类源。 */
    @Test
    fun `empty kinds loads all, single kind filters sources`() {
        val rows = mapOf(
            "lexicon/allusion/allusion_lemma.tsv" to listOf(
                "# allusion_id\tallusion\tlemma\tlemma_id\tmatch_type\tconfidence\tsource",
                "al:00001\t阿鼻地狱\t阿鼻地狱\tci:001\texact\thigh\tzh_ci.bin",
            ),
            "person_alias.txt" to listOf(
                "# 别名\t归属\t类型\t国\t起年\t止年",
                "@卫\t卫侯\t爵称\t卫\t\t",
            ),
        )

        val all = GlossaryCatalog.load(reader(rows), emptySet())
        assertEquals(2, all.stats.totalEntries)

        val personOnly = GlossaryCatalog.load(reader(rows), setOf(GlossaryKind.PERSON))
        assertEquals(1, personOnly.stats.totalEntries)
        val personStats = personOnly.stats.kinds.single { it.kind == GlossaryKind.PERSON }
        assertEquals(1, personStats.entryCount)
        assertTrue(personOnly.stats.kinds.none { it.kind == GlossaryKind.ALLUSION })
    }
}
