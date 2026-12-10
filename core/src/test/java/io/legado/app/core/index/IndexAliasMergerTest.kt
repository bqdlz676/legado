package io.legado.app.core.index

import io.legado.app.core.index.IndexAliasState.AliasConflict
import io.legado.app.core.index.IndexAliasState.AliasEntry
import io.legado.app.core.index.IndexAliasState.AliasMergeResult
import io.legado.app.core.index.IndexAliasState.RejectReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [IndexAliasMerger] 别名归并与排序纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：别名归一挂主、自并拒绝、双主冲突并列不替选、冲突别名剥离、
 * 别名环拒绝带路径、环外条目保留、上限截断、三键稳定排序、同主累加 / 取最小 / 别名并集、
 * 归一（全半角 + 大小写 + 空白）、去重、空输入与单条、幂等、冲突与正常共存。
 */
class IndexAliasMergerTest {

    private fun entry(
        mainName: String,
        aliases: List<String> = emptyList(),
        occurrence: Int = 0,
        firstChapterOrder: Int = 0,
    ) = AliasEntry(
        mainName = mainName,
        aliases = aliases,
        occurrence = occurrence,
        firstChapterOrder = firstChapterOrder,
    )

    private fun mergedOf(result: AliasMergeResult) = when (result) {
        is AliasMergeResult.Merged -> result
        else -> error("预期 Merged，实际 $result")
    }

    private fun conflictOf(result: AliasMergeResult) = when (result) {
        is AliasMergeResult.Conflict -> result
        else -> error("预期 Conflict，实际 $result")
    }

    private fun cycleOf(result: AliasMergeResult) = when (result) {
        is AliasMergeResult.CycleRejected -> result
        else -> error("预期 CycleRejected，实际 $result")
    }

    private fun cappedOf(result: AliasMergeResult) = when (result) {
        is AliasMergeResult.Capped -> result
        else -> error("预期 Capped，实际 $result")
    }

    private fun rejectedOf(result: AliasMergeResult) = when (result) {
        is AliasMergeResult.Rejected -> result
        else -> error("预期 Rejected，实际 $result")
    }

    @Test
    fun `基本归并_别名挂到主条目下`() {
        val result = mergedOf(IndexAliasMerger.merge(entry("诸葛亮", listOf("孔明", "卧龙"))))
        assertEquals(1, result.entries.size)
        val e = result.entries.first()
        assertEquals("诸葛亮", e.mainName)
        assertEquals(listOf("孔明", "卧龙"), e.aliases)
    }

    @Test
    fun `别名计数_主条目数与别名总数留痕`() {
        val result = mergedOf(
            IndexAliasMerger.merge(
                listOf(
                    entry("诸葛亮", listOf("孔明", "卧龙")),
                    entry("司马懿", listOf("仲达")),
                ),
            ),
        )
        assertEquals(2, result.mainCount)
        assertEquals(3, result.mergedAliasCount)
    }

    @Test
    fun `自并拒绝_别名与主名相同_原因码SELF_ALIAS`() {
        val result = rejectedOf(IndexAliasMerger.merge(entry("诸葛亮", listOf("诸葛亮"))))
        assertEquals(RejectReason.SELF_ALIAS, result.reason)
        assertEquals(listOf("诸葛亮"), result.rawMainNames)
    }

    @Test
    fun `双主冲突_同一别名指向两个主条_并列不替选`() {
        val result = conflictOf(
            IndexAliasMerger.merge(
                listOf(
                    entry("诸葛亮", listOf("孔明")),
                    entry("诸葛孔明", listOf("孔明")),
                ),
            ),
        )
        assertEquals(1, result.conflicts.size)
        val conflict: AliasConflict = result.conflicts.first()
        assertEquals("孔明", conflict.alias)
        assertEquals(setOf("诸葛亮", "诸葛孔明"), conflict.mainKeys.toSet())
        assertEquals(2, conflict.mainKeys.size)
    }

    @Test
    fun `别名环拒绝_带首尾相接环路径`() {
        val result = cycleOf(
            IndexAliasMerger.merge(
                listOf(
                    entry("甲", listOf("乙")),
                    entry("乙", listOf("丙")),
                    entry("丙", listOf("甲")),
                ),
            ),
        )
        assertEquals("甲", result.cycle.first())
        assertEquals("甲", result.cycle.last())
        assertTrue(result.cycle.contains("乙"))
        assertTrue(result.cycle.contains("丙"))
    }

    @Test
    fun `上限截断_五百零一条_Capped丢弃一条且保留五百条`() {
        val batch = (0..500).map { entry("条目$it") }
        val result = cappedOf(IndexAliasMerger.merge(batch))
        assertEquals(500, result.entries.size)
        assertEquals(500, result.mainCount)
        assertEquals(1, result.dropped)
    }

    @Test
    fun `排序三键_次数降序首现序升序主名字典序升序`() {
        val result = mergedOf(
            IndexAliasMerger.merge(
                listOf(
                    entry("张飞", occurrence = 9, firstChapterOrder = 1),
                    entry("刘备", occurrence = 5, firstChapterOrder = 1),
                    entry("关羽", occurrence = 5, firstChapterOrder = 2),
                    entry("A项", occurrence = 5, firstChapterOrder = 1),
                ),
            ),
        )
        assertEquals(listOf("张飞", "A项", "刘备", "关羽"), result.entries.map { it.mainName })
    }

