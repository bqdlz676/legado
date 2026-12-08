package io.legado.app.core.dict.char

import io.legado.app.core.data.source.DegradationLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字级查询内核单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 断言回源生产件口径：单字音义取到、同字多音合并不覆盖、异体去重保序、畸形行跳过不抛、
 * 缺文件空索引且记日志、未收录返 null 且 misses 加一、说文与用法缺失返 null、统计与输入行数一致；
 * 每条用例标注「改坏哪条规则会红」。
 */
class CharDictKernelTest {

    /** 内存假源：按 relPath 给行序列；未登记路径返 null，模拟缺表。 */
    private fun loader(rows: Map<String, List<String>>): (String) -> Sequence<String>? =
        { path -> rows[path]?.asSequence() }

    private val dictCn = CharDictIndex.DICT_CN_PATH
    private val pinyin = CharDictIndex.PINYIN_PATH
    private val variants = CharDictIndex.VARIANTS_PATH

    private fun cnRows(vararg rows: String): Map<String, List<String>> =
        mapOf(dictCn to rows.toList())

    // ---- ① 单字音义取到 ----

    /** 主表一行：读音与释义都要落进条目；改坏列序映射会红。 */
    @Test
    fun singleCharGlossAndPinyinTaken() {
        val index = CharDictIndex.build(
            loader(cnRows("# ch\tpy\tmean", "一\tyī\t数词最小正整数")),
        )
        val entry = requireNotNull(index.of("一")) { "在册字应查到条目" }
        assertEquals(listOf("yī"), entry.pinyin)
        assertEquals("数词最小正整数", entry.gloss)
        assertNull(entry.radical)
        assertNull(entry.strokes)
    }

    // ---- ② 同字多音合并成列表不覆盖 ----

    /** 主表一音、补音表多音：合并去重保序，后见读音不覆盖先见；释义不被补音表冲掉。 */
    @Test
    fun multipleReadingsMergedNotOverwritten() {
        val rows = mapOf(
            dictCn to listOf("行\txíng\t道路"),
            pinyin to listOf("行\txíng,háng,xìng\tkangxi;unihan\thigh"),
        )
        val index = CharDictIndex.build(loader(rows))
        val entry = requireNotNull(index.of("行")) { "在册字应查到条目" }
        assertEquals(listOf("xíng", "háng", "xìng"), entry.pinyin)
        assertEquals("道路", entry.gloss)
    }

    // ---- ③ 异体列表去重且保序 ----

    /** 同一异体重复出现只留首见；第三条新异体按顺序接在后；改坏去重或保序会红。 */
    @Test
    fun variantsDedupPreserveOrder() {
        val rows = mapOf(
            dictCn to listOf("丘\tqiū\t土山"),
            variants to listOf(
                "丘\t㐀\tsemantic\tunihan:kSemanticVariant",
                "丘\t㐀\tsemantic\tunihan:kSemanticVariant",
                "丘\t㐁\tsemantic\tunihan:kSemanticVariant",
            ),
        )
        val index = CharDictIndex.build(loader(rows))
        val entry = requireNotNull(index.of("丘")) { "在册字应查到条目" }
        assertEquals(listOf("㐀", "㐁"), entry.variants)
    }

    // ---- ④ 畸形行跳过不抛 ----

    /** 列数不足、字头空各计一条坏行；空行不计；合法行照常入账，不抛运行时异常。 */
    @Test
    fun malformedRowsSkippedNoThrow() {
        val rows = mapOf(
            dictCn to listOf(
                "坏行甲\t只有一列",
                "\tpy\tmean",
                "",
                "七\tqī\t数名",
            ),
        )
        val index = CharDictIndex.build(loader(rows))
        assertEquals(2, index.skipped)
        requireNotNull(index.of("七")) { "在册字应查到条目" }
    }

    // ---- ⑤ 缺文件空索引且记日志 ----

