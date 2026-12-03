package io.legado.app.help.artifact

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 名物条目「关联推理 + 同名消歧」纯 JVM 验收（只用 org.junit + java.*，不依赖 Android / Compose / 资源）。
 * 覆盖四态：Inferred 主路径（同指出处 / 上下位类目层 / 共现段落 / 引证方向 / 别名互含 / 强度排序）；
 * Ambiguous（二义保留候选、三义并列、出处矛盾、候选截断报数）；Unrelated；InsufficientData。
 * 既有 W08 / W19 / W25 契约只读引用，本测试不改既有文件。
 */
class ArtifactRelationInferenceTest {

    /**
     * JUnit 4.13.2 的 [org.junit.Assert] 未提供 assertInstanceOf；本私有封装保持「类型断言 + 回传实例」
     * 语义，等价 JUnit5 `Assertions.assertInstanceOf`；调用点签名与原写法一致。
     */
    private fun <T> assertInstanceOf(expected: Class<T>, actual: Any?): T {
        org.junit.Assert.assertTrue(expected.isInstance(actual))
        @Suppress("UNCHECKED_CAST")
        return actual as T
    }

    private fun source(book: String, chapter: String) = ArtifactSourceRef(book, chapter)

    private fun entry(
        name: String,
        aliases: List<String> = emptyList(),
        taxonomy: ArtifactTaxonomy? = null,
        chain: List<ArtifactTaxonomy> = emptyList(),
        sources: List<ArtifactSourceRef> = emptyList(),
        paragraphs: List<String> = emptyList(),
        referenced: List<String> = emptyList(),
    ) = ArtifactRelationEntry(name, aliases, taxonomy, chain, sources, paragraphs, referenced)

    private fun inferred(r: ArtifactRelationResult) = r as ArtifactRelationResult.Inferred

    private fun ambiguous(r: ArtifactRelationResult) = r as ArtifactRelationResult.Ambiguous

    @Test
    fun `共享出处重合判同指且证据回读出处书名`() {
        val a = entry("赤兔马", sources = listOf(source("《三国志》", "卷七")))
        val b = entry("赤兔", sources = listOf(source("《三国志》", "卷七")))

        val result = ArtifactRelationInference.infer(a, b)

        assertInstanceOf(ArtifactRelationResult.Inferred::class.java, result)
        val sameRef = inferred(result).relations.first { it.kind == RelationKind.SAME_REF }
        assertTrue(sameRef.evidence.any { it.note.contains("三国志") })
    }

    @Test
    fun `类目链前缀推出上下位且方向为A上位B`() {
        val a = entry("草木总目", taxonomy = ArtifactTaxonomy.PLANT, chain = listOf(ArtifactTaxonomy.PLANT))
        val b = entry(
            "当归",
            taxonomy = ArtifactTaxonomy.MEDICINE,
            chain = listOf(ArtifactTaxonomy.PLANT, ArtifactTaxonomy.MEDICINE),
        )

        val result = ArtifactRelationInference.infer(a, b)

        assertInstanceOf(ArtifactRelationResult.Inferred::class.java, result)
        val hypernym = inferred(result).relations.first { it.kind == RelationKind.HYPERNYM }
        assertEquals(RelationDirection.A_TO_B, hypernym.direction)
    }

    @Test
    fun `共现段落重合判共现并回读段落标识`() {
        val a = entry("铜雀台", paragraphs = listOf("魏书·卷一·第12段"))
        val b = entry("曹操", paragraphs = listOf("魏书·卷一·第12段", "魏书·卷一·第15段"))

        val result = ArtifactRelationInference.infer(a, b)

        assertInstanceOf(ArtifactRelationResult.Inferred::class.java, result)
        val co = inferred(result).relations.first { it.kind == RelationKind.CO_OCCURRENCE }
        assertTrue(co.evidence.any { it.note.contains("第12段") })
    }

