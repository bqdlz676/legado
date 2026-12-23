package io.legado.app.help.artifact

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 名物「输入建议与纠错」纯 JVM 验收（只用 org.junit + JDK，不依赖 Android / Compose / 资源）。
 *
 * 覆盖四态：Suggested 主路径（正名前缀 / 别名前缀 / 异体字归一 / 繁简归一 / 流行度排序 /
 * 类目权重 / 纠错附带）；CorrectedOnly（阈值内纠错、距离回读）；None（三路皆无、空输入）；
 * InsufficientData（超长输入 / 候选池空 / 阈值越界 / 条目残缺）。W08 类目表只读引用，
 * 本测试不改既有契约。
 */
class ArtifactSuggestContractTest {

    /**
     * JUnit 4.13.2 的 [org.junit.Assert] 未提供 assertInstanceOf；本私有封装保持「类型断言 + 回传实例」
     * 语义，等价 JUnit5 `Assertions.assertInstanceOf`；调用点签名与原写法一致。
     */
    private fun <T> assertInstanceOf(expected: Class<T>, actual: Any?): T {
        org.junit.Assert.assertTrue(expected.isInstance(actual))
        @Suppress("UNCHECKED_CAST")
        return actual as T
    }

    private fun entry(
        id: String,
        name: String,
        aliases: List<String> = emptyList(),
        taxonomy: ArtifactTaxonomy? = null,
        popularity: Int = 0,
    ) = SuggestEntry(id, name, aliases, taxonomy, popularity)

    private fun suggested(r: ArtifactSuggestResult) = r as ArtifactSuggestResult.Suggested

    private fun correctedOnly(r: ArtifactSuggestResult) = r as ArtifactSuggestResult.CorrectedOnly

    @Test
    fun `正名前缀命中进Suggested且途径为PRIMARY_PREFIX`() {
        val entries = listOf(entry("e1", "桃花", taxonomy = ArtifactTaxonomy.PLANT, popularity = 5))

        val result = ArtifactSuggestContract.suggest("桃", entries)

        assertInstanceOf(ArtifactSuggestResult.Suggested::class.java, result)
        val items = suggested(result).items
        assertEquals(1, items.size)
        assertEquals("e1", items.first().entryId)
        assertEquals(SuggestMatchKind.PRIMARY_PREFIX, items.first().kind)
    }

    @Test
    fun `别名前缀命中进Suggested且途径为ALIAS_PREFIX`() {
        val entries = listOf(
            entry("e1", "蔷薇", aliases = listOf("刺玫"), taxonomy = ArtifactTaxonomy.PLANT),
        )

        val result = ArtifactSuggestContract.suggest("刺", entries)

        assertInstanceOf(ArtifactSuggestResult.Suggested::class.java, result)
        val items = suggested(result).items
        assertEquals("刺玫", items.first().displayName)
        assertEquals(SuggestMatchKind.ALIAS_PREFIX, items.first().kind)
    }

    @Test
    fun `异体字归一后命中正名途径为NORMALIZED`() {
        val entries = listOf(entry("e1", "华峰", taxonomy = ArtifactTaxonomy.PLACE))

        val result = ArtifactSuggestContract.suggest("华峯", entries)

        assertInstanceOf(ArtifactSuggestResult.Suggested::class.java, result)
        val item = suggested(result).items.first()
        assertEquals(SuggestMatchKind.NORMALIZED, item.kind)
        assertEquals("华峰", item.displayName)
    }

    @Test
    fun `繁简归一后命中别名途径为NORMALIZED`() {
        val entries = listOf(
            entry("e1", "龙凤钗", aliases = listOf("龙凤"), taxonomy = ArtifactTaxonomy.TEXTILE),
        )

        val result = ArtifactSuggestContract.suggest("龍鳳", entries)

        assertInstanceOf(ArtifactSuggestResult.Suggested::class.java, result)
        val item = suggested(result).items.first()
        assertEquals(SuggestMatchKind.NORMALIZED, item.kind)
        assertEquals("龙凤", item.displayName)
    }

