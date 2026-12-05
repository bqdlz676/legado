package io.legado.app.core.compute

import io.legado.app.core.compute.VolumeIndexBuilder.AnnotationHit
import io.legado.app.core.compute.VolumeIndexBuilder.ChapterChunk
import io.legado.app.core.compute.VolumeIndexBuilder.DictEntry
import io.legado.app.core.compute.VolumeIndexBuilder.Ordering
import io.legado.app.core.compute.VolumeIndexBuilder.SourceKind
import io.legado.app.core.compute.VolumeIndexBuilder.TermKind
import io.legado.app.core.compute.VolumeIndexBuilder.VolumeIndexResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [VolumeIndexBuilder] 卷内索引纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：词典由调用方传入、本件不做分词；正条 + 别名子串聚合出现位置
 * （章锚 + 字下标）；别名并入正条留痕；同名不同人分列并带消歧依据；拼音 / 笔画两套排序；
 * 词典空、正文空、0 次命中、正条缺失、笔画缺失、排序键冲突各有封闭分支。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class VolumeIndexBuilderTest {

    /** 夹具快捷构造：正条记录（personId 默认与正条同名）。 */
    private fun head(
        text: String,
        kind: TermKind = TermKind.PERSON,
        personId: String = text,
        aliases: List<String> = emptyList(),
        pinyinFirst: String? = null,
        strokeCount: Int? = null,
        disambiguation: String? = null,
    ): DictEntry = DictEntry(
        head = text,
        kind = kind,
        personId = personId,
        aliases = aliases,
        pinyinFirst = pinyinFirst,
        strokeCount = strokeCount,
        disambiguation = disambiguation,
    )

    /** 夹具快捷构造：独立别名记录，指向 [aliasOf] 正条。 */
    private fun aliasRecord(text: String, aliasOf: String): DictEntry =
        DictEntry(head = text, kind = TermKind.PERSON, personId = aliasOf, aliasOf = aliasOf)

    /** 夹具快捷构造：章节正文片段。 */
    private fun chunk(anchor: String, text: String): ChapterChunk = ChapterChunk(anchor, text)

    /** 夹具快捷构造：批注片段。 */
    private fun ann(anchor: String, offset: Int, text: String): AnnotationHit =
        AnnotationHit(anchor, offset, text)

    @Test
    fun `单词条单次出现聚合一条位置记录`() {
        // 红点：命中被漏计或出现次数口径漂移，occurrenceCount / occurrences 长度断言会红。
        val result = VolumeIndexBuilder.build(
            dictionary = listOf(head("宝玉")),
            chapters = listOf(chunk("a0", "宝玉推门而入")),
        )
        assertTrue(result is VolumeIndexResult.Built)
        val entry = (result as VolumeIndexResult.Built).entries.single()
        assertEquals("宝玉", entry.head)
        assertEquals(1, entry.occurrenceCount)
        assertEquals(1, entry.occurrences.size)
    }

    @Test
    fun `单词条多次出现累计次数并保留多个位置`() {
        // 红点：多次命中被去重成一条，或下标只记首处，位置表长度 / 下标断言会红。
        val result = VolumeIndexBuilder.build(
            dictionary = listOf(head("宝玉")),
            chapters = listOf(chunk("a0", "宝玉笑宝玉叹宝玉立")),
        )
        val entry = (result as VolumeIndexResult.Built).entries.single()
        assertEquals(3, entry.occurrenceCount)
        assertEquals(3, entry.occurrences.size)
        // 串「宝玉笑宝玉叹宝玉立」：词长 2、间隔 1 字，三处起点依次为 0 / 3 / 6。
        assertEquals(0, entry.occurrences[0].charOffset)
        assertEquals(3, entry.occurrences[1].charOffset)
        assertEquals(6, entry.occurrences[2].charOffset)
    }

    @Test
    fun `多词条全部进入索引页条目表`() {
        // 红点：词条被静默丢弃或别名串挤占正条，条目数断言会红。
        val result = VolumeIndexBuilder.build(
            dictionary = listOf(
                head("宝玉", pinyinFirst = "B", strokeCount = 8),
                head("黛玉", pinyinFirst = "D", strokeCount = 17),
                head("潇湘馆", kind = TermKind.PLACE, pinyinFirst = "X", strokeCount = 13),
            ),
            chapters = listOf(chunk("a0", "宝玉黛玉同在潇湘馆")),
        )
        val entries = (result as VolumeIndexResult.Built).entries
        assertEquals(3, entries.size)
    }

    @Test
    fun `拼音序按首字母 A 到 Z 排列`() {
        // 红点：排序口径退化成笔画序或字典序，B/C/D 顺序断言会红。
        val result = VolumeIndexBuilder.build(
            dictionary = listOf(
                head("宝玉", pinyinFirst = "B"),
                head("宝钗", pinyinFirst = "C"),
                head("黛玉", pinyinFirst = "D"),
            ),
            chapters = listOf(chunk("a0", "宝玉宝钗黛玉同席")),
            ordering = Ordering.PINYIN,
        )
        val entries = (result as VolumeIndexResult.Built).entries
        assertEquals(listOf("宝玉", "宝钗", "黛玉"), entries.map { it.head })
    }

    @Test
    fun `笔画序按笔画数从小到大排列`() {
        // 红点：笔画序被换成拼音 / 字典序，3/6/12 的顺序断言会红。
        val result = VolumeIndexBuilder.build(
            dictionary = listOf(
                head("史太君", strokeCount = 12),
                head("宝玉", strokeCount = 3),
                head("宝钗", strokeCount = 6),
            ),
            chapters = listOf(chunk("a0", "史太君唤宝玉宝钗")),
            ordering = Ordering.STROKE,
        )
        val entries = (result as VolumeIndexResult.Built).entries
        assertEquals(listOf("宝玉", "宝钗", "史太君"), entries.map { it.head })
    }

    @Test
    fun `别名命中并入正条并在正条下列别名`() {
        // 红点：别名另起条目或别名表丢失，条目数 / 别名表 / 别名位置计数断言会红。
        val result = VolumeIndexBuilder.build(
            dictionary = listOf(head("宝玉", aliases = listOf("宝二爷"))),
            chapters = listOf(chunk("a0", "宝二爷坐于案前")),
        )
        val entry = (result as VolumeIndexResult.Built).entries.single()
        assertEquals(listOf("宝二爷"), entry.aliases)
        assertEquals(1, entry.occurrenceCount)
        assertEquals(SourceKind.TEXT, entry.occurrences.single().source)
    }

    @Test
    fun `独立别名记录并入已登记正条`() {
        // 红点：独立别名记录未并入正条而被丢弃，或正条下别名表缺该项，断言会红。
        val result = VolumeIndexBuilder.build(
            dictionary = listOf(
                head("宝玉"),
                aliasRecord("怡红公子", aliasOf = "宝玉"),
            ),
            chapters = listOf(chunk("a0", "怡红公子题诗")),
        )
        val entry = (result as VolumeIndexResult.Built).entries.single()
        assertEquals("宝玉", entry.head)
        assertTrue(entry.aliases.contains("怡红公子"))
        assertEquals(1, entry.occurrenceCount)
    }

    @Test
    fun `同名不同人分列两条目并各带消歧依据`() {
        // 红点：两条被合并成一条，或缺消歧依据，条目数 / 依据字段断言会红。
        val result = VolumeIndexBuilder.build(
            dictionary = listOf(
                head("张三", personId = "zs-a", disambiguation = "长房长孙"),
                head("张三", personId = "zs-b", disambiguation = "幼房庶出"),
            ),
            chapters = listOf(chunk("a0", "张三与张三先后入席")),
        )
        val entries = (result as VolumeIndexResult.Built).entries
        assertEquals(2, entries.size)
        assertEquals("长房长孙", entries.first { it.personId == "zs-a" }.disambiguation)
        assertEquals("幼房庶出", entries.first { it.personId == "zs-b" }.disambiguation)
    }

    @Test
    fun `出现位置同时携带章锚与字下标`() {
        // 红点：章锚丢失或下标错位（批注偏移 / 片段内下标算错），锚与下标相等断言会红。
        val result = VolumeIndexBuilder.build(
            dictionary = listOf(head("梅林")),
            chapters = listOf(
                chunk("a0", "路过梅林"),
                chunk("a1", "又至梅林深处"),
            ),
        )
        val entry = (result as VolumeIndexResult.Built).entries.single()
        assertEquals(2, entry.occurrences.size)
        assertEquals("a0", entry.occurrences[0].anchor)
        assertEquals(2, entry.occurrences[0].charOffset)
        assertEquals("a1", entry.occurrences[1].anchor)
        assertEquals(2, entry.occurrences[1].charOffset)
    }

    @Test
    fun `批注命中位置叠加批注起点偏移并标来源`() {
        // 红点：批注下标未叠加起点偏移，或来源标成正文，偏移 / 来源断言会红。
        val result = VolumeIndexBuilder.build(
            dictionary = listOf(head("玉兰花")),
            chapters = listOf(chunk("a0", "院中花木繁盛")),
            annotations = listOf(ann("a0", offset = 10, text = "玉兰花即白兰")),
        )
        val entry = (result as VolumeIndexResult.Built).entries.single()
        val occurrence = entry.occurrences.single()
        assertEquals(SourceKind.ANNOTATION, occurrence.source)
        assertEquals(10, occurrence.charOffset)
    }

    @Test
    fun `词条出现零次进入 dropped 不进索引页`() {
        // 红点：0 次命中词条被静默保留进索引页，或 dropped 缺留痕，条目数 / dropped 断言会红。
        val result = VolumeIndexBuilder.build(
            dictionary = listOf(
                head("宝玉"),
                head("贾政"),
            ),
            chapters = listOf(chunk("a0", "宝玉独坐")),
        )
        assertTrue(result is VolumeIndexResult.PartiallyBuilt)
        val partial = result as VolumeIndexResult.PartiallyBuilt
        assertEquals(1, partial.entries.size)
        assertEquals("宝玉", partial.entries.single().head)
        assertEquals(1, partial.dropped.size)
        assertEquals("贾政", partial.dropped.single().label)
        assertTrue(partial.dropped.single().reason.contains("出现 0 次"))
    }

    @Test
    fun `词典为空落数据不足分支`() {
        // 红点：空词典被默认兜底成空索引页（Built 空表），结果态断言会红。
        val result = VolumeIndexBuilder.build(
            dictionary = emptyList(),
            chapters = listOf(chunk("a0", "正文一段")),
        )
        assertTrue(result is VolumeIndexResult.InsufficientData)
        assertTrue((result as VolumeIndexResult.InsufficientData).reason.contains("词典为空"))
    }

    @Test
    fun `正文与批注全空落数据不足分支`() {
        // 红点：全空输入被建成空索引，结果态断言会红。
        val result = VolumeIndexBuilder.build(
            dictionary = listOf(head("宝玉")),
            chapters = emptyList(),
            annotations = emptyList(),
        )
        assertTrue(result is VolumeIndexResult.InsufficientData)
        assertTrue((result as VolumeIndexResult.InsufficientData).reason.contains("正文与批注均为空"))
    }

    @Test
    fun `别名指向未登记正条按正条缺失丢弃`() {
        // 红点：悬空别名被猜归属并入某正条，或未留痕，dropped 标签 / 原因断言会红。
        val result = VolumeIndexBuilder.build(
            dictionary = listOf(
                head("宝玉"),
                aliasRecord("陌生道人", aliasOf = "警幻仙子"),
            ),
            chapters = listOf(chunk("a0", "宝玉入梦")),
        )
        assertTrue(result is VolumeIndexResult.PartiallyBuilt)
        val partial = result as VolumeIndexResult.PartiallyBuilt
        assertEquals(1, partial.entries.size)
        val dropped = partial.dropped.single { it.label == "陌生道人" }
        assertTrue(dropped.reason.contains("正条缺失"))
    }

    @Test
    fun `笔画序下笔画数据缺失条目入 dropped 其余照常排序`() {
        // 红点：笔画缺失条目被默认笔画数 0 塞进索引，或缺失未留痕，dropped / 条目数断言会红。
        val result = VolumeIndexBuilder.build(
            dictionary = listOf(
                head("宝玉", strokeCount = 8),
                head("湘云", strokeCount = null),
            ),
            chapters = listOf(chunk("a0", "宝玉与湘云")),
            ordering = Ordering.STROKE,
        )
        assertTrue(result is VolumeIndexResult.PartiallyBuilt)
        val partial = result as VolumeIndexResult.PartiallyBuilt
        assertEquals(1, partial.entries.size)
        assertEquals("宝玉", partial.entries.single().head)
        val dropped = partial.dropped.single { it.label == "湘云" }
        assertTrue(dropped.reason.contains("笔画数据缺失"))
    }

    @Test
    fun `同身份键重复登记且排序键冲突落歧义态`() {
        // 红点：冲突记录被后者覆盖合并，或落建成态，结果态断言会红。
        val result = VolumeIndexBuilder.build(
            dictionary = listOf(
                head("宝玉", personId = "by-1", pinyinFirst = "B", strokeCount = 8),
                head("宝玉", personId = "by-1", pinyinFirst = "Y", strokeCount = 8),
            ),
            chapters = listOf(chunk("a0", "宝玉在场")),
        )
        assertTrue(result is VolumeIndexResult.Ambiguous)
        val entries = (result as VolumeIndexResult.Ambiguous).entries
        assertTrue(entries.isNotEmpty())
    }

    @Test
    fun `同名不同人缺消歧依据落歧义态`() {
        // 红点：缺依据同名条目被静默分列建成，结果态断言会红。
        val result = VolumeIndexBuilder.build(
            dictionary = listOf(
                head("张三", personId = "zs-a", disambiguation = "长房"),
                head("张三", personId = "zs-b", disambiguation = null),
            ),
            chapters = listOf(chunk("a0", "张三与张三")),
        )
        assertTrue(result is VolumeIndexResult.Ambiguous)
    }

    @Test
    fun `同输入两次构建结果一致确定性`() {
        // 红点：排序或位置聚合依赖迭代顺序 / 时钟，两次结果条目序列不一致，相等断言会红。
        val dictionary = listOf(
            head("宝玉", pinyinFirst = "B", strokeCount = 8),
            head("黛玉", pinyinFirst = "D", strokeCount = 17),
            head("宝钗", pinyinFirst = "C", strokeCount = 6),
        )
        val chapters = listOf(chunk("a0", "宝玉宝钗黛玉"), chunk("a1", "黛玉访宝钗"))
        val first = VolumeIndexBuilder.build(dictionary, chapters, ordering = Ordering.PINYIN)
        val second = VolumeIndexBuilder.build(dictionary, chapters, ordering = Ordering.PINYIN)
        val firstEntries = (first as VolumeIndexResult.Built).entries
        val secondEntries = (second as VolumeIndexResult.Built).entries
        assertEquals(firstEntries.map { it.head to it.occurrenceCount }, secondEntries.map { it.head to it.occurrenceCount })
        assertEquals(firstEntries.map { it.occurrences }, secondEntries.map { it.occurrences })
    }

    @Test
    fun `名物类别条目与人物地名同表聚合`() {
        // 红点：名物类别被过滤或类别标签丢失，条目类别断言会红。
        val result = VolumeIndexBuilder.build(
            dictionary = listOf(
                head("龙泉剑", kind = TermKind.ARTIFACT, pinyinFirst = "L"),
                head("白帝城", kind = TermKind.PLACE, pinyinFirst = "B"),
            ),
            chapters = listOf(chunk("a0", "持龙泉剑出白帝城")),
        )
        val entries = (result as VolumeIndexResult.Built).entries
        val sword = entries.first { it.head == "龙泉剑" }
        val city = entries.first { it.head == "白帝城" }
        assertEquals(TermKind.ARTIFACT, sword.kind)
        assertEquals(TermKind.PLACE, city.kind)
    }
}
