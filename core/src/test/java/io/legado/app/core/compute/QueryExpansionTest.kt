package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QueryExpansion] 检索词扩展单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：原词权重最高、同义组、称谓变体、上位词、下位词、多关系并存、
 * 权重档位顺序、超上限按权重截断、来源关系可解释、空查询拒绝、词表空拒绝、上限 0 拒绝、
 * 权重越界拒绝、关系类型未知拒绝、外部归一注入生效、无匹配无扩展、确定性；每条用例标注
 * 「改坏哪条规则会让它红」。
 */
class QueryExpansionTest {

    /** 取 Expanded 分支清单；非 Expanded 态直接红，避免空断言。 */
    private fun expanded(result: ExpansionResult): List<ExpandedTerm> {
        assertTrue(result is ExpansionResult.Expanded)
        return (result as ExpansionResult.Expanded).terms
    }

    /** 取 PartiallyExpanded 分支；非该态直接红。 */
    private fun partially(result: ExpansionResult): ExpansionResult.PartiallyExpanded {
        assertTrue(result is ExpansionResult.PartiallyExpanded)
        return result as ExpansionResult.PartiallyExpanded
    }

    /** 取 NoExpansion 分支；非该态直接红。 */
    private fun noExpansion(result: ExpansionResult): ExpansionResult.NoExpansion {
        assertTrue(result is ExpansionResult.NoExpansion)
        return result as ExpansionResult.NoExpansion
    }

    /** 取 InsufficientData 分支；非该态直接红。 */
    private fun insufficient(result: ExpansionResult): ExpansionResult.InsufficientData {
        assertTrue(result is ExpansionResult.InsufficientData)
        return result as ExpansionResult.InsufficientData
    }

    @Test
    fun `原词权重恒为最高档并排在清单首位`() {
        // 红点：原词被降到同义档 / 排到扩展词之后，本断言拿到的首项关系或权重不符即红。
        val terms = expanded(QueryExpansion.expand("剑", QueryExpansion.SAMPLE_LEXICON))
        val original = terms.first()
        assertEquals(ExpansionRelation.ORIGINAL, original.relation)
        assertEquals(QueryExpansion.WEIGHT_ORIGINAL, original.weight, 0.0001f)
        assertTrue(terms.drop(1).all { it.weight < original.weight })
    }

    @Test
    fun `同义组扩展出同义互训词并标同义关系`() {
        // 红点：同义项未入清单 / 关系被错挂成上位或称谓，本断言红。
        val terms = expanded(QueryExpansion.expand("剑", QueryExpansion.SAMPLE_LEXICON))
        val synonyms = terms.filter { it.relation == ExpansionRelation.SYNONYM }
        assertEquals(listOf("宝剑", "长剑"), synonyms.map { it.term }.sorted())
        assertTrue(synonyms.all { it.weight == QueryExpansion.WEIGHT_SYNONYM })
    }

    @Test
    fun `称谓变体扩展出官称异称并标称谓变体关系`() {
        // 红点：称谓变体被并入同义档 / 关系标签丢失，本断言红。
        val terms = expanded(QueryExpansion.expand("丞相", QueryExpansion.SAMPLE_LEXICON))
        val variants = terms.filter { it.relation == ExpansionRelation.TITLE_VARIANT }
        assertEquals(listOf("相国"), variants.map { it.term })
        assertTrue(variants.all { it.weight == QueryExpansion.WEIGHT_TITLE_VARIANT })
    }

    @Test
    fun `上位词作为泛化类名入清单并标上位词关系`() {
        // 红点：上位词被挂成下位 / 同义，或泛化类名未入清单，本断言红。
        val terms = expanded(QueryExpansion.expand("剑", QueryExpansion.SAMPLE_LEXICON))
        val hypernyms = terms.filter { it.relation == ExpansionRelation.HYPERNYM }
        assertEquals(listOf("兵器"), hypernyms.map { it.term })
        assertTrue(hypernyms.all { it.weight == QueryExpansion.WEIGHT_HYPERNYM })
    }