    /** 装载全返 null：索引为空、degraded 记两条主表，DegradationLog 落两条留痕。 */
    @Test
    fun missingTablesEmptyIndexAndLog() {
        val log = DegradationLog()
        val index = CharDictIndex.build(
            loader(emptyMap()),
            log,
            variantsPath = null,
        )
        assertTrue(index.degraded.contains(dictCn))
        assertTrue(index.degraded.contains(pinyin))
        assertEquals(0, index.size())
        assertEquals(2, log.snapshot().size)
    }

    // ---- ⑥ 未收录字返 null 且 misses 加一 ----

    /** 门面四次查询未收录字：每次未命中各计一次；返 null / 空表，不编造。 */
    @Test
    fun unlistedCharReturnsNullAndMissesIncrement() {
        val lookup = CharLookup(CharDictIndex.build(loader(cnRows("一\tyī\t数词"))))
        assertNull(lookup.of("龘"))
        assertEquals(1, lookup.misses())
        assertEquals(0, lookup.pinyinOf("龘").size)
        assertEquals(2, lookup.misses())
        assertEquals(0, lookup.variantsOf("龘").size)
        assertEquals(3, lookup.misses())
        assertNull(lookup.radicalOf("龘"))
        assertEquals(4, lookup.misses())
    }

    // ---- ⑦ 说文与用法缺失返 null ----

    /** 缺表：说文 explainOf 返 null、用法 usagesOf 返空表；在册条目各取到一条。 */
    @Test
    fun shuowenAndUsageMissingReturnNull() {
        val emptyShuowen = ShuowenIndex.build(loader(emptyMap()))
        assertNull(emptyShuowen.explainOf("一"))
        val emptyUsage = UsageIndex.build(loader(emptyMap()))
        assertEquals(0, emptyUsage.usagesOf("一").size)

        val shuowen = ShuowenIndex.build(
            loader(mapOf(ShuowenIndex.DEFAULT_PATH to listOf(
                "一\t惟初太始道立于一。\t於悉切\t一部\tshuowen-legacy\thigh",
            ))),
        )
        assertEquals("惟初太始道立于一。", shuowen.explainOf("一"))

        val usage = UsageIndex.build(
            loader(mapOf(UsageIndex.DEFAULT_PATH to listOf(
                "一\t孟子\t定於一。\tusage-legacy\thigh",
            ))),
        )
        assertEquals(1, usage.usagesOf("一", 1).size)
    }

    // ---- ⑧ 统计与输入行数一致 ----

    /** 三字：一行单音、一行多音、一行挂异体；说文两条；各档计数与输入对齐。 */
    @Test
    fun statsMatchInputRows() {
        val rows = mapOf(
            dictCn to listOf("一\tyī\t数词", "行\txíng\t道路", "丘\tqiū\t土山"),
            pinyin to listOf("行\txíng,háng,xìng\tkangxi\thigh"),
            variants to listOf("丘\t㐀\tsemantic\tunihan"),
        )
        val dict = CharDictIndex.build(loader(rows))
        val shuowen = ShuowenIndex.build(
            loader(mapOf(ShuowenIndex.DEFAULT_PATH to listOf(
                "一\t惟初太始。\t於悉切\t一部\tlegacy\thigh",
                "行\t人之步趨也。\t戶庚切\t行部\tlegacy\thigh",
            ))),
        )
        val stats = CharDictStatsResolver.from(dict, shuowen)
        assertEquals(3, stats.totalChars)
        assertEquals(1, stats.polyphonicChars)
        assertEquals(1, stats.variantChars)
        assertEquals(2, stats.shuowenEntries)
    }

    // ---- ⑨ 表头行跳过不计坏行 ----

    /** 首行 `# ch ...` 是表头，跳过不进 skipped；下面正常行入账。 */
    @Test
    fun headerRowSkippedNotCounted() {
        val index = CharDictIndex.build(
            loader(cnRows("# ch\tpy\tmean", "丁\tdīnɡ\t象形钉子")),
        )
        assertEquals(0, index.skipped)
        requireNotNull(index.of("丁")) { "在册字应查到条目" }
    }
}
