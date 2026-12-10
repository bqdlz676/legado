package io.legado.app.core.shelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ShelfOrderPolicy] 回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把既有公开入口尚未被 [ShelfOrderPolicyTest]
 * 钉死的分支逐条补钉：每条断言注释标注被 pin 的源码文件与行号；分组 / 排序常量沿用既有实现。
 *
 * 〔与既有测试分工〕四类主键升降序、中文 UTF-16 序、稳定排序、id 兜底、系列 / 标签主分组
 * 已由 [ShelfOrderPolicyTest] 覆盖；本件只补：空表 / 单元素、空白折叠比较、纯空白标签回落、
 * 系列组首现次序、入参不被改写、同标题 id 兜底、冻结常量取值。
 */
class ShelfOrderPolicyPinContractTest {

    private fun entry(
        id: String,
        title: String = id,
        author: String = "作者$id",
        lastReadTime: Long = 0L,
        addedTime: Long = 0L,
        series: String? = null,
        tags: List<String> = emptyList(),
    ) = ShelfBookEntry(
        id = id,
        title = title,
        author = author,
        lastReadTime = lastReadTime,
        addedTime = addedTime,
        series = series,
        tags = tags,
        progress = 0f,
        isNew = false,
    )

    // ---- 边界：空表 / 单元素 ----

    /** 空书目排序返回空列表，不造默认序、不抛异常。 */
    @Test
    fun pin_sortEmptyList_returnsEmpty() {
        // ShelfOrderPolicy.kt:110 sort 对空列表 sortedWith 原样返回空序列
        val sorted = ShelfOrderPolicy.sort(emptyList(), ShelfOrderKey.TITLE)
        assertTrue(sorted.isEmpty())
    }

    /** 单元素排序结果保持原样，主键比较与兜底键都不改动其位置。 */
    @Test
    fun pin_sortSingleElement_keptAsIs() {
        // ShelfOrderPolicy.kt:110-114 单元素无并列对象，结果即自身
        val only = entry("solo", title = "唯一")
        val sorted = ShelfOrderPolicy.sort(listOf(only), ShelfOrderKey.AUTHOR)
        assertEquals(listOf("solo"), sorted.map { it.id })
    }

    // ---- 文本比较空白折叠 ----

    /** 标题先折叠首尾与内部空白再比较；折叠后相等回落 id 兜底，不把空白差异当主键差。 */
    @Test
    fun pin_whitespaceFoldedBeforePrimaryCompare() {
        // ShelfOrderPolicy.kt:102-103 compareText 先 trim + 压缩内部空白再 compareTo
        val spaced = entry("b", title = "A  B")
        val folded = entry("a", title = "A B")
        val sorted = ShelfOrderPolicy.sort(listOf(spaced, folded), ShelfOrderKey.TITLE)
        // 主键折叠后相等 → :113 按 id 字典序兜底：a 在 b 前
        assertEquals(listOf("a", "b"), sorted.map { it.id })
    }

    // ---- 分组边界：纯空白标签 ----

    /** 标签全为空白字符视同无标签，回落「未标签」组，条目不丢。 */
    @Test
    fun pin_blankOnlyTagsFallBackToNoTag() {
        // ShelfOrderPolicy.kt:136 tags.map{trim}.filter{isNotBlank} 全空
        // ShelfOrderPolicy.kt:138 回落 GROUP_NO_TAG
        val book = entry("a", tags = listOf("  ", "\t"))
        val groups = ShelfOrderPolicy.group(listOf(book), ShelfGroupMode.TAG)
        assertEquals(listOf("a"), groups[ShelfOrderPolicy.GROUP_NO_TAG]!!.map { it.id })
        assertTrue(groups.keys.none { it.isBlank() })
    }

    // ---- 系列组首现次序 ----

    /** 系列组键按首次出现顺序收录（LinkedHashMap），不按字典序重排。 */
    @Test
    fun pin_seriesGroupOrderFollowsFirstAppearance() {
        // ShelfOrderPolicy.kt:129-130 groupBy 保留 encounter 顺序
        val books = listOf(
            entry("a", series = "乙"),
            entry("b", series = "甲"),
            entry("c", series = "乙"),
        )
        val groups = ShelfOrderPolicy.group(books, ShelfGroupMode.SERIES)
        assertEquals(listOf("乙", "甲"), groups.keys.toList())
    }

    // ---- 纯函数：入参不改写 ----

    /** 排序返回新列表；调用方传入的原列表相对顺序不被就地改写。 */
    @Test
    fun pin_sortDoesNotMutateInputList() {
        // ShelfOrderPolicy.kt:108 KDoc：返回新列表，输入列表本身不被改写（纯函数）
        val input = listOf(
            entry("b", lastReadTime = 100L),
            entry("a", lastReadTime = 900L),
            entry("c", lastReadTime = 500L),
        )
        val originalIds = input.map { it.id }
        ShelfOrderPolicy.sort(input, ShelfOrderKey.LAST_READ)
        assertEquals(originalIds, input.map { it.id })
    }

    // ---- 同标题 id 兜底 ----

    /** 标题完全相等时按 id 字典序兜底；同输入两次结果一致，不随集合序抖动。 */
    @Test
    fun pin_equalTitleTieBrokenByIdAscending() {
        // ShelfOrderPolicy.kt:113 primary == 0 → a.id.compareTo(b.id)
        val second = entry("b", title = "同题")
        val first = entry("a", title = "同题")
        val once = ShelfOrderPolicy.sort(listOf(second, first), ShelfOrderKey.TITLE)
        val twice = ShelfOrderPolicy.sort(listOf(second, first), ShelfOrderKey.TITLE)
        assertEquals(listOf("a", "b"), once.map { it.id })
        assertEquals(once.map { it.id }, twice.map { it.id })
    }

    // ---- 冻结常量取值 ----

    /** 三个分组兜底名沿用既有实现，不新增口径；钉当前取值防漂移。 */
    @Test
    fun pin_groupConstantsFrozen() {
        // ShelfOrderPolicy.kt:70 GROUP_NONE = "全部"
        assertEquals("全部", ShelfOrderPolicy.GROUP_NONE)
        // ShelfOrderPolicy.kt:73 GROUP_NO_SERIES = "未分系列"
        assertEquals("未分系列", ShelfOrderPolicy.GROUP_NO_SERIES)
        // ShelfOrderPolicy.kt:76 GROUP_NO_TAG = "未标签"
        assertEquals("未标签", ShelfOrderPolicy.GROUP_NO_TAG)
    }
}
