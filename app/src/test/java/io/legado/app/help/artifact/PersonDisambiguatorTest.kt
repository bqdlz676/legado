package io.legado.app.help.artifact

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 人物消歧纯 JVM 验收（只用 org.junit + 标准库）：本名字号 / 官称 / 亲属称谓 / 绰号归并，
 * 共现 / 阵营 / 亲属链三条排除证据，证据不足并列与缺项说明，主名频次 / 广度选取，
 * 空表 / 空白称谓 / 位置越界 / 窗口越界 / 阈值越界 / 候选上限 / 确定性等边界。
 * 既有 W57 [PersonProfileMerge]、W90 [KinshipAddressing] 契约只读参考，本测试不改既有文件。
 */
class PersonDisambiguatorTest {

    /**
     * JUnit 4.13.2 的 [org.junit.Assert] 未提供 assertInstanceOf；本私有封装保持「类型断言 + 回传实例」
     * 语义，等价 JUnit5 `Assertions.assertInstanceOf`；调用点签名与原写法一致。
     */
    private fun <T> assertInstanceOf(expected: Class<T>, actual: Any?): T {
        org.junit.Assert.assertTrue(expected.isInstance(actual))
        @Suppress("UNCHECKED_CAST")
        return actual as T
    }

    private fun occ(chapter: Int, paragraph: Int = 0) = Occurrence(chapter, paragraph)

    private fun app(
        label: String,
        kind: AppellationKind,
        vararg occurrences: Occurrence,
        camp: String? = null,
        year: Int? = null,
        father: String? = null,
    ) = PersonAppellation(label, kind, occurrences.toList(), camp, year, father)

    private fun merged(r: PersonDisambiguationResult) = r as PersonDisambiguationResult.Merged
    private fun disambiguated(r: PersonDisambiguationResult) = r as PersonDisambiguationResult.Disambiguated
    private fun insufficient(r: PersonDisambiguationResult) = r as PersonDisambiguationResult.InsufficientEvidence
    private fun noData(r: PersonDisambiguationResult) = r as PersonDisambiguationResult.InsufficientData

    @Test
    fun `本名字号归并为单一实体主名取本名`() {
        val result = PersonDisambiguator.resolve(
            listOf(
                app("苏轼", AppellationKind.NAME, occ(1, 0), occ(2, 0)),
                // 异称置于同章共现窗口（段距 ≤ coWindow=1）之外，避免被「同场并存」排除（KDoc 共现口径）。
                app("子瞻", AppellationKind.STYLE, occ(1, 3)),
                app("东坡居士", AppellationKind.COURTESY, occ(2, 3)),
            ),
        )
        assertInstanceOf(PersonDisambiguationResult.Merged::class.java, result)
        val entity = merged(result).entity
        assertEquals("苏轼", entity.mainName)
        assertEquals(AppellationKind.NAME, entity.mainKind)
        assertEquals(listOf("子瞻", "东坡居士"), entity.aliases.map { it.label })
    }

    @Test
    fun `官称与本名归并同一实体`() {
        val result = PersonDisambiguator.resolve(
            listOf(
                app("曹操", AppellationKind.NAME, occ(1, 0)),
                app("曹丞相", AppellationKind.OFFICE, occ(1, 2)),
            ),
        )
        assertInstanceOf(PersonDisambiguationResult.Merged::class.java, result)
        assertEquals("曹操", merged(result).entity.mainName)
        assertEquals(listOf("曹丞相"), merged(result).entity.aliases.map { it.label })
    }

    @Test
    fun `亲属称谓与本名归并同一实体`() {
        val result = PersonDisambiguator.resolve(
            listOf(
                app("贾政", AppellationKind.NAME, occ(1, 0)),
                app("父亲", AppellationKind.KINSHIP, occ(1, 3)),
            ),
        )
        assertInstanceOf(PersonDisambiguationResult.Merged::class.java, result)
        assertEquals("贾政", merged(result).entity.mainName)
        assertEquals(listOf("父亲"), merged(result).entity.aliases.map { it.label })
    }

