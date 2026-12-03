package io.legado.app.core.lexicon.skeleton

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卷篇骨架检索单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：区间含端点、二分不回退邻卷、缺口卷挡在命中外、分书不串表、
 * 坏行只计数不抛、空表空索引不崩、统计与输入一致。每条用例标注「改坏哪条规则会让它红」。
 */
class SkeletonLookupTest {

    /** 骨架夹具：甲书三卷、乙书两卷、丙书一卷；区间互不重叠。 */
    private val skeletonText = """
        book	volume_no	volume_title	start_line	end_line	char_count	note
        甲书	1	甲卷一	10	29	100	
        甲书	2	甲卷二	30	49	200	
        甲书	3	甲卷三	50	69	300	
        乙书	1	乙卷一	100	119	150	
        乙书	2	乙卷二	120	139	250	
        丙书	1	丙卷一	200	219	180	
    """.trimIndent()

    /** 缺口夹具：五类 reason 各一条；甲卷三、乙两卷在册缺口，丙卷一无缺口。 */
    private val gapText = """
        book	expect_volume	reason	evidence_line
        甲书	卷卷3	卷次跳号	50
        乙书	卷卷1	缺页	100
        乙书	卷卷2	残文	120
        丙书	卷卷9	缺卷	210
        丙书	卷卷3	卷目与正文不符	215
    """.trimIndent()

    private fun lookup(): SkeletonLookup = SkeletonLookup.parse(skeletonText, gapText)

    /** ① 端点：startLine 与 endLine 都归属本卷（含端点口径）。 */
    @Test
    fun `line hits interval inclusive endpoints`() {
        val lookup = lookup()
        assertEquals("甲卷一", lookup.volumeAt("甲书", 10)?.volumeTitle)
        assertEquals("甲卷一", lookup.volumeAt("甲书", 29)?.volumeTitle)
        assertEquals("甲卷二", lookup.volumeAt("甲书", 30)?.volumeTitle)
        assertEquals("甲卷二", lookup.volumeAt("甲书", 49)?.volumeTitle)
        assertEquals("丙卷一", lookup.volumeAt("丙书", 200)?.volumeTitle)
        assertEquals("丙卷一", lookup.volumeAt("丙书", 219)?.volumeTitle)
    }

    /** ② 跨卷边界：29 属上一卷、30 属下一卷；边界两侧不互换。 */
    @Test
    fun `cross volume boundary resolves to correct side`() {
        val lookup = lookup()
        assertEquals("甲卷一", lookup.volumeAt("甲书", 29)?.volumeTitle)
        assertEquals("甲卷二", lookup.volumeAt("甲书", 30)?.volumeTitle)
        // 49 是甲卷二终点；50 起为缺口卷（甲卷三），缺口侧不得回退借甲卷二。
        assertNull(lookup.volumeAt("甲书", 50))
    }

    /** ③ 缺口卷返 null：区间虽命中，缺口裁决后不给出邻卷或本卷。 */
    @Test
    fun `gapped volume returns null`() {
        val lookup = lookup()
        assertNull(lookup.volumeAt("甲书", 50))
        assertNull(lookup.volumeAt("甲书", 69))
        assertNull(lookup.volumeOf("甲书", "3"))
        assertNull(lookup.volumeAt("乙书", 100))
        assertNull(lookup.volumeAt("乙书", 139))
        // 缺口之后的空白段（70）也不回退邻卷。
        assertNull(lookup.volumeAt("甲书", 70))
    }

    /** ④ 分书不串表：不同书区间互不借用；甲书表外的行不落到丙书卷上。 */
    @Test
    fun `separate books do not cross tables`() {
        val lookup = lookup()
        assertEquals("丙卷一", lookup.volumeAt("丙书", 200)?.volumeTitle)
        assertNull(lookup.volumeAt("甲书", 200))
        assertEquals("甲卷一", lookup.volumeAt("甲书", 10)?.volumeTitle)
        assertNull(lookup.volumeAt("丙书", 10))
    }

    /** ⑤ 畸形行跳过并计数：有效行保留，坏行进 skipped，不抛。 */
    @Test
    fun `malformed rows are skipped and counted`() {
        val broken = """
            book	volume_no	volume_title	start_line	end_line	char_count	note
            甲书	1	甲卷一	10	29	100	
            甲书	9	数值坏行	abc	200	500	
            甲书	10	列数不足
            乙书	1	区间倒置	90	80	100	
        """.trimIndent()
        val index = SkeletonIndex.parse(broken)
        assertEquals(3, index.skipped)
        assertEquals(1, index.volumesOf("甲书").size)
        assertTrue(index.volumesOf("乙书").isEmpty())
    }

    /** ⑥ 空表 / 空文本：解析不抛，索引为空，检索返 null。 */
    @Test
    fun `empty tables parse without throwing`() {
        val skeleton = SkeletonIndex.parse("")
        val gaps = GapIndex.parse("")
        assertEquals(0, skeleton.skipped)
        assertTrue(skeleton.books().isEmpty())
        assertTrue(gaps.gapsOf("任何书").isEmpty())

        val emptyLookup = SkeletonLookup.build(skeleton, gaps)
        assertNull(emptyLookup.volumeAt("甲书", 10))
        assertNull(emptyLookup.volumeOf("甲书", "1"))
        assertTrue(emptyLookup.books().isEmpty())
    }

    /** ⑦ 统计与输入一致：总卷数、入账书数、缺口条数、五类计数逐条对账。 */
    @Test
    fun `stats match input`() {
        val skeleton = SkeletonIndex.parse(skeletonText)
        val gaps = GapIndex.parse(gapText)
        val stats = SkeletonStats.build(skeleton, gaps)

        assertEquals(6, stats.totalVolumes)
        assertEquals(3, stats.enteredBooks)
        assertEquals(5, stats.gapCount)
        assertEquals(1, stats.countFor("缺卷"))
        assertEquals(1, stats.countFor("缺页"))
        assertEquals(1, stats.countFor("残文"))
        assertEquals(1, stats.countFor("卷次跳号"))
        assertEquals(1, stats.countFor("卷目与正文不符"))
        assertEquals(0, stats.countFor("不存在的类别"))
    }

    /** 附：目录树——在册书带出卷列表；未入账书出「未入账」占位节点，不是空数组伪装。 */
    @Test
    fun `tree marks unknown book as not entered`() {
        val skeleton = SkeletonIndex.parse(skeletonText)
        val gaps = GapIndex.parse(gapText)
        val tree = SkeletonTree.build(skeleton, gaps)

        val known = tree.book("丙书")
        assertTrue(known.entered)
        assertEquals("已入账", known.status)
        assertEquals(1, known.volumes.size)

        val unknown = tree.book("水经注")
        assertTrue(!unknown.entered)
        assertEquals("未入账", unknown.status)
        assertTrue(unknown.volumes.isEmpty())

        val titles = tree.tree().map { it.book }
        assertTrue(titles.contains("丙书"))
    }
}