    @Test
    fun `同途径同类目流行度高者排在前`() {
        val entries = listOf(
            entry("e1", "海棠花", taxonomy = ArtifactTaxonomy.PLANT, popularity = 10),
            entry("e2", "海棠枝", taxonomy = ArtifactTaxonomy.PLANT, popularity = 30),
        )

        val result = ArtifactSuggestContract.suggest("海棠", entries)

        assertInstanceOf(ArtifactSuggestResult.Suggested::class.java, result)
        val ids = suggested(result).items.map { it.entryId }
        assertEquals(listOf("e2", "e1"), ids)
    }

    @Test
    fun `同流行度类目权重高的类目排在前`() {
        // 人物权重 1.2 > 名酒权重 0.8；流行度与命中途径相同，类目权重拉开次序。
        val entries = listOf(
            entry("e1", "孔明", taxonomy = ArtifactTaxonomy.PERSON, popularity = 20),
            entry("e2", "孔府家酒", taxonomy = ArtifactTaxonomy.WINE, popularity = 20),
        )

        val result = ArtifactSuggestContract.suggest("孔", entries)

        assertInstanceOf(ArtifactSuggestResult.Suggested::class.java, result)
        val ids = suggested(result).items.map { it.entryId }
        assertEquals(listOf("e1", "e2"), ids)
    }

    @Test
    fun `类目未知条目按中性权重不获类目加成`() {
        // 类目 null 走中性权重 1.0：分 = 正名底分 3.0 + 1.0 × 流行度 20 = 23.0；
        // 同流行度的人物类目（1.2）得分更高，反证未知类目未被错挂加成。
        val unknown = entry("e1", "孔乙", taxonomy = null, popularity = 20)
        val known = entry("e2", "孔明", taxonomy = ArtifactTaxonomy.PERSON, popularity = 20)

        val result = ArtifactSuggestContract.suggest("孔", listOf(unknown, known))

        assertInstanceOf(ArtifactSuggestResult.Suggested::class.java, result)
        val unknownItem = suggested(result).items.first { it.entryId == "e1" }
        assertEquals(23.0, unknownItem.score, 0.0001)
        val knownItem = suggested(result).items.first { it.entryId == "e2" }
        assertTrue("类目已知条目得分应高于中性权重条目", knownItem.score > unknownItem.score)
    }

    @Test
    fun `单字拼错落在阈值内出CorrectedOnly并回读编辑距离`() {
        val entries = listOf(entry("e1", "桃花", taxonomy = ArtifactTaxonomy.PLANT))

        val result = ArtifactSuggestContract.suggest("桃华", entries)

        assertInstanceOf(ArtifactSuggestResult.CorrectedOnly::class.java, result)
        val correction = correctedOnly(result).correction
        assertEquals("e1", correction.entryId)
        assertEquals(SuggestMatchKind.FUZZY, correction.kind)
        assertEquals(1, correction.editDistance)
        assertTrue(correctedOnly(result).reason.contains("编辑距离 1"))
    }

    @Test
    fun `拼错距离超阈值无候选走None`() {
        val entries = listOf(entry("e1", "桃花", taxonomy = ArtifactTaxonomy.PLANT))

        val result = ArtifactSuggestContract.suggest("玄武阙", entries)

        assertInstanceOf(ArtifactSuggestResult.None::class.java, result)
        assertEquals("玄武阙", (result as ArtifactSuggestResult.None).query)
    }

    @Test
    fun `空输入走None且原始查询回读`() {
        val entries = listOf(entry("e1", "桃花"))

        val blank = ArtifactSuggestContract.suggest("   ", entries)
        val empty = ArtifactSuggestContract.suggest("", entries)

        assertInstanceOf(ArtifactSuggestResult.None::class.java, blank)
        assertInstanceOf(ArtifactSuggestResult.None::class.java, empty)
        assertEquals("   ", (blank as ArtifactSuggestResult.None).query)
        assertEquals("", (empty as ArtifactSuggestResult.None).query)
    }

    @Test
    fun `超长输入走InsufficientData并带长度原因`() {
        val entries = listOf(entry("e1", "桃花"))
        val longQuery = "桃".repeat(ArtifactSuggestContract.MAX_QUERY_LENGTH + 1)

        val result = ArtifactSuggestContract.suggest(longQuery, entries)

        assertInstanceOf(ArtifactSuggestResult.InsufficientData::class.java, result)
        assertTrue((result as ArtifactSuggestResult.InsufficientData).reason.contains("超长"))
    }