    @Test
    fun `绰号与本名归并同一实体`() {
        val result = PersonDisambiguator.resolve(
            listOf(
                app("宋江", AppellationKind.NAME, occ(1, 0), occ(2, 0)),
                app("及时雨", AppellationKind.NICKNAME, occ(2, 3)),
            ),
        )
        assertInstanceOf(PersonDisambiguationResult.Merged::class.java, result)
        assertEquals("宋江", merged(result).entity.mainName)
        assertEquals(listOf("及时雨"), merged(result).entity.aliases.map { it.label })
    }

    @Test
    fun `同段共现排除同人拆为两簇`() {
        val result = PersonDisambiguator.resolve(
            listOf(
                app("刘备", AppellationKind.NAME, occ(1, 0)),
                app("刘玄德", AppellationKind.STYLE, occ(1, 0)),
            ),
        )
        assertInstanceOf(PersonDisambiguationResult.Disambiguated::class.java, result)
        val dis = disambiguated(result)
        assertEquals(2, dis.lists.size)
        assertTrue(dis.reason.any { it.contains("并存") })
    }

    @Test
    fun `敌对阵营同年活跃冲突排除两人`() {
        val result = PersonDisambiguator.resolve(
            listOf(
                app("张某", AppellationKind.NAME, occ(1, 0), camp = "魏", year = 208),
                app("张某", AppellationKind.NAME, occ(2, 0), camp = "吴", year = 208),
            ),
        )
        assertInstanceOf(PersonDisambiguationResult.Disambiguated::class.java, result)
        val dis = disambiguated(result)
        assertEquals(2, dis.lists.size)
        assertTrue(dis.reason.any { it.contains("阵营") })
    }

    @Test
    fun `父子归属亲属链矛盾排除两人`() {
        val result = PersonDisambiguator.resolve(
            listOf(
                app("阿斗", AppellationKind.NAME, occ(1, 0), father = "刘备"),
                app("阿斗", AppellationKind.NAME, occ(2, 0), father = "曹操"),
            ),
        )
        assertInstanceOf(PersonDisambiguationResult.Disambiguated::class.java, result)
        val dis = disambiguated(result)
        assertEquals(2, dis.lists.size)
        assertTrue(dis.reason.any { it.contains("亲属链") })
    }

    @Test
    fun `证据不足保留并列候选不强并`() {
        val result = PersonDisambiguator.resolve(
            listOf(
                app("甲", AppellationKind.NAME, occ(1, 0)),
                app("乙", AppellationKind.NAME, occ(2, 0)),
            ),
        )
        assertInstanceOf(PersonDisambiguationResult.InsufficientEvidence::class.java, result)
        val insufficient = insufficient(result)
        assertEquals(2, insufficient.candidates.size)
        assertEquals(listOf("甲"), insufficient.candidates[0].labels)
        assertEquals(listOf("乙"), insufficient.candidates[1].labels)
    }

    @Test
    fun `缺证据说明逐条列明缺失判据`() {
        val result = PersonDisambiguator.resolve(
            listOf(
                app("甲", AppellationKind.NAME, occ(1, 0)),
                app("乙", AppellationKind.NAME, occ(2, 0)),
            ),
        )
        assertInstanceOf(PersonDisambiguationResult.InsufficientEvidence::class.java, result)
        val missing = insufficient(result).missing
        assertTrue(missing.any { it.contains("共现") })
        assertTrue(missing.any { it.contains("阵营") })
        assertTrue(missing.any { it.contains("亲属链") })
        assertTrue(missing.any { it.contains("阈值") })
    }

    @Test
    fun `主名按出现频次高者选定`() {
        val result = PersonDisambiguator.resolve(
            listOf(
                app("武松", AppellationKind.NAME, occ(1, 0), occ(2, 0), occ(3, 0), occ(4, 0), occ(5, 0)),
                app("武二郎", AppellationKind.NICKNAME, occ(1, 3), occ(2, 3)),
            ),
        )
        assertInstanceOf(PersonDisambiguationResult.Merged::class.java, result)
        val entity = merged(result).entity
        assertEquals("武松", entity.mainName)
        assertEquals(5, entity.frequency)
    }

