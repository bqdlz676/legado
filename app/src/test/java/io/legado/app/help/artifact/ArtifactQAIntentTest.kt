package io.legado.app.help.artifact

import io.legado.app.help.artifact.ArtifactQAIntent.QAResult
import io.legado.app.help.artifact.ArtifactQAIntent.QAIntent
import io.legado.app.help.artifact.ArtifactQAIntent.QAIntentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 名物问答意图解析纯 JVM 验收（只用 org.junit + JDK，不依赖 Android / Compose / 资源）。
 *
 * 覆盖六类问法主路径（出处 / 释义 / 关联 / 对比 / 统计 / 时序）、单实体与双实体对比、
 * 章范围 / 人物 / 类目三路限定、多意图并列、无法归类需澄清；边界：问句空、实体缺失、
 * 意图超上限、限定条件冲突、对比缺另一方、两次调用确定性。断言均可失败，无 `@Ignore`、
 * 无恒真断言。分工：只验问句到意图的规则解析；W136 扩词、W149 相近打分排序、问答面板
 * UI 均不在本测试范围，既有文件一律未改。
 */
class ArtifactQAIntentTest {

    /**
     * JUnit 4.13.2 的 [org.junit.Assert] 未提供 assertInstanceOf；本私有封装保持「类型断言 + 回传实例」
     * 语义，等价 JUnit5 `Assertions.assertInstanceOf`；调用点签名与原写法一致。
     */
    private fun <T> assertInstanceOf(expected: Class<T>, actual: Any?): T {
        org.junit.Assert.assertTrue(expected.isInstance(actual))
        @Suppress("UNCHECKED_CAST")
        return actual as T
    }

    /** 名物快照夹具：剑 / 戟为对比双实体，璧为未提及占位。 */
    private val artifacts = listOf("剑", "戟", "璧")

    /** 人物快照夹具：宝玉为人物限定词。 */
    private val persons = listOf("宝玉")

    /** 类目快照夹具：兵器为类目限定词。 */
    private val categories = listOf("兵器")

    /** 便捷解析入口：缺省注入三路快照，减少样板。 */
    private fun parse(question: String) =
        ArtifactQAIntent.parse(question, artifacts, persons, categories)

    /** 取单意图结论；非 Parsed 态直接让断言失败。 */
    private fun single(result: QAResult): QAIntent {
        assertInstanceOf(QAResult.Parsed::class.java, result)
        return (result as QAResult.Parsed).intent
    }

    @Test
    fun `问出处_剑出自哪一回_判PROVENANCE且实体为剑`() {
        val intent = single(parse("剑出自哪一回？"))

        assertEquals(QAIntentType.PROVENANCE, intent.type)
        assertEquals(listOf("剑"), intent.entities)
    }

    @Test
    fun `问释义_剑是什么_判DEFINITION`() {
        val intent = single(parse("剑是什么？"))

        assertEquals(QAIntentType.DEFINITION, intent.type)
        assertEquals(listOf("剑"), intent.entities)
    }

    @Test
    fun `问关联_剑和谁一起出现_判ASSOCIATION`() {
        val intent = single(parse("剑和谁一起出现？"))

        assertEquals(QAIntentType.ASSOCIATION, intent.type)
        assertEquals(listOf("剑"), intent.entities)
    }

    @Test
    fun `问对比_剑与戟有何不同_双实体COMPARISON`() {
        val intent = single(parse("剑与戟有何不同？"))

        assertEquals(QAIntentType.COMPARISON, intent.type)
        assertEquals(listOf("剑", "戟"), intent.entities)
    }

    @Test
    fun `问统计_剑出现几次_判COUNT`() {
        val intent = single(parse("剑出现几次？"))

        assertEquals(QAIntentType.COUNT, intent.type)
        assertEquals(listOf("剑"), intent.entities)
    }

    @Test
    fun `问时序_剑第几回出现_判TIMELINE而非统计`() {
        val intent = single(parse("剑第几回出现？"))

        assertEquals(QAIntentType.TIMELINE, intent.type)
        assertEquals(listOf("剑"), intent.entities)
    }

    @Test
    fun `单实体_释义意图实体清单恰一条`() {
        val intent = single(parse("剑指什么？"))

        assertEquals(1, intent.entities.size)
        assertEquals("剑", intent.entities.first())
    }