    @Test
    fun `下位词作为具体子类入清单并标下位词关系`() {
        // 红点：下位词被挂成上位 / 同义，或子类未入清单，本断言红。
        val terms = expanded(QueryExpansion.expand("兵器", QueryExpansion.SAMPLE_LEXICON))
        val hyponyms = terms.filter { it.relation == ExpansionRelation.HYPONYM }
        assertEquals(listOf("剑", "戈", "戟"), hyponyms.map { it.term }.sorted())
        assertTrue(hyponyms.all { it.weight == QueryExpansion.WEIGHT_HYPONYM })
    }

    @Test
    fun `同一词头多关系并存各关系分别记账`() {
        // 红点：多关系被压成单一关系 / 某一路扩展整路丢失，本断言红。
        val terms = expanded(QueryExpansion.expand("剑", QueryExpansion.SAMPLE_LEXICON))
        val relations = terms.map { it.relation }.toSet()
        assertTrue(relations.contains(ExpansionRelation.SYNONYM))
        assertTrue(relations.contains(ExpansionRelation.NORMALIZED_VARIANT))
        assertTrue(relations.contains(ExpansionRelation.HYPERNYM))
        assertTrue(relations.contains(ExpansionRelation.ORIGINAL))
    }

    @Test
    fun `权重按档位降序排列同义高于下位`() {
        // 红点：档位权重被抹平 / 排序依赖输入顺序，同义与下位次序颠倒，本断言红。
        val terms = expanded(QueryExpansion.expand("兵器", QueryExpansion.SAMPLE_LEXICON))
        val weights = terms.map { it.weight }
        assertEquals(QueryExpansion.WEIGHT_ORIGINAL, weights.first(), 0.0001f)
        assertTrue(QueryExpansion.WEIGHT_SYNONYM > QueryExpansion.WEIGHT_HYPONYM)
        weights.zipWithNext { a, b -> assertTrue(a >= b) }
    }

    @Test
    fun `超上限按权重截断丢弃项整体记账`() {
        // 红点：截断静默丢弃不报 skipped，或保留条数不等于上限，本断言红。
        val partial = partially(
            QueryExpansion.expand("剑", QueryExpansion.SAMPLE_LEXICON, maxTerms = 2),
        )
        assertEquals(2, partial.terms.size)
        assertEquals(3, partial.skipped.size)
        assertTrue(partial.reason.contains("2"))
        assertTrue(partial.reason.contains("3"))
        // 被丢弃项权重不得高于保留项权重：截断确为按权重而非按输入顺序。
        val keptMin = partial.terms.minOf { it.weight }
        val skippedMax = partial.skipped.maxOf { it.weight }
        assertTrue(keptMin >= skippedMax)
    }

    @Test
    fun `每条扩展词记录来源关系与可回读依据`() {
        // 红点：来源注记被删空 / 关系字段丢失，上层无法解释「这条词凭什么扩出来」，本断言红。
        val terms = expanded(QueryExpansion.expand("剑", QueryExpansion.SAMPLE_LEXICON))
        assertTrue(terms.all { it.source.isNotBlank() })
        val synonym = terms.first { it.relation == ExpansionRelation.SYNONYM }
        assertTrue(synonym.source.contains("同义"))
        assertTrue(synonym.source.contains("剑"))
    }

    @Test
    fun `空查询走 NoExpansion 不扫词表`() {
        // 红点：空串被压成空 Expanded 清单 / 走数据不足分支，上层空态分支收不到无扩展信号，本断言红。
        val result = noExpansion(QueryExpansion.expand("   ", QueryExpansion.SAMPLE_LEXICON))
        assertTrue(result.reason.contains("空"))
        assertEquals("   ", result.query)
    }

    @Test
    fun `词表为空走 InsufficientData`() {
        // 红点：空词表被压成 NoExpansion 空清单，未灌库与查不到无法区分，本断言红。
        val bad = insufficient(QueryExpansion.expand("剑", emptyList()))
        assertTrue(bad.reason.contains("词表"))
    }

