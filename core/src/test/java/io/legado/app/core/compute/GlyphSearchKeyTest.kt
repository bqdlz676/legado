package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [GlyphSearchKey] 形近字 / 部件检索键单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：三段键生成、部件编号、笔画数、同键形近、同键 / 近键按笔画差与
 * 重合度排序、Jaccard 重合度、整串转键序列、正文键相等命中、非汉字拒绝、空串拒绝、阈越界
 * 拒绝、未收录字降级、表全缺拒绝、高阈过滤、未命中、确定性；每条用例标注「改坏哪条规则会红」。
 */
class GlyphSearchKeyTest {

    /** 取 Keyed 分支；非该态直接红，避免空断言。 */
    private fun keyed(result: GlyphSearchKeyResult): GlyphSearchKeyResult.Keyed {
        assertTrue(result is GlyphSearchKeyResult.Keyed)
        return result as GlyphSearchKeyResult.Keyed
    }

    /** 取 Approximated 分支；非该态直接红。 */
    private fun approximated(result: GlyphSearchKeyResult): GlyphSearchKeyResult.Approximated {
        assertTrue(result is GlyphSearchKeyResult.Approximated)
        return result as GlyphSearchKeyResult.Approximated
    }

    /** 取 Degraded 分支；非该态直接红。 */
    private fun degraded(result: GlyphSearchKeyResult): GlyphSearchKeyResult.Degraded {
        assertTrue(result is GlyphSearchKeyResult.Degraded)
        return result as GlyphSearchKeyResult.Degraded
    }

    /** 取 InsufficientData 分支；非该态直接红。 */
    private fun insufficient(result: GlyphSearchKeyResult): GlyphSearchKeyResult.InsufficientData {
        assertTrue(result is GlyphSearchKeyResult.InsufficientData)
        return result as GlyphSearchKeyResult.InsufficientData
    }

    /** 造一张注入用字表：目标 + 两条可控候选，便于确定性断言排序。 */
    private fun customTables(): GlyphTables {
        val target = GlyphProfile('甲', "R001", "氵", 3, 5, listOf("A", "X"), StructureForm.LEFT_RIGHT)
        val twin = GlyphProfile('乙', "R001", "氵", 3, 5, listOf("A", "X"), StructureForm.LEFT_RIGHT)
        val far = GlyphProfile('丙', "R001", "氵", 3, 8, listOf("A", "Y"), StructureForm.LEFT_RIGHT)
        return GlyphTables(
            radicals = mapOf("氵" to "R001"),
            chars = mapOf(target.char to target, twin.char to twin, far.char to far),
        )
    }

    @Test
    fun `单字在表内无过阈兄弟时生成确定键与部件清单`() {
        // 红点：门字未入表走降级，或键段拼错 / 部件清单被丢，本断言红。
        val result = keyed(GlyphSearchKey.describe('门'))
        assertEquals("R016:3:DG:0", result.key)
        assertEquals(listOf("门"), result.parts)
    }

    @Test
    fun `部件编号进入检索键首段`() {
        // 红点：键首段未取部首编号 R003（木部），本断言红。
        val result = approximated(GlyphSearchKey.describe('林'))
        assertTrue(result.key.startsWith("R003:"))
    }

    @Test
    fun `内置档案记录全字笔画数`() {
        // 红点：字表笔画数被改 / 键内笔画段与档案不一致，本断言红。
        val profile = assertNotNull(GlyphSearchKey.CHAR_TABLE['林'])
        assertEquals(8, profile.strokes)
        assertTrue(profile.radicalStrokes > 0)
    }

    @Test
    fun `同部首同笔画同结构的形近字键相同`() {
        // 红点：键未含笔画 / 结构段，或林与松被拆到不同键，本断言红。
        val lin = approximated(GlyphSearchKey.describe('林'))
        val song = approximated(GlyphSearchKey.describe('松'))
        assertEquals(lin.key, song.key)
    }

    @Test
    fun `同键近键候选按相似度降序同分按笔画差升序`() {
        // 红点：排序主键反了、或笔画差未参与同分定序，乙（同构同笔画）不会排在丙之前，本断言红。
        val result = approximated(GlyphSearchKey.describe('甲', customTables()))
        val chars = result.candidates.map { it.char }
        assertEquals(listOf('乙', '丙'), chars)
        assertEquals(0, result.candidates.first().strokeDiff)
        assertEquals(3, result.candidates.last().strokeDiff)
    }

    @Test
    fun `部件重合度按 Jaccard 记入候选`() {
        // 红点：重合度未取交集 / 并集，清与情共享「青」应得 1/3，本断言红。
        val result = approximated(GlyphSearchKey.describe('清'))
        val qing = result.candidates.first { it.char == '情' }
        assertEquals(1.0 / 3.0, qing.overlap, 1e-9)
        assertEquals(0, qing.strokeDiff)
    }

