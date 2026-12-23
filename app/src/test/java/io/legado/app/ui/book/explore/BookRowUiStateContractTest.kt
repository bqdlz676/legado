package io.legado.app.ui.book.explore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 搜索 / 发现结果行纯数据契约守门单测（R67 接线件）。
 *
 * 覆盖口径（纯 JVM，不实例化 Compose、不触 Android View）：
 * - 元信息链自上而下序位：作者 → 标签 → 最新章 → 简介；
 * - 标题行链：两个指示符均在书名之前，来源数徽标锚逻辑 end（链末位）；
 * - RTL 翻转只写快照 `isRtl`，链序位不在契约层镜像（镜像由 Compose start/end 承担）；
 * - 简介行数 3、封面 80×110、封面垂直居中；空最新章归一为 null；
 * - 来源数 0 时契约只回存 0，徽标可见闸门在桥件（`originCount > 0`）。
 *
 * 断言依据：`BookRowUiState.kt`（main）常量与 `from(...)` 实现逐条对应，见回执 R71。
 */
class BookRowUiStateContractTest {

    private fun sampleState(isRtl: Boolean = false, originCount: Int = 3): BookRowUiState =
        BookRowUiState.from(
            name = "书名",
            author = "作者",
            latestChapterTitle = "最新章",
            intro = "简介",
            kinds = listOf("标签"),
            shelfIndicatorVisible = true,
            recordIndicatorVisible = false,
            originCount = originCount,
            isRtl = isRtl,
        )

    @Test
    fun `metadata order pins author labels lasted intro chain`() {
        val state = sampleState()

        assertEquals(
            listOf(
                BookRowUiState.MetadataSlot.Author,
                BookRowUiState.MetadataSlot.Labels,
                BookRowUiState.MetadataSlot.Lasted,
                BookRowUiState.MetadataSlot.Intro,
            ),
            state.metadataOrder,
        )
        assertEquals(BookRowUiState.metadataChain, state.metadataOrder)
    }

    @Test
    fun `both indicators precede name in title chain`() {
        val chain = BookRowUiState.titleRowChain
        val nameIndex = chain.indexOf(BookRowUiState.TitleSlot.Name)

        assertTrue(nameIndex > 0)
        assertTrue(
            chain.indexOf(BookRowUiState.TitleSlot.ShelfIndicator) < nameIndex,
        )
        assertTrue(
            chain.indexOf(BookRowUiState.TitleSlot.RecordIndicator) < nameIndex,
        )
    }

    @Test
    fun `origin badge sits at logical end of title chain`() {
        assertEquals(
            BookRowUiState.TitleSlot.OriginBadge,
            BookRowUiState.titleRowChain.last(),
        )
    }

    @Test
    fun `title and metadata chains do not mirror under rtl flip`() {
        val ltr = sampleState(isRtl = false)
        val rtl = sampleState(isRtl = true)

        assertEquals(ltr.titleRow, rtl.titleRow)
        assertEquals(ltr.metadataOrder, rtl.metadataOrder)
    }

    @Test
    fun `from pins intro lines cover size and vertical centering`() {
        val state = sampleState()

        assertEquals(BookRowUiState.INTRO_MAX_LINES, state.introMaxLines)
        assertEquals(3, state.introMaxLines)
        assertEquals(BookRowUiState.COVER_WIDTH_DP, state.coverWidthDp)
        assertEquals(80, state.coverWidthDp)
        assertEquals(BookRowUiState.COVER_HEIGHT_DP, state.coverHeightDp)
        assertEquals(110, state.coverHeightDp)
        assertTrue(state.coverVerticalCentered)
    }

    @Test
    fun `zero origin count rounds back without a badge-visible flag`() {
        val state = sampleState(originCount = 0)

        assertEquals(0, state.originCount)
        // 纯契约不设 badgeVisible 字段；可见闸门在桥件 BookRow（originCount > 0 才渲染徽标）。
    }

    @Test
    fun `blank latest chapter title normalizes to null`() {
        val state = BookRowUiState.from(
            name = "书名",
            author = "作者",
            latestChapterTitle = "",
            intro = "简介",
            kinds = emptyList(),
            shelfIndicatorVisible = false,
            recordIndicatorVisible = false,
            originCount = 0,
            isRtl = false,
        )

        assertNull(state.latestChapterTitle)
    }
}