    @Test
    fun `频次并列主名按出现广度高者选定`() {
        val result = PersonDisambiguator.resolve(
            listOf(
                app("赵云", AppellationKind.NAME, occ(1, 0), occ(2, 0)),
                app("子龙", AppellationKind.STYLE, occ(1, 3), occ(3, 1), occ(4, 1)),
            ),
        )
        assertInstanceOf(PersonDisambiguationResult.Merged::class.java, result)
        val entity = merged(result).entity
        assertEquals("子龙", entity.mainName)
        assertEquals(3, entity.breadth)
    }

    @Test
    fun `称谓空白拒绝入档走数据不足`() {
        val result = PersonDisambiguator.resolve(
            listOf(app("  ", AppellationKind.NAME, occ(1, 0))),
        )
        assertInstanceOf(PersonDisambiguationResult.InsufficientData::class.java, result)
        assertTrue(noData(result).reason.contains("空白"))
    }

    @Test
    fun `归并证据阈值越界拒绝`() {
        val entries = listOf(
            app("甲", AppellationKind.NAME, occ(1, 0)),
            app("乙", AppellationKind.STYLE, occ(1, 1)),
        )
        val low = PersonDisambiguator.resolve(entries, minEvidence = 0)
        assertInstanceOf(PersonDisambiguationResult.InsufficientData::class.java, low)
        assertTrue(noData(low).reason.contains("阈值"))
        val high = PersonDisambiguator.resolve(entries, minEvidence = PersonDisambiguator.MAX_EVIDENCE + 1)
        assertInstanceOf(PersonDisambiguationResult.InsufficientData::class.java, high)
        assertTrue(noData(high).reason.contains("阈值"))
    }

    @Test
    fun `同输入两次解析结果确定性一致`() {
        val entries = listOf(
            app("苏轼", AppellationKind.NAME, occ(1, 0), occ(2, 0)),
            app("子瞻", AppellationKind.STYLE, occ(1, 1)),
            app("东坡居士", AppellationKind.COURTESY, occ(2, 1)),
        )
        val first = PersonDisambiguator.resolve(entries)
        val second = PersonDisambiguator.resolve(entries)
        assertEquals(first, second)
    }

    @Test
    fun `称谓表为空走数据不足`() {
        val result = PersonDisambiguator.resolve(emptyList())
        assertInstanceOf(PersonDisambiguationResult.InsufficientData::class.java, result)
        assertTrue(noData(result).reason.contains("为空"))
    }

    @Test
    fun `出现位置章段序越界拒绝`() {
        val result = PersonDisambiguator.resolve(
            listOf(app("甲", AppellationKind.NAME, occ(-1, 0))),
        )
        assertInstanceOf(PersonDisambiguationResult.InsufficientData::class.java, result)
        assertTrue(noData(result).reason.contains("越界"))
    }

    @Test
    fun `共现窗口非正整数拒绝`() {
        val entries = listOf(
            app("甲", AppellationKind.NAME, occ(1, 0)),
            app("乙", AppellationKind.STYLE, occ(1, 1)),
        )
        val result = PersonDisambiguator.resolve(entries, coWindow = 0)
        assertInstanceOf(PersonDisambiguationResult.InsufficientData::class.java, result)
        assertTrue(noData(result).reason.contains("窗口"))
    }

    @Test
    fun `候选超出并列上限截断并留总数说明`() {
        val entries = (1..PersonDisambiguator.MAX_OUTPUT_CANDIDATES + 1).map { index ->
            app("人物$index", AppellationKind.NAME, occ(index, 0))
        }
        val result = PersonDisambiguator.resolve(entries)
        assertInstanceOf(PersonDisambiguationResult.InsufficientEvidence::class.java, result)
        val insufficient = insufficient(result)
        assertEquals(PersonDisambiguator.MAX_OUTPUT_CANDIDATES, insufficient.candidates.size)
        assertTrue(insufficient.missing.any { it.contains("上限") })
    }
}