    @Test
    fun `引证方向按referencedNames判读为A指向B`() {
        val a = entry("嵇康", referenced = listOf("广陵散"))
        val b = entry("广陵散", taxonomy = ArtifactTaxonomy.INSTRUMENT)

        val result = ArtifactRelationInference.infer(a, b)

        assertInstanceOf(ArtifactRelationResult.Inferred::class.java, result)
        val citation = inferred(result).relations.first { it.kind == RelationKind.CITATION }
        assertEquals(RelationDirection.A_TO_B, citation.direction)
    }

    @Test
    fun `同名二义消歧唯一命中走Inferred并回读胜者出处`() {
        val anchor = entry("东皇", sources = listOf(source("《楚辞》", "九歌·东皇太一")))
        val strong = entry(
            "东皇太一",
            aliases = listOf("东皇"),
            sources = listOf(source("《楚辞》", "九歌·东皇太一")),
        )
        val weak = entry("东皇", sources = listOf(source("《山海经》", "西山经")))

        val result = ArtifactRelationInference.disambiguate(anchor, listOf(strong, weak))

        assertInstanceOf(ArtifactRelationResult.Inferred::class.java, result)
        assertTrue(inferred(result).relations.first().evidence.any { it.note.contains("楚辞") })
    }

    @Test
    fun `同名三义并列走Ambiguous且三个候选全部保留报数`() {
        val anchor = entry("干将")
        val candidates = listOf(entry("干将"), entry("干将"), entry("干将"))

        val result = ArtifactRelationInference.disambiguate(anchor, candidates)

        assertInstanceOf(ArtifactRelationResult.Ambiguous::class.java, result)
        val ambiguous = ambiguous(result)
        assertEquals(3, ambiguous.totalCandidateCount)
        assertEquals(3, ambiguous.candidates.size)
    }

    @Test
    fun `无任何共同证据判Unrelated`() {
        val a = entry("龙门", taxonomy = ArtifactTaxonomy.PLACE)
        val b = entry("麒麟", taxonomy = ArtifactTaxonomy.ANIMAL, sources = listOf(source("《山海经》", "西次三经")))

        val result = ArtifactRelationInference.infer(a, b)

        assertInstanceOf(ArtifactRelationResult.Unrelated::class.java, result)
    }

    @Test
    fun `空别名不参与同指判定但共享出处仍成立`() {
        val a = entry("赤兔马", sources = listOf(source("《三国志》", "卷七")))
        val b = entry("赤兔", sources = listOf(source("《三国志》", "卷七")))

        val result = ArtifactRelationInference.infer(a, b)

        assertInstanceOf(ArtifactRelationResult.Inferred::class.java, result)
        val notes = inferred(result).evidence.map { it.note }
        assertTrue(notes.any { it.contains("别名集为空") })
        assertTrue(inferred(result).relations.any { it.kind == RelationKind.SAME_REF })
    }

    @Test
    fun `类目未知跳过上下位分支仅保留共现关联`() {
        val a = entry("铜雀台", taxonomy = null, paragraphs = listOf("魏书·卷一·第12段"))
        val b = entry("曹操", taxonomy = ArtifactTaxonomy.PERSON, paragraphs = listOf("魏书·卷一·第12段"))

        val result = ArtifactRelationInference.infer(a, b)

        assertInstanceOf(ArtifactRelationResult.Inferred::class.java, result)
        val relations = inferred(result).relations
        assertTrue(relations.none { it.kind == RelationKind.HYPERNYM })
        assertTrue(relations.any { it.kind == RelationKind.CO_OCCURRENCE })
        assertTrue(inferred(result).evidence.any { it.note.contains("类目未知") })
    }

