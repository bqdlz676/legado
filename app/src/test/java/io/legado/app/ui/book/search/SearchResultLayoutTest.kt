package io.legado.app.ui.book.search

import io.legado.app.ui.book.explore.BookRowUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchResultLayoutTest {

    @Test
    fun metadataRowsAreIndependentlyConstrained() {
        // 旧 XML 链：tv_author 顶锚 tv_name → ll_kind 顶锚 tv_author →
        // tv_lasted 顶锚 ll_kind → tv_introduce 顶锚 tv_lasted；
        // 契约以 metadataOrder 自上而下序位收口同一条元信息链。
        assertEquals(
            listOf(
                BookRowUiState.MetadataSlot.Author,
                BookRowUiState.MetadataSlot.Labels,
                BookRowUiState.MetadataSlot.Lasted,
                BookRowUiState.MetadataSlot.Intro,
            ),
            BookRowUiState.metadataChain,
        )
        val state = sampleRow()
        assertEquals(BookRowUiState.metadataChain, state.metadataOrder)
    }

    @Test
    fun rowUsesLogicalDirectionConstraintsForRtl() {
        val chain = BookRowUiState.titleRowChain

        // 旧 XML 起始链：iv_cover start→parent → iv_in_bookshelf start→end(cover) →
        // iv_read_record start→end(书架圆点) → bv_originCount end→parent；
        // 契约序位同链，徽标居链末（逻辑 end）。
        assertEquals(BookRowUiState.TitleSlot.Cover, chain[0])
        assertEquals(BookRowUiState.TitleSlot.ShelfIndicator, chain[1])
        assertEquals(BookRowUiState.TitleSlot.RecordIndicator, chain[2])
        assertEquals(BookRowUiState.TitleSlot.Name, chain[3])
        assertEquals(BookRowUiState.TitleSlot.OriginBadge, chain.last())

        // RTL 翻转只写 isRtl 快照；链序位不在契约层镜像（镜像由 Compose start/end 承担）。
        val ltr = sampleRow(isRtl = false)
        val rtl = sampleRow(isRtl = true)
        assertEquals(ltr.titleRow, rtl.titleRow)
        assertTrue(!ltr.isRtl)
        assertTrue(rtl.isRtl)
    }

    @Test
    fun titleRowChainsIndicatorsBeforeName() {
        val chain = BookRowUiState.titleRowChain
        val nameIndex = chain.indexOf(BookRowUiState.TitleSlot.Name)

        // 旧 XML：tv_name 的 start-to-end 锚点为 iv_read_record；两个指示符均排在书名之前，
        // 记录圆点紧邻书名左侧（LTR 口径）。
        assertTrue(chain.indexOf(BookRowUiState.TitleSlot.ShelfIndicator) < nameIndex)
        assertTrue(chain.indexOf(BookRowUiState.TitleSlot.RecordIndicator) < nameIndex)
        assertEquals(BookRowUiState.TitleSlot.RecordIndicator, chain[nameIndex - 1])
    }

    @Test
    fun coverStaysCenteredWhenMetadataGrowsBeyondItsHeight() {
        val state = sampleRow()

        // 旧 XML：tv_introduce maxLines=3；iv_cover vertical_bias=0.5 垂直居中；
        // 封面档宽 80dp × 高 110dp。
        assertEquals(BookRowUiState.INTRO_MAX_LINES, state.introMaxLines)
        assertEquals(3, state.introMaxLines)
        assertTrue(state.coverVerticalCentered)
        assertEquals(BookRowUiState.COVER_WIDTH_DP, state.coverWidthDp)
        assertEquals(80, state.coverWidthDp)
        assertEquals(BookRowUiState.COVER_HEIGHT_DP, state.coverHeightDp)
        assertEquals(110, state.coverHeightDp)
    }

    private fun sampleRow(isRtl: Boolean = false): BookRowUiState =
        BookRowUiState.from(
            name = "书名",
            author = "作者",
            latestChapterTitle = "最新章",
            intro = "简介",
            kinds = listOf("标签"),
            shelfIndicatorVisible = true,
            recordIndicatorVisible = false,
            originCount = 3,
            isRtl = isRtl,
        )
}