    @Test
    fun `上限小于等于 0 走 InsufficientData`() {
        // 红点：maxTerms ≤ 0 被静默按默认上限兜底，本断言拿到有效态即红。
        val zero = insufficient(QueryExpansion.expand("剑", QueryExpansion.SAMPLE_LEXICON, maxTerms = 0))
        assertTrue(zero.reason.contains("maxTerms=0"))
        val neg = insufficient(QueryExpansion.expand("剑", QueryExpansion.SAMPLE_LEXICON, maxTerms = -3))
        assertTrue(neg.reason.contains("maxTerms=-3"))
    }

    @Test
    fun `两次调用清单词形权重来源完全一致确定性`() {
        // 红点：排序依赖哈希遍历序 / 输入顺序，两次调用次序或权重不一致，本断言红。
        val first = expanded(QueryExpansion.expand("剑", QueryExpansion.SAMPLE_LEXICON))
        val second = expanded(QueryExpansion.expand("剑", QueryExpansion.SAMPLE_LEXICON))
        assertEquals(first.map { it.term }, second.map { it.term })
        assertEquals(first.map { it.weight }, second.map { it.weight })
        assertEquals(first.map { it.source }, second.map { it.source })
    }

    @Test
    fun `负权重与超上界权重走 InsufficientData`() {
        // 红点：越界权重被静默夹取到 0 / 1 后进清单，本断言拿到有效态即红。
        val negative = listOf(
            ExpansionSeed("剑", listOf(TaggedExpansion("宝剑", "同义", weightOverride = -0.2f))),
        )
        val badNeg = insufficient(QueryExpansion.expand("剑", negative))
        assertTrue(badNeg.reason.contains("权重越界"))

        val over = listOf(
            ExpansionSeed("剑", listOf(TaggedExpansion("宝剑", "同义", weightOverride = 1.2f))),
        )
        val badOver = insufficient(QueryExpansion.expand("剑", over))
        assertTrue(badOver.reason.contains("权重越界"))
    }

    @Test
    fun `关系类型未知走 InsufficientData 不猜默认关系`() {
        // 红点：未知标签被兜底挂成同义 / 原词，坏词表混进有效清单，本断言红。
        val unknown = listOf(
            ExpansionSeed("剑", listOf(TaggedExpansion("宝剑", "近义"))),
        )
        val bad = insufficient(QueryExpansion.expand("剑", unknown))
        assertTrue(bad.reason.contains("关系类型未知"))
        assertTrue(bad.reason.contains("近义"))
    }

    @Test
    fun `外部归一回调命中繁体词头本件不重复实现字形映射`() {
        // 红点：本件内置繁简映射 / 忽略注入回调，繁体查询匹配不到正词头，本断言红。
        val lexicon = listOf(
            ExpansionSeed("剑", listOf(TaggedExpansion("宝剑", "同义"))),
        )
        // 上层注入既有归一口径：劍 → 剑；本件只消费归一结果，不自带字表。
        val terms = expanded(
            QueryExpansion.expand(
                query = "劍",
                lexicon = lexicon,
                normalize = { it.trim().replace("劍", "剑") },
            ),
        )
        assertEquals("劍", terms.first().term)
        assertTrue(terms.any { it.term == "宝剑" })
    }

    @Test
    fun `词表未登记词头走 NoExpansion`() {
        // 红点：查不到的词被造占位扩展词 / 走数据不足分支，本断言红。
        val result = noExpansion(QueryExpansion.expand("麒麟", QueryExpansion.SAMPLE_LEXICON))
        assertTrue(result.reason.contains("未登记"))
        assertEquals("麒麟", result.query)
    }

    @Test
    fun `空白扩展项走 InsufficientData 不静默跳过`() {
        // 红点：空白扩展项被静默剔除后其余项出有效清单，坏数据无定位原因，本断言红。
        val blankTerm = listOf(
            ExpansionSeed("剑", listOf(TaggedExpansion("   ", "同义"))),
        )
        val bad = insufficient(QueryExpansion.expand("剑", blankTerm))
        assertTrue(bad.reason.contains("空白扩展项"))
    }
}
