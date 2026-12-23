package io.legado.app.ui.widget

import io.legado.app.ui.book.explore.BookRowUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LabelsBarLayoutTest {

    @Test
    fun `search and explore results wrap labels within the available width`() {
        val state = LabelsRowUiState.from(listOf("小说", "文学"))

        // 旧 XML ll_kind：flexDirection=row / flexWrap=wrap / justifyContent=flex_start /
        // alignItems=center；契约收口为方向 / 换行 / 主轴交叉轴对齐与横纵间距档位。
        assertTrue(state.wrap)
        assertEquals(LabelsRowUiState.Direction.Row, state.direction)
        assertEquals(LabelsRowUiState.Justify.FlexStart, state.justifyContent)
        assertEquals(LabelsRowUiState.Align.Center, state.alignItems)
        assertEquals(2, LabelsRowUiState.TAG_GAP_DP)
        assertEquals(2, LabelsRowUiState.TAG_LINE_GAP_DP)
        assertEquals(listOf("小说", "文学"), state.labels)
        assertEquals(listOf(false, false), state.selected)

        // 旧 XML 顶锚 tv_author：标签行在元信息链中紧随作者行（跨件序位回链 BookRowUiState）。
        assertEquals(
            BookRowUiState.MetadataSlot.Author,
            BookRowUiState.metadataChain[0],
        )
        assertEquals(
            BookRowUiState.MetadataSlot.Labels,
            BookRowUiState.metadataChain[1],
        )
    }

    @Test
    fun `labels use flexbox and logical spacing`() {
        val source = File(
            repositoryRoot,
            "app/src/main/java/io/legado/app/ui/widget/LabelsBar.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        assertTrue(source.contains(": FlexboxLayout(context, attrs)"))
        assertTrue(source.contains("FlexboxLayout.LayoutParams("))
        assertTrue(source.contains("marginEnd ="))
        assertTrue(source.contains("flexWrap == FlexWrap.NOWRAP"))
        assertFalse(source.contains("setMargins("))
        assertFalse(source.contains("rightMargin"))
    }

    private val repositoryRoot: File by lazy {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }
}
