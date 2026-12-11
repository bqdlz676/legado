package io.legado.app.help.artifact

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 人物档案「多源合并 + 冲突标注」纯 JVM 验收（只用 org.junit + java.*，不依赖 Android / Compose / 资源）。
 * 覆盖四态：Merged（单源、双源互补、字段冲突留痕、籍贯一致、关系并集、确定性）；
 * Ambiguous（籍贯矛盾判两人、同名三义）；PartialMerged（生卒缺失、残缺降级）；
 * InsufficientData（空来源、字段全空、来源标识空白）。既有 W43 / W25 契约只读引用，本测试不改既有文件。
 */
class PersonProfileMergeTest {

    /**
     * JUnit 4.13.2 的 [org.junit.Assert] 未提供 assertInstanceOf；本私有封装保持「类型断言 + 回传实例」
     * 语义，等价 JUnit5 `Assertions.assertInstanceOf`；调用点签名与原写法一致。
     */
    private fun <T> assertInstanceOf(expected: Class<T>, actual: Any?): T {
        org.junit.Assert.assertTrue(expected.isInstance(actual))
        @Suppress("UNCHECKED_CAST")
        return actual as T
    }

    /** 残缺快照构造器：只填被测试的字段，其余留空。 */
    private fun source(
        sourceId: String,
        kind: PersonSourceKind = PersonSourceKind.ORIGINAL,
        name: String = "",
        style: String = "",
        courtesy: String = "",
        birthYear: Int? = null,
        deathYear: Int? = null,
        nativePlace: String = "",
        office: String = "",
        relations: List<String> = emptyList(),
    ) = PersonSource(sourceId, kind, name, style, courtesy, birthYear, deathYear, nativePlace, office, relations)

    /** 完整快照构造器：七项齐全，供 Merged 主路径用；冲突测试只覆盖相异字段。 */
    private fun full(
        sourceId: String,
        kind: PersonSourceKind = PersonSourceKind.ORIGINAL,
        name: String = "诸葛亮",
        style: String = "孔明",
        courtesy: String = "卧龙",
        birthYear: Int = 181,
        deathYear: Int = 234,
        nativePlace: String = "琅琊阳都",
        office: String = "丞相",
        relations: List<String> = emptyList(),
    ) = PersonSource(sourceId, kind, name, style, courtesy, birthYear, deathYear, nativePlace, office, relations)

    private fun merged(r: PersonMergeResult) = r as PersonMergeResult.Merged

    private fun ambiguous(r: PersonMergeResult) = r as PersonMergeResult.Ambiguous

    private fun partial(r: PersonMergeResult) = r as PersonMergeResult.PartialMerged

    private fun insufficient(r: PersonMergeResult) = r as PersonMergeResult.InsufficientData

    @Test
    fun `单源完整档案合并且冲突清单为空`() {
        val s = full("《三国志》·卷三十二", relations = listOf("主公：刘备"))

        val result = PersonProfileMerge.merge(listOf(s))

        assertInstanceOf(PersonMergeResult.Merged::class.java, result)
        val profile = merged(result).profile
        assertEquals("诸葛亮", profile.name)
        assertEquals("孔明", profile.style)
        assertEquals("卧龙", profile.courtesy)
        assertEquals(181, profile.birthYear)
        assertEquals(234, profile.deathYear)
        assertEquals("琅琊阳都", profile.nativePlace)
        assertEquals("丞相", profile.office)
        assertEquals(listOf("主公：刘备"), profile.relations)
        assertTrue(merged(result).conflicts.isEmpty())
    }

    @Test
    fun `双源互补字段归并且互不覆盖`() {
        val original = full("《三国志》·卷三十二", courtesy = "", office = "")
        val commentary = full("《三国志集解》·卷三十二", kind = PersonSourceKind.COMMENTARY, style = "")

        val result = PersonProfileMerge.merge(listOf(original, commentary))

        assertInstanceOf(PersonMergeResult.Merged::class.java, result)
        val profile = merged(result).profile
        assertEquals("孔明", profile.style)
        assertEquals("卧龙", profile.courtesy)
        assertEquals("丞相", profile.office)
        assertEquals("琅琊阳都", profile.nativePlace)
        assertEquals(181, profile.birthYear)
        assertEquals(234, profile.deathYear)
        assertTrue(merged(result).conflicts.isEmpty())
    }

