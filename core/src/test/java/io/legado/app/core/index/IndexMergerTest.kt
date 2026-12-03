package io.legado.app.core.index

import io.legado.app.core.index.IndexMergeState.IndexMergeEntry
import io.legado.app.core.index.IndexMergeState.IndexMergeRejectReason
import io.legado.app.core.index.IndexMergeState.IndexMergeResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [IndexMerger] 同音同形条目归并与代表项裁决纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：同拼音键且同首字并组、不同首字不并、不同拼音不并、代表项
 * 三键裁决（次数升序 → 长度升序 → 键名升序）、组内键序稳定、组间序稳定、六类拒绝带原因
 * 与 detail、幂等、空输入、单条目、大样本抽样、组数上限。
 */
class IndexMergerTest {

    private fun entry(
        key: String,
        displayName: String,
        pinyinKey: String,
        source: String = "test",
        occurrence: Int = 0,
    ) = IndexMergeEntry(
        key = key,
        displayName = displayName,
        pinyinKey = pinyinKey,
        source = source,
        occurrence = occurrence,
    )

    private fun mergedOf(result: IndexMergeResult) = when (result) {
        is IndexMergeResult.Merged -> result
        else -> error("预期 Merged，实际 $result")
    }

    private fun rejectedOf(result: IndexMergeResult) = when (result) {
        is IndexMergeResult.Rejected -> result
        else -> error("预期 Rejected，实际 $result")
    }

    @Test
    fun `全不相并_三条目各自成组`() {
        val result = mergedOf(
            IndexMerger.merge(
                listOf(
                    entry("k1", "诸葛亮", "zhu ge liang"),
                    entry("k2", "曹操", "cao cao"),
                    entry("k3", "孙权", "sun quan"),
                ),
            ),
        )
        assertEquals(3, result.groups.size)
        assertEquals(3, result.entryCount)
        assertTrue(result.groups.all { it.memberKeys.isEmpty() })
    }

    @Test
    fun `两并一_同拼音同首字并入一组`() {
        val result = mergedOf(
            IndexMerger.merge(
                listOf(
                    entry("k1", "孔明", "kong ming"),
                    entry("k2", "孔明", "kong ming"),
                ),
            ),
        )
        assertEquals(1, result.groups.size)
        assertEquals(1, result.groups.first().memberKeys.size)
        assertEquals("k2", result.groups.first().memberKeys.first())
    }

    @Test
    fun `三并一_同拼音同首字并入一组`() {
        val result = mergedOf(
            IndexMerger.merge(
                listOf(
                    entry("k1", "甲一", "jia"),
                    entry("k2", "甲二", "jia"),
                    entry("k3", "甲三", "jia"),
                ),
            ),
        )
        assertEquals(1, result.groups.size)
        assertEquals(2, result.groups.first().memberKeys.size)
        assertEquals(listOf("k2", "k3"), result.groups.first().memberKeys)
    }

    @Test
    fun `不同首字不并_同拼音首字分立两组`() {
        val result = mergedOf(
            IndexMerger.merge(
                listOf(
                    entry("k1", "同甲", "tong"),
                    entry("k2", "童乙", "tong"),
                ),
            ),
        )
        assertEquals(2, result.groups.size)
    }

    @Test
    fun `同音不同形不并_拼音异首字同仍分立两组`() {
        val result = mergedOf(
            IndexMerger.merge(
                listOf(
                    entry("k1", "甲一", "jia yi"),
                    entry("k2", "甲二", "jia er"),
                ),
            ),
        )
        assertEquals(2, result.groups.size)
    }

    @Test
    fun `代表项按出现次数升序选取`() {
        val result = mergedOf(
            IndexMerger.merge(
                listOf(
                    entry("wu", "甲五", "jia", occurrence = 5),
                    entry("er", "甲二", "jia", occurrence = 2),
                ),
            ),
        )
        assertEquals("er", result.groups.first().representative.key)
        assertEquals(2, result.groups.first().representative.occurrence)
    }

    @Test
    fun `次数相同按显示名长度升序选取`() {
        val result = mergedOf(
            IndexMerger.merge(
                listOf(
                    entry("long", "甲长长", "jia", occurrence = 0),
                    entry("short", "甲短", "jia", occurrence = 0),
                ),
            ),
        )
        assertEquals("short", result.groups.first().representative.key)
        assertEquals(2, result.groups.first().representative.displayName.trim().length)
    }

    @Test
    fun `长度相同按键名升序选取`() {
        val result = mergedOf(
            IndexMerger.merge(
                listOf(
                    entry("b", "甲b", "jia", occurrence = 0),
                    entry("a", "甲a", "jia", occurrence = 0),
                ),
            ),
        )
        assertEquals("a", result.groups.first().representative.key)
    }

    @Test
    fun `组内键列表按键名稳定升序`() {
        val result = mergedOf(
            IndexMerger.merge(
                listOf(
                    entry("rep", "甲R", "jia", occurrence = 0),
                    entry("c", "甲C", "jia", occurrence = 1),
                    entry("a", "甲A", "jia", occurrence = 1),
                    entry("b", "甲B", "jia", occurrence = 1),
                ),
            ),
        )
        val group = result.groups.first()
        assertEquals("rep", group.representative.key)
        assertEquals(listOf("a", "b", "c"), group.memberKeys)
    }

