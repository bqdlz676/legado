package io.legado.app.core.reading.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 音注反查与异文取串单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：同字多读音按注家分组、反切体例识别；异文按 `book + line` 取到对应
 * 原文串 / 异文串；非本类条目不进派生索引。改坏分组键或锚点映射会让对应用例红。
 */
class PhoneticVariantIndexTest {

    /** 夹具沿用主索引口径：元在甲书、丙注本各一音注；甲书六行一异文，乙书一三四行一异文。 */
    private val baseText = """
        entry	chapter	lemma	gloss	type	book	line	confidence
        nt-a-001	一	一	惟初太始	训诂	甲书	5	high
        nt-a-003	一	元	愚袁切	音注	甲书	6	medium
        nt-a-007	一	元	虞袁切	音注	丙注本	6	medium
        nt-a-004	一	元	丂	异文	甲书	6	low
        nt-a-006	田赋考	粟	黄金一斤易粟一斛	异文	乙书	134	medium
    """.trimIndent()

    private fun index(): NoteIndex =
        NoteIndex.build(listOf("nt-a.tsv"), load = { _ -> baseText.lineSequence() })

    /** ⑦ 音注反查同字多音分组：两读音归两个注家，反切体例识别正确。 */
    @Test
    fun `phonetic reverse groups multiple readings by source`() {
        val phonetic = PhoneticIndex.from(index().allAnchors())
        val readings = phonetic.reverse("元")
        assertEquals(2, readings.size)
        val bySource = phonetic.bySource("元")
        assertEquals(setOf("甲书", "丙注本"), bySource.keys)
        assertEquals("愚袁切", bySource.getValue("甲书").single().reading)
        assertEquals("虞袁切", bySource.getValue("丙注本").single().reading)
        assertTrue(readings.all { it.scheme == PhoneticScheme.FANQIE })
        assertTrue(phonetic.reverse("不存在的字").isEmpty())
    }

    /** ⑧ 异文按行取到对应串：原文串 / 异文串 / 出注本与锚点行对齐。 */
    @Test
    fun `variant fetched by book and line`() {
        val variant = VariantIndex.from(index().allAnchors())

        val jia = variant.variantsOf("甲书", 6).single()
        assertEquals("元", jia.original)
        assertEquals("丂", jia.variant)
        assertEquals("甲书", jia.source)

        val yi = variant.variantsOf("乙书", 134).single()
        assertEquals("粟", yi.original)
        assertEquals("黄金一斤易粟一斛", yi.variant)

        assertTrue(variant.variantsOf("甲书", 134).isEmpty())
        assertTrue(variant.variantsOf("乙书", 6).isEmpty())
    }
}