    @Test
    fun `同字段多值冲突逐字段标注且采纳原著`() {
        val original = full("《三国志》·卷三十二", office = "丞相")
        val handbook = full("《中国人名大辞典》·武侯条", kind = PersonSourceKind.REFERENCE, office = "武乡侯")

        val result = PersonProfileMerge.merge(listOf(original, handbook))

        assertInstanceOf(PersonMergeResult.Merged::class.java, result)
        val conflicts = merged(result).conflicts
        assertEquals(1, conflicts.size)
        val officeConflict = conflicts.first()
        assertEquals(PersonField.OFFICE, officeConflict.field)
        assertEquals("丞相", officeConflict.winning)
        assertEquals(2, officeConflict.candidates.size)
        assertTrue(officeConflict.candidates.any { it.sourceId.contains("三国志") })
        assertTrue(officeConflict.candidates.any { it.sourceId.contains("人名大辞典") })
    }

    @Test
    fun `生卒颠倒不采纳该对年份并保留异常候选`() {
        val s = source("某地方志·人物卷", name = "某古人", birthYear = 1780, deathYear = 1740, nativePlace = "河东")

        val result = PersonProfileMerge.merge(listOf(s))

        assertInstanceOf(PersonMergeResult.PartialMerged::class.java, result)
        val partial = partial(result)
        assertNull(partial.profile.birthYear)
        assertNull(partial.profile.deathYear)
        val lifespanConflict = partial.conflicts.firstOrNull { it.field == PersonField.LIFESPAN }
        assertTrue(lifespanConflict != null)
        assertTrue(lifespanConflict!!.candidates.any { it.value == "1780–1740" })
        assertTrue(lifespanConflict.note.contains("生卒颠倒"))
    }

    @Test
    fun `籍贯矛盾判为两人返回歧义分支`() {
        val first = source("《史记》·卷一", name = "张三", nativePlace = "涿郡")
        val second = source("《汉书》·卷九十", name = "张三", nativePlace = "常山")

        val result = PersonProfileMerge.merge(listOf(first, second))

        assertInstanceOf(PersonMergeResult.Ambiguous::class.java, result)
        val ambiguous = ambiguous(result)
        assertEquals(2, ambiguous.candidates.size)
        assertTrue(ambiguous.reasons.first().contains("籍贯矛盾"))
        assertTrue(ambiguous.reasons.first().contains("两人"))
    }

    @Test
    fun `生卒两缺降级为部分合并并登记缺字段`() {
        val s = source("《新唐书》·卷二百一", name = "李白", nativePlace = "陇西成纪")

        val result = PersonProfileMerge.merge(listOf(s))

        assertInstanceOf(PersonMergeResult.PartialMerged::class.java, result)
        val partial = partial(result)
        assertEquals("李白", partial.profile.name)
        assertTrue(partial.missing.contains(PersonField.LIFESPAN))
        assertTrue(partial.reason.contains("生卒年"))
    }

    @Test
    fun `空来源列表返回数据不足`() {
        val result = PersonProfileMerge.merge(emptyList())

        assertInstanceOf(PersonMergeResult.InsufficientData::class.java, result)
        assertTrue(insufficient(result).reason.contains("来源列表为空"))
    }

    @Test
    fun `全部字段全空返回数据不足`() {
        val blank = source("《某书》·卷一")

        val result = PersonProfileMerge.merge(listOf(blank))

        assertInstanceOf(PersonMergeResult.InsufficientData::class.java, result)
        assertTrue(insufficient(result).reason.contains("字段全空"))
    }

    @Test
    fun `来源标识空白拒绝合并`() {
        val s = source("", kind = PersonSourceKind.REFERENCE, name = "李四")

        val result = PersonProfileMerge.merge(listOf(s))

        assertInstanceOf(PersonMergeResult.InsufficientData::class.java, result)
        assertTrue(insufficient(result).reason.contains("来源标识空白"))
    }

