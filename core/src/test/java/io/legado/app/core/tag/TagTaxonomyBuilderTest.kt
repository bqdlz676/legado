package io.legado.app.core.tag

import io.legado.app.core.tag.TagTaxonomyBuilder.DEFAULT_ALIASES
import io.legado.app.core.tag.TagTaxonomyBuilder.MAX_TAG_COUNT
import io.legado.app.core.tag.TagTaxonomyBuilder.UNCLASSIFIED
import io.legado.app.core.tag.TagTaxonomyBuilder.ParentChildPair
import io.legado.app.core.tag.TagTaxonomyBuilder.TagTaxonomyResult
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [TagTaxonomyBuilder] 标签同义归并与二级层级纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：全角转半角、去首尾空白、拉丁小写、繁转简、别名收敛五道归一；
 * `/` 拆两级，过深截断取前两级并留痕，同名父子改挂未分类并留痕；父键首次出现序、子项
 * 去重保序；空集无标签、空串跳过计数、超量拒绝、别名成环整版拒绝；同输入确定性、入参不被
 * 就地修改。每条用例标注「改坏哪条生产规则会让它红」。
 */
class TagTaxonomyBuilderTest {

    /** 取成树结果里的层级表；非成树分支由各用例先断言状态再取对应字段。 */
    private fun taxonomyOf(result: TagTaxonomyResult): Map<String, List<String>> = when (result) {
        is TagTaxonomyResult.Built -> result.taxonomy
        is TagTaxonomyResult.BlankSkipped -> result.taxonomy
        is TagTaxonomyResult.DeepNesting -> result.taxonomy
        is TagTaxonomyResult.SameNameParentChild -> result.taxonomy
        is TagTaxonomyResult.NoTags -> emptyMap()
        is TagTaxonomyResult.Overflow -> emptyMap()
        is TagTaxonomyResult.AliasCycle -> emptyMap()
    }

    @Test
    fun `全角字母数字归并为半角并小写`() {
        // 红点：全角字符未折叠或未小写，归一后与半角对照项撞不上，子项断言会红。
        val result = TagTaxonomyBuilder.build(listOf("ＡＢＣ", "１２３"))
        assertEquals(true, result is TagTaxonomyResult.Built)
        val taxonomy = taxonomyOf(result)
        assertEquals(listOf("abc", "123"), taxonomy[UNCLASSIFIED])
    }

    @Test
    fun `首尾空白与制表符被裁掉`() {
        // 红点：trim 漏做，子项带首尾空格，相等断言会红。
        val result = TagTaxonomyBuilder.build(listOf("  玄幻  ", "\t仙侠\t"))
        assertEquals(true, result is TagTaxonomyResult.Built)
        val taxonomy = taxonomyOf(result)
        assertEquals(listOf("玄幻", "仙侠"), taxonomy[UNCLASSIFIED])
    }

    @Test
    fun `拉丁字母大小写归一为小写`() {
        // 红点：小写化漏做，大写与小写被当成两条不同子项，去重与相等断言会红。
        val result = TagTaxonomyBuilder.build(listOf("ABC", "abc"))
        assertEquals(true, result is TagTaxonomyResult.Built)
        val taxonomy = taxonomyOf(result)
        assertEquals(listOf("abc"), taxonomy[UNCLASSIFIED])
    }

    @Test
    fun `常用繁体字归并为简体`() {
        // 红点：繁简表未生效或字形映射写错，子项仍是繁体，相等断言会红。
        val result = TagTaxonomyBuilder.build(listOf("書籍", "詩詞", "夢"))
        assertEquals(true, result is TagTaxonomyResult.Built)
        val taxonomy = taxonomyOf(result)
        assertEquals(listOf("书籍", "诗词", "梦"), taxonomy[UNCLASSIFIED])
    }

    @Test
    fun `别名收敛到正式标签名`() {
        // 红点：别名表未查或映射到错误正式名，子项仍是别名，相等断言会红。
        val result = TagTaxonomyBuilder.build(listOf("网文", "玄幻小说"))
        assertEquals(true, result is TagTaxonomyResult.Built)
        val taxonomy = taxonomyOf(result)
        assertEquals(listOf("小说", "玄幻"), taxonomy[UNCLASSIFIED])
    }

    @Test
    fun `父斜杠子拆成两级层级`() {
        // 红点：层级拆分漏做或父键丢失，父子落进未分类，父键断言会红。
        val result = TagTaxonomyBuilder.build(listOf("玄幻/仙侠"))
        assertEquals(true, result is TagTaxonomyResult.Built)
        val taxonomy = taxonomyOf(result)
        assertEquals(listOf("仙侠"), taxonomy["玄幻"])
        assertEquals(null, taxonomy[UNCLASSIFIED])
    }

    @Test
    fun `超过两级截断取前两级并记入过深留痕`() {
        // 红点：过深标签被整串丢进子项，或未记入 deepTags，截断与留痕断言会红。
        val result = TagTaxonomyBuilder.build(listOf("玄幻/仙侠/古典"))
        assertEquals(true, result is TagTaxonomyResult.DeepNesting)
        val deep = result as TagTaxonomyResult.DeepNesting
        assertEquals(listOf("玄幻/仙侠/古典"), deep.deepTags)
        assertEquals(listOf("仙侠"), deep.taxonomy["玄幻"])
        assertEquals(0, deep.blankCount)
    }