    @Test
    fun `整串转键序列逐字带下标与结论`() {
        // 红点：序列丢字 / 下标错位 / 结论未挂到对应字符，本断言红。
        val seq = GlyphSearchKey.sequenceOf("松林")
        assertTrue(seq is KeySequenceResult.Sequenced)
        val entries = (seq as KeySequenceResult.Sequenced).entries
        assertEquals(2, entries.size)
        assertEquals(0, entries[0].index)
        assertEquals('松', entries[0].char)
        assertEquals(1, entries[1].index)
        assertEquals('林', entries[1].char)
    }

    @Test
    fun `正文命中返回键逐位相同的位置`() {
        // 红点：滑动窗口未对位键序列，或命中起点 / 片段记录错，本断言红。
        val match = GlyphSearchKey.matchIn("松林清泉", "松林")
        assertTrue(match is GlyphMatchResult.Matched)
        val hits = (match as GlyphMatchResult.Matched).hits
        assertEquals(1, hits.size)
        assertEquals(0, hits.first().start)
        assertEquals("松林", hits.first().matchedChars)
    }

    @Test
    fun `非汉字字符走数据不足分支`() {
        // 红点：拉丁字母 / 标点被造伪键或静默放行，本断言红。
        val letter = insufficient(GlyphSearchKey.describe('a'))
        assertTrue(letter.reason.contains("非汉字"))
        val punct = insufficient(GlyphSearchKey.describe('，'))
        assertTrue(punct.reason.contains("非汉字"))
    }

    @Test
    fun `空串与纯空白查询被拒绝`() {
        // 红点：空串被转成空序列冒充正常，本断言红。
        val empty = GlyphSearchKey.sequenceOf("")
        assertTrue(empty is KeySequenceResult.InsufficientData)
        val blank = GlyphSearchKey.sequenceOf("   \t\n")
        assertTrue(blank is KeySequenceResult.InsufficientData)
        val matchEmpty = GlyphSearchKey.matchIn("正文", "")
        assertTrue(matchEmpty is GlyphMatchResult.InsufficientData)
    }

    @Test
    fun `近似度阈越界被拒绝`() {
        // 红点：负阈 / 超 1 阈未在入口拦截，本断言红。
        val low = insufficient(GlyphSearchKey.describe('林', threshold = -0.1))
        assertTrue(low.reason.contains("越界"))
        val high = insufficient(GlyphSearchKey.describe('林', threshold = 1.5))
        assertTrue(high.reason.contains("越界"))
    }

    @Test
    fun `未收录汉字降级为码位签名键并带原因`() {
        // 红点：未收录字被猜部首 / 笔画，或降级键与全量键同形，本断言红。
        val result = degraded(GlyphSearchKey.describe('龍'))
        assertTrue(result.key.startsWith("D:U+"))
        assertTrue(result.reason.contains("未收录"))
    }

    @Test
    fun `部首表与字表全缺被拒绝`() {
        // 红点：空表被静默兜底成默认表，本断言红。
        val emptyTables = GlyphTables(emptyMap(), emptyMap())
        val result = insufficient(GlyphSearchKey.describe('林', emptyTables))
        assertTrue(result.reason.contains("全部缺失"))
    }

    @Test
    fun `高阈值过滤掉低重合候选退化为确定键`() {
        // 红点：阈值未参与候选过滤，林 / 松重合度 1/3 在 0.9 阈下仍并列，本断言红。
        val result = keyed(GlyphSearchKey.describe('林', threshold = 0.9))
        assertTrue(result.key.startsWith("R003:"))
    }

    @Test
    fun `正文无键相等对位返回未命中而非空白态`() {
        // 红点：未命中被返回成空 Matched 冒充正常，本断言红。
        val match = GlyphSearchKey.matchIn("湖光山色", "林")
        assertTrue(match is GlyphMatchResult.NoMatch)
        assertTrue((match as GlyphMatchResult.NoMatch).reason.isNotBlank())
    }

    @Test
    fun `两次调用结论一致确定性`() {
        // 红点：候选次序 / 键串受遍历顺序或外部状态影响，两次调用不一致即红。
        val first = GlyphSearchKey.describe('清')
        val second = GlyphSearchKey.describe('清')
        assertEquals(first.toString(), second.toString())
        val seqFirst = GlyphSearchKey.sequenceOf("清泉")
        val seqSecond = GlyphSearchKey.sequenceOf("清泉")
        assertEquals(seqFirst.toString(), seqSecond.toString())
    }

    @Test
    fun `查询串内含非汉字整串拒绝并带定位`() {
        // 红点：串内伪键被夹进序列参与对位，本断言红。
        val seq = GlyphSearchKey.sequenceOf("清a")
        assertTrue(seq is KeySequenceResult.InsufficientData)
        assertTrue((seq as KeySequenceResult.InsufficientData).reason.contains("第 2 位"))
    }
}