    @Test
    fun `幂等_两次归并结果逐字段一致`() {
        val batch = listOf(
            entry("诸葛亮", listOf("孔明"), occurrence = 4, firstChapterOrder = 2),
            entry("典韦", occurrence = 1, firstChapterOrder = 5),
        )
        val first = IndexAliasMerger.merge(batch)
        val second = IndexAliasMerger.merge(batch)
        assertEquals(first, second)
    }

    @Test
    fun `空输入_归并空表_主条目数与别名数为零`() {
        val result = mergedOf(IndexAliasMerger.merge(emptyList()))
        assertTrue(result.entries.isEmpty())
        assertEquals(0, result.mainCount)
        assertEquals(0, result.mergedAliasCount)
    }

    @Test
    fun `单条无别名_归并一条别名空表`() {
        val result = mergedOf(IndexAliasMerger.merge(entry("典韦")))
        assertEquals(1, result.entries.size)
        assertTrue(result.entries.first().aliases.isEmpty())
    }

    @Test
    fun `全角半角归一_全角主名并入半角主名同组`() {
        val result = mergedOf(
            IndexAliasMerger.merge(
                listOf(
                    entry("sparta", listOf("斯巴达")),
                    entry("ＳＰＡＲＴＡ"),
                ),
            ),
        )
        assertEquals(1, result.entries.size)
        assertEquals("sparta", result.entries.first().mainKey)
        assertEquals(listOf("斯巴达"), result.entries.first().aliases)
    }

    @Test
    fun `大小写折叠_大小写不同主名并入同组`() {
        val result = mergedOf(
            IndexAliasMerger.merge(
                listOf(
                    entry("ZhuGe"),
                    entry("zhuge"),
                ),
            ),
        )
        assertEquals(1, result.entries.size)
        assertEquals("zhuge", result.entries.first().mainKey)
    }

    @Test
    fun `多条同主_次数累加首现序取最小别名取并集`() {
        val result = mergedOf(
            IndexAliasMerger.merge(
                listOf(
                    entry("曹操", listOf("孟德"), occurrence = 3, firstChapterOrder = 5),
                    entry("曹操", listOf("阿瞒"), occurrence = 2, firstChapterOrder = 2),
                ),
            ),
        )
        assertEquals(1, result.entries.size)
        val e = result.entries.first()
        assertEquals(5, e.occurrence)
        assertEquals(2, e.firstChapterOrder)
        assertEquals(listOf("孟德", "阿瞒"), e.aliases)
    }

    @Test
    fun `冲突与正常共存_干净条目随冲突结果保留`() {
        val result = conflictOf(
            IndexAliasMerger.merge(
                listOf(
                    entry("诸葛亮", listOf("孔明")),
                    entry("诸葛孔明", listOf("孔明")),
                    entry("典韦"),
                ),
            ),
        )
        assertEquals(1, result.conflicts.size)
        assertTrue(result.entries.any { it.mainName == "典韦" })
    }

    @Test
    fun `空主名拒绝_纯空白主名_原因码EMPTY_MAIN`() {
        val result = rejectedOf(IndexAliasMerger.merge(entry("   ")))
        assertEquals(RejectReason.EMPTY_MAIN, result.reason)
        assertEquals(listOf("   "), result.rawMainNames)
    }

    @Test
    fun `别名去重_同一别名重复出现只留一条`() {
        val result = mergedOf(IndexAliasMerger.merge(entry("吕布", listOf("奉先", "奉先"))))
        assertEquals(listOf("奉先"), result.entries.first().aliases)
    }

    @Test
    fun `纯空白别名_归一后剔除不挂主条`() {
        val result = mergedOf(IndexAliasMerger.merge(entry("貂蝉", listOf("   ", "王允之女"))))
        assertEquals(listOf("王允之女"), result.entries.first().aliases)
    }

    @Test
    fun `冲突别名不静默挂主_保留条目别名表剥离冲突别名`() {
        val result = conflictOf(
            IndexAliasMerger.merge(
                listOf(
                    entry("诸葛亮", listOf("孔明")),
                    entry("诸葛孔明", listOf("孔明")),
                ),
            ),
        )
        result.entries.forEach { assertFalse(it.aliases.contains("孔明")) }
    }

    @Test
    fun `环路外条目保留_环上条目剔除干净条目仍产出`() {
        val result = cycleOf(
            IndexAliasMerger.merge(
                listOf(
                    entry("甲", listOf("乙")),
                    entry("乙", listOf("丙")),
                    entry("丙", listOf("甲")),
                    entry("典韦"),
                ),
            ),
        )
        assertTrue(result.entries.any { it.mainName == "典韦" })
        assertFalse(result.entries.any { it.mainName in listOf("甲", "乙", "丙") })
    }

    @Test
    fun `事件留痕_自并与冲突各发对应事件`() {
        val result = conflictOf(
            IndexAliasMerger.merge(
                listOf(
                    entry("自并号", listOf("自并号")),
                    entry("诸葛亮", listOf("孔明")),
                    entry("诸葛孔明", listOf("孔明")),
                ),
            ),
        )
        assertTrue(result.events.any { it is IndexAliasState.AliasMergeEvent.SelfAliasRejected })
        assertTrue(result.events.any { it is IndexAliasState.AliasMergeEvent.ConflictDetected })
    }
}