    @Test
    fun `出处互相矛盾走Ambiguous并给出候选与矛盾理由`() {
        val a = entry("洛神", taxonomy = ArtifactTaxonomy.PERSON, sources = listOf(source("《洛神赋》", "序")))
        val b = entry("洛神", taxonomy = ArtifactTaxonomy.PLACE, sources = listOf(source("《水经注》", "洛水")))

        val result = ArtifactRelationInference.infer(a, b)

        assertInstanceOf(ArtifactRelationResult.Ambiguous::class.java, result)
        val ambiguous = ambiguous(result)
        assertEquals(1, ambiguous.candidates.size)
        assertTrue(ambiguous.reasons.any { it.contains("矛盾") })
    }

    @Test
    fun `消歧确定性：唯一胜者落Inferred且带回出处与段落证据`() {
        val anchor = entry("东皇", sources = listOf(source("《楚辞》", "九歌")), paragraphs = listOf("p-01"))
        val winner = entry(
            "东皇太一",
            aliases = listOf("东皇"),
            sources = listOf(source("《楚辞》", "九歌")),
            paragraphs = listOf("p-01"),
        )
        val runnerUp = entry("东皇", paragraphs = listOf("p-01"))

        val result = ArtifactRelationInference.disambiguate(anchor, listOf(runnerUp, winner))

        assertInstanceOf(ArtifactRelationResult.Inferred::class.java, result)
        val evidence = inferred(result).evidence
        assertTrue(evidence.any { it.note.contains("共享出处") })
        assertTrue(evidence.any { it.note.contains("共现段落") })
    }

    @Test
    fun `证据强度按分数降序排列`() {
        val a = entry("铜雀台", sources = listOf(source("《魏书》", "卷一")), paragraphs = listOf("p-01"))
        val b = entry("曹操", sources = listOf(source("《魏书》", "卷一")), paragraphs = listOf("p-01"))

        val result = ArtifactRelationInference.infer(a, b)

        assertInstanceOf(ArtifactRelationResult.Inferred::class.java, result)
        val scores = inferred(result).evidence.filter { it.score > 0 }.map { it.score }
        assertTrue(scores.size >= 2)
        for (i in 1 until scores.size) assertTrue(scores[i - 1] >= scores[i])
    }

    @Test
    fun `候选超上限截断清单并报出候选总数`() {
        val anchor = entry("同名剑")
        val candidates = (1..5).map { entry("同名剑", aliases = listOf("别称$it")) }

        val result = ArtifactRelationInference.disambiguate(anchor, candidates)

        assertInstanceOf(ArtifactRelationResult.Ambiguous::class.java, result)
        val ambiguous = ambiguous(result)
        assertEquals(5, ambiguous.totalCandidateCount)
        assertEquals(ArtifactRelationInference.MAX_AMBIGUOUS_CANDIDATES, ambiguous.candidates.size)
    }

    @Test
    fun `别名互含判同指命中串原样回读`() {
        val a = entry("赤兔马", aliases = listOf("赤兔"))
        val b = entry("赤兔")

        val result = ArtifactRelationInference.infer(a, b)

        assertInstanceOf(ArtifactRelationResult.Inferred::class.java, result)
        val sameRef = inferred(result).relations.first { it.kind == RelationKind.SAME_REF }
        assertTrue(sameRef.evidence.any { it.note.contains("赤兔") })
    }

    @Test
    fun `候选池为空走InsufficientData而非Unrelated`() {
        val result = ArtifactRelationInference.disambiguate(entry("东皇"), emptyList())

        assertInstanceOf(ArtifactRelationResult.InsufficientData::class.java, result)
        assertTrue((result as ArtifactRelationResult.InsufficientData).reason.contains("候选池为空"))
    }

    @Test
    fun `条目正名为空走InsufficientData`() {
        val result = ArtifactRelationInference.infer(entry("  "), entry("麒麟"))

        assertInstanceOf(ArtifactRelationResult.InsufficientData::class.java, result)
        assertTrue((result as ArtifactRelationResult.InsufficientData).reason.contains("正名"))
    }
}