    @Test
    fun `候选池空走InsufficientData`() {
        val result = ArtifactSuggestContract.suggest("桃", emptyList())

        assertInstanceOf(ArtifactSuggestResult.InsufficientData::class.java, result)
        assertTrue((result as ArtifactSuggestResult.InsufficientData).reason.contains("候选池为空"))
    }

    @Test
    fun `编辑距离阈值为负走InsufficientData`() {
        val entries = listOf(entry("e1", "桃花"))

        val result = ArtifactSuggestContract.suggest("桃", entries, editDistanceThreshold = -1)

        assertInstanceOf(ArtifactSuggestResult.InsufficientData::class.java, result)
        assertTrue((result as ArtifactSuggestResult.InsufficientData).reason.contains("阈值越界"))
    }

    @Test
    fun `编辑距离阈值超上界走InsufficientData`() {
        val entries = listOf(entry("e1", "桃花"))

        val result = ArtifactSuggestContract.suggest(
            "桃",
            entries,
            editDistanceThreshold = ArtifactSuggestContract.MAX_EDIT_DISTANCE_THRESHOLD + 1,
        )

        assertInstanceOf(ArtifactSuggestResult.InsufficientData::class.java, result)
        assertTrue((result as ArtifactSuggestResult.InsufficientData).reason.contains("阈值越界"))
    }

    @Test
    fun `同输入两次调用结果顺序与条目完全一致确定性`() {
        val entries = listOf(
            entry("e1", "海棠花", taxonomy = ArtifactTaxonomy.PLANT, popularity = 10),
            entry("e2", "海棠枝", taxonomy = ArtifactTaxonomy.PLANT, popularity = 30),
            entry("e3", "海棠果", taxonomy = ArtifactTaxonomy.PLANT, popularity = 20),
        )

        val first = ArtifactSuggestContract.suggest("海棠", entries)
        val second = ArtifactSuggestContract.suggest("海棠", entries)

        assertInstanceOf(ArtifactSuggestResult.Suggested::class.java, first)
        assertInstanceOf(ArtifactSuggestResult.Suggested::class.java, second)
        assertEquals(suggested(first).items.map { it.entryId }, suggested(second).items.map { it.entryId })
        assertEquals(suggested(first).items.map { it.score }, suggested(second).items.map { it.score })
    }

    @Test
    fun `Suggested附带最优纠错候选且直连项排在建议清单`() {
        val entries = listOf(
            entry("e1", "海棠花", taxonomy = ArtifactTaxonomy.PLANT, popularity = 10),
            entry("e2", "海堂", taxonomy = ArtifactTaxonomy.PLANT, popularity = 10),
        )

        // 「棠 → 堂」单字替换编辑距离 1（阈值内），挂最优纠错候选；直连项 e1 仍在建议清单。
        val result = ArtifactSuggestContract.suggest("海棠", entries)

        assertInstanceOf(ArtifactSuggestResult.Suggested::class.java, result)
        val suggestedResult = suggested(result)
        assertEquals(listOf("e1"), suggestedResult.items.map { it.entryId })
        val corrected = suggestedResult.corrected
        assertTrue(corrected != null)
        assertEquals("e2", corrected!!.entryId)
        assertEquals(SuggestMatchKind.FUZZY, corrected.kind)
        assertEquals(1, corrected.editDistance)
    }

    @Test
    fun `条目正名空白走InsufficientData不按空名兜底`() {
        val entries = listOf(entry("e1", "   "))

        val result = ArtifactSuggestContract.suggest("桃", entries)

        assertInstanceOf(ArtifactSuggestResult.InsufficientData::class.java, result)
        assertTrue((result as ArtifactSuggestResult.InsufficientData).reason.contains("条目残缺"))
    }

    @Test
    fun `无直连无阈值内纠错时corrected为null`() {
        val entries = listOf(entry("e1", "海棠花", taxonomy = ArtifactTaxonomy.PLANT))

        val result = ArtifactSuggestContract.suggest("海棠", entries)

        assertInstanceOf(ArtifactSuggestResult.Suggested::class.java, result)
        assertNull(suggested(result).corrected)
    }
}