    @Test
    fun `组间按代表键字典序稳定升序`() {
        val result = mergedOf(
            IndexMerger.merge(
                listOf(
                    entry("z", "甲z", "zhi"),
                    entry("a", "甲a", "jia"),
                ),
            ),
        )
        assertEquals(2, result.groups.size)
        assertEquals("a", result.groups[0].representative.key)
        assertEquals("z", result.groups[1].representative.key)
    }

    @Test
    fun `条目键重复_整体拒绝并带原因与detail`() {
        val result = rejectedOf(
            IndexMerger.merge(
                listOf(
                    entry("dup", "甲一", "jia"),
                    entry("dup", "甲二", "jia"),
                ),
            ),
        )
        assertEquals(IndexMergeRejectReason.DUPLICATE_KEY, result.reason)
        assertTrue(result.detail.isNotBlank())
        assertTrue(result.detail.contains("dup"))
    }

    @Test
    fun `拼音键为空_整体拒绝`() {
        val result = rejectedOf(
            IndexMerger.merge(
                listOf(entry("k1", "甲一", "   ")),
            ),
        )
        assertEquals(IndexMergeRejectReason.EMPTY_PINYIN_KEY, result.reason)
        assertTrue(result.detail.contains("k1"))
    }

    @Test
    fun `显示名为空_整体拒绝`() {
        val result = rejectedOf(
            IndexMerger.merge(
                listOf(entry("k1", "  ", "jia")),
            ),
        )
        assertEquals(IndexMergeRejectReason.EMPTY_DISPLAY_NAME, result.reason)
        assertTrue(result.detail.contains("k1"))
    }

    @Test
    fun `条目数超上限_整体拒绝`() {
        val cap = IndexMergeState.MAX_MERGE_ENTRIES
        val input = (0..cap).map { i ->
            entry("e$i", "条$i", "p$i")
        }
        val result = rejectedOf(IndexMerger.merge(input))
        assertEquals(IndexMergeRejectReason.OVER_ENTRY_LIMIT, result.reason)
        assertTrue(result.detail.contains(cap.toString()))
    }

    @Test
    fun `空输入_整体拒绝`() {
        val result = rejectedOf(IndexMerger.merge(emptyList()))
        assertEquals(IndexMergeRejectReason.EMPTY_INPUT, result.reason)
        assertTrue(result.detail.isNotBlank())
    }

    @Test
    fun `单条目_自成一组成员键为空`() {
        val result = mergedOf(
            IndexMerger.merge(listOf(entry("only", "甲一", "jia"))),
        )
        assertEquals(1, result.groups.size)
        assertTrue(result.groups.first().memberKeys.isEmpty())
        assertEquals("only", result.groups.first().representative.key)
    }

    @Test
    fun `幂等_两次合并结论逐字段一致`() {
        val input = listOf(
            entry("k1", "甲一", "jia", occurrence = 3),
            entry("k2", "甲二", "jia", occurrence = 1),
            entry("k3", "乙一", "yi", occurrence = 0),
            entry("k4", "甲三", "jia", occurrence = 1),
        )
        val first = mergedOf(IndexMerger.merge(input))
        val second = mergedOf(IndexMerger.merge(input.reversed()))
        assertEquals(
            first.groups.map { it.representative.key to it.memberKeys },
            second.groups.map { it.representative.key to it.memberKeys },
        )
        assertEquals(first.entryCount, second.entryCount)
    }

    @Test
    fun `大样本抽样_分组代表项与排序稳定`() {
        val distinct = (0 until 60).map { i ->
            entry("d$i", "字$i", "py$i", occurrence = i % 7)
        }
        val cluster = listOf(
            entry("c1", "共一", "gong", occurrence = 4),
            entry("c2", "共二", "gong", occurrence = 1),
            entry("c3", "共三", "gong", occurrence = 2),
            entry("c4", "共四", "gong", occurrence = 1),
        )
        val result = mergedOf(IndexMerger.merge(distinct + cluster))
        assertEquals(64, result.entryCount)
        assertEquals(61, result.groups.size)
        val clusterGroup = result.groups.first { it.representative.pinyinKey == "gong" }
        assertEquals("c2", clusterGroup.representative.key)
        assertEquals(listOf("c3", "c4", "c1").sorted(), clusterGroup.memberKeys)
        val repKeys = result.groups.map { it.representative.key }
        assertEquals(repKeys, repKeys.sorted())
    }

    @Test
    fun `组数超上限_整体拒绝`() {
        val cap = IndexMergeState.MAX_MERGE_GROUPS
        val input = (0..cap).map { i ->
            entry("g$i", "组$i", "py$i")
        }
        val result = rejectedOf(IndexMerger.merge(input))
        assertEquals(IndexMergeRejectReason.OVER_GROUP_LIMIT, result.reason)
        assertTrue(result.detail.contains(cap.toString()))
    }

    @Test
    fun `拒绝态事件留痕_不静默吞掉边界`() {
        val result = rejectedOf(
            IndexMerger.merge(
                listOf(
                    entry("k1", "甲一", "jia"),
                    entry("k1", "甲二", "jia"),
                ),
            ),
        )
        assertFalse(result.events.isEmpty())
        assertTrue(result.events.any { it is IndexMergeState.IndexMergeEvent.DuplicateKey })
    }
}