    @Test
    fun `父名与子名相同落同名父子态并改挂未分类`() {
        // 红点：同名被当成正常父子建树，或未留痕，状态 / 配对 / 落点断言会红。
        val result = TagTaxonomyBuilder.build(listOf("历史/历史"))
        assertEquals(true, result is TagTaxonomyResult.SameNameParentChild)
        val same = result as TagTaxonomyResult.SameNameParentChild
        assertEquals(listOf(ParentChildPair("历史", "历史")), same.pairs)
        assertEquals(listOf("历史/历史"), same.taxonomy[UNCLASSIFIED])
        assertEquals(null, same.taxonomy["历史"])
    }

    @Test
    fun `未挂父的独立标签归入未分类桶`() {
        // 红点：独立标签悬空无父键，或落进别的桶，未分类子项断言会红。
        val result = TagTaxonomyBuilder.build(listOf("独立标签", "另一标签"))
        assertEquals(true, result is TagTaxonomyResult.Built)
        val taxonomy = taxonomyOf(result)
        assertEquals(listOf("独立标签", "另一标签"), taxonomy[UNCLASSIFIED])
    }

    @Test
    fun `同一父下子标签去重并保首次出现序`() {
        // 红点：子项未去重出现重复，或顺序被打乱，子项列表断言会红。
        val result = TagTaxonomyBuilder.build(listOf("玄幻/仙侠", "玄幻/仙侠", "玄幻/修真"))
        assertEquals(true, result is TagTaxonomyResult.Built)
        val taxonomy = taxonomyOf(result)
        assertEquals(listOf("仙侠", "修真"), taxonomy["玄幻"])
    }

    @Test
    fun `空标签串跳过并计数其余照常分组`() {
        // 红点：空串被兜底成有效子项，或计数丢失，blankCount 与子项断言会红。
        val result = TagTaxonomyBuilder.build(listOf("", "   ", "玄幻/仙侠"))
        assertEquals(true, result is TagTaxonomyResult.BlankSkipped)
        val blank = result as TagTaxonomyResult.BlankSkipped
        assertEquals(2, blank.blankCount)
        assertEquals(listOf("仙侠"), blank.taxonomy["玄幻"])
    }

    @Test
    fun `标签集为空落无标签态`() {
        // 红点：空集被兜底成空表成树态，状态断言会红。
        val result = TagTaxonomyBuilder.build(emptyList())
        assertEquals(true, result is TagTaxonomyResult.NoTags)
    }

    @Test
    fun `标签条数超上限落超量拒绝态`() {
        // 红点：超量仍逐条分组，或上限被悄悄抬高，状态与规模断言会红。
        val oversized = List(MAX_TAG_COUNT + 1) { "标签$it" }
        val result = TagTaxonomyBuilder.build(oversized)
        assertEquals(true, result is TagTaxonomyResult.Overflow)
        val overflow = result as TagTaxonomyResult.Overflow
        assertEquals(MAX_TAG_COUNT + 1, overflow.size)
    }

    @Test
    fun `别名表成环落成环态并列环链`() {
        // 红点：成环被静默收敛或死循环，状态与环链断言会红。
        val cyclicAliases = mapOf("a" to "b", "b" to "a")
        val result = TagTaxonomyBuilder.build(listOf("a"), cyclicAliases)
        assertEquals(true, result is TagTaxonomyResult.AliasCycle)
        val cycle = result as TagTaxonomyResult.AliasCycle
        assertEquals(listOf("a", "b"), cycle.cycle)
    }

    @Test
    fun `同一标签集两次归并结果逐字段一致`() {
        // 红点：归并混入随机态 / 无序遍历，两次结果漂移，相等断言会红。
        val tags = listOf("玄幻/仙侠", "  网文 ", "ABC", "历史/历史", "玄幻/修真")
        val first = TagTaxonomyBuilder.build(tags)
        val second = TagTaxonomyBuilder.build(tags)
        assertEquals(taxonomyOf(first), taxonomyOf(second))
        assertEquals(first::class, second::class)
    }

    @Test
    fun `归并不就地修改传入的标签集合`() {
        // 红点：构建过程回写了入参列表，原始顺序 / 元素被改，入参断言会红。
        val mutable = mutableListOf("玄幻/仙侠", "网文", "  历史  ")
        val snapshot = mutable.toList()
        TagTaxonomyBuilder.build(mutable)
        assertEquals(snapshot, mutable)
    }

    @Test
    fun `父标签按首次出现顺序建桶`() {
        // 红点：父键顺序被字典序或哈希序打乱，键序断言会红。
        val result = TagTaxonomyBuilder.build(listOf("乙/子一", "甲/子二", "乙/子三"))
        assertEquals(true, result is TagTaxonomyResult.Built)
        val taxonomy = taxonomyOf(result)
        assertEquals(listOf("乙", "甲"), taxonomy.keys.toList())
        assertEquals(listOf("子一", "子三"), taxonomy["乙"])
    }

    @Test
    fun `默认别名表自身不成环且可被正常归并`() {
        // 红点：默认别名表被配成环，正常调用会落 AliasCycle 而非成树态，状态断言会红。
        val result = TagTaxonomyBuilder.build(listOf("网文", "玄幻/仙侠"), DEFAULT_ALIASES)
        assertEquals(true, result is TagTaxonomyResult.Built)
        assertEquals(listOf("小说"), taxonomyOf(result)[UNCLASSIFIED])
        assertEquals(listOf("仙侠"), taxonomyOf(result)["玄幻"])
    }
}