    @Test
    fun `同名三义籍贯各异返回歧义并保留三候选`() {
        val first = source("《史记》·卷一", name = "张三", nativePlace = "涿郡")
        val second = source("《汉书》·卷九十", name = "张三", nativePlace = "常山")
        val third = source("《三国志》·卷二十", name = "张三", nativePlace = "吴郡")

        val result = PersonProfileMerge.merge(listOf(first, second, third))

        assertInstanceOf(PersonMergeResult.Ambiguous::class.java, result)
        val ambiguous = ambiguous(result)
        assertEquals(3, ambiguous.candidates.size)
        assertTrue(ambiguous.reasons.first().contains("同名三义"))
    }

    @Test
    fun `职官号字缺失部分合并且已采纳字段回读`() {
        val s = source("《新唐书》·卷二百一", name = "杜甫", nativePlace = "襄阳", office = "检校工部员外郎")

        val result = PersonProfileMerge.merge(listOf(s))

        assertInstanceOf(PersonMergeResult.PartialMerged::class.java, result)
        val partial = partial(result)
        assertEquals("检校工部员外郎", partial.profile.office)
        assertTrue(partial.missing.contains(PersonField.COURTESY))
        assertTrue(partial.missing.contains(PersonField.STYLE))
        assertTrue(partial.missing.contains(PersonField.LIFESPAN))
    }

    @Test
    fun `同一快照重复合并结果确定一致`() {
        val sources = listOf(full("《三国志》·卷三十二"), full("《三国志集解》·卷三十二", kind = PersonSourceKind.COMMENTARY))

        val first = PersonProfileMerge.merge(sources)
        val second = PersonProfileMerge.merge(sources.reversed())

        assertInstanceOf(PersonMergeResult.Merged::class.java, first)
        assertInstanceOf(PersonMergeResult.Merged::class.java, second)
        assertEquals(merged(first).profile, merged(second).profile)
        assertEquals(merged(first).conflicts, merged(second).conflicts)
    }

    @Test
    fun `冲突候选不丢失原始值与来源标识`() {
        val original = full("《世说新语》·文学篇", style = "子瞻", courtesy = "东坡居士", office = "翰林学士")
        // 注疏记载的字与原著相左，属冲突值；两条都必须留在候选清单。
        val commentary = full(
            "《注疏考异》·卷二",
            kind = PersonSourceKind.COMMENTARY,
            style = "子平",
            courtesy = "东坡居士",
            office = "翰林学士",
        )

        val result = PersonProfileMerge.merge(listOf(original, commentary))

        assertInstanceOf(PersonMergeResult.Merged::class.java, result)
        val conflict = merged(result).conflicts.first { it.field == PersonField.STYLE }
        assertEquals(2, conflict.candidates.size)
        assertTrue(conflict.candidates.any { it.value == "子瞻" && it.sourceId.contains("世说新语") })
        assertTrue(conflict.candidates.any { it.value == "子平" && it.sourceId.contains("注疏考异") })
    }

    @Test
    fun `双源籍贯一致不构成矛盾`() {
        val first = full("《三国志》·卷三十二")
        val second = full("《三国志集解》·卷三十二", kind = PersonSourceKind.COMMENTARY)

        val result = PersonProfileMerge.merge(listOf(first, second))

        assertInstanceOf(PersonMergeResult.Merged::class.java, result)
        assertTrue(merged(result).conflicts.none { it.field == PersonField.NATIVE_PLACE })
    }

    @Test
    fun `关系清单跨源去重并集保留首见顺序`() {
        val first = full("《宋史》·卷三百三十八", name = "苏轼", nativePlace = "眉山", relations = listOf("父：苏洵", "弟：苏辙"))
        val second = full(
            "《宋人轶事汇编》·卷十二",
            kind = PersonSourceKind.REFERENCE,
            name = "苏轼",
            nativePlace = "眉山",
            relations = listOf("弟：苏辙", "友：黄庭坚"),
        )

        val result = PersonProfileMerge.merge(listOf(first, second))

        assertInstanceOf(PersonMergeResult.Merged::class.java, result)
        val relations = merged(result).profile.relations
        assertEquals(3, relations.size)
        assertEquals("父：苏洵", relations[0])
        assertTrue(relations.contains("弟：苏辙"))
        assertTrue(relations.contains("友：黄庭坚"))
    }
}