    @Test
    fun `双实体对比_实体按问句出现序保留两名`() {
        val intent = single(parse("戟与剑相比，差别何在？"))

        assertEquals(QAIntentType.COMPARISON, intent.type)
        // 问句先提戟后提剑，实体顺序不得被快照登记序改写。
        assertEquals(listOf("戟", "剑"), intent.entities)
    }

    @Test
    fun `限定章范围_第三回到第七回_区间入限定条件`() {
        val intent = single(parse("剑在第三回到第七回出现几次？"))

        assertEquals(QAIntentType.COUNT, intent.type)
        val range = intent.qualifiers.chapterRange
        assertEquals(3, range?.from)
        assertEquals(7, range?.to)
    }

    @Test
    fun `限定人物_宝玉身边的剑是什么_人物入限定条件`() {
        val intent = single(parse("宝玉身边的剑是什么？"))

        assertEquals(QAIntentType.DEFINITION, intent.type)
        assertEquals("宝玉", intent.qualifiers.person)
        assertEquals(listOf("剑"), intent.entities)
    }

    @Test
    fun `多意图并列_是什么且出现几次_落MultiIntent两条`() {
        val result = parse("剑是什么，出现几次？")

        assertInstanceOf(QAResult.MultiIntent::class.java, result)
        val multi = result as QAResult.MultiIntent
        assertEquals(2, multi.intents.size)
        assertEquals(QAIntentType.DEFINITION, multi.intents[0].type)
        assertEquals(QAIntentType.COUNT, multi.intents[1].type)
        assertTrue(multi.reason.isNotEmpty())
    }

    @Test
    fun `无法归类_天气问句_落NeedClarify并列六类候选`() {
        val result = parse("今天天气如何？")

        assertInstanceOf(QAResult.NeedClarify::class.java, result)
        val clarify = result as QAResult.NeedClarify
        assertEquals(QAIntentType.entries.size, clarify.candidates.size)
        assertTrue(clarify.reason.isNotEmpty())
    }

    @Test
    fun `问句空_纯空白_落InsufficientData拒绝`() {
        val result = ArtifactQAIntent.parse("   ", artifacts)

        assertInstanceOf(QAResult.InsufficientData::class.java, result)
        assertTrue((result as QAResult.InsufficientData).reason.isNotEmpty())
    }

    @Test
    fun `确定性_同问句两次调用结论逐字一致`() {
        val first = parse("剑与戟有何不同？")
        val second = parse("剑与戟有何不同？")

        assertEquals(first, second)
    }

    @Test
    fun `实体缺失_问法命中但快照未收录_落NeedClarify`() {
        val result = ArtifactQAIntent.parse("剑是什么？", listOf("戟"), persons, categories)

        assertInstanceOf(QAResult.NeedClarify::class.java, result)
        val clarify = result as QAResult.NeedClarify
        assertEquals(listOf(QAIntentType.DEFINITION), clarify.candidates)
        assertTrue(clarify.reason.contains("实体缺失"))
    }

    @Test
    fun `意图超上限_三类问法并列_落InsufficientData`() {
        val result = parse("剑是什么，出现几次，和谁一起出现？")

        assertInstanceOf(QAResult.InsufficientData::class.java, result)
        assertTrue((result as QAResult.InsufficientData).reason.contains("超上限"))
    }

    @Test
    fun `限定条件冲突_两条互斥单章_落InsufficientData`() {
        val result = parse("剑在第3回和第7回出现几次？")

        assertInstanceOf(QAResult.InsufficientData::class.java, result)
        assertTrue((result as QAResult.InsufficientData).reason.contains("冲突"))
    }

    @Test
    fun `对比缺另一方_快照仅剑_落NeedClarify仅对比候选`() {
        val result = ArtifactQAIntent.parse("剑与戟有何不同？", listOf("剑"), persons, categories)

        assertInstanceOf(QAResult.NeedClarify::class.java, result)
        val clarify = result as QAResult.NeedClarify
        assertEquals(listOf(QAIntentType.COMPARISON), clarify.candidates)
        assertTrue(clarify.reason.contains("缺另一方"))
    }

    @Test
    fun `限定类目_兵器类的剑_类目入限定条件`() {
        val intent = single(parse("属于兵器类的剑是什么？"))

        assertEquals("兵器", intent.qualifiers.category)
        assertNull(intent.qualifiers.person)
    }
}
