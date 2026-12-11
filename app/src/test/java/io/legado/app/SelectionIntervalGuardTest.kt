package io.legado.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SelectionIntervalGuardTest {

    @Test
    fun `selection interval returns before reading empty bounds`() {
        // Compose 多选态：SelectionState.intervalFill() 先判空再取 min/max，空选择不读下标边界。
        val state = File(
            sourceRoot,
            "io/legado/app/ui/components/SelectionActionBar.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val stateStart = state.indexOf("fun intervalFill(")
        val stateGuard = state.indexOf("if (positions.isEmpty()) return", stateStart)
        val stateMin = state.indexOf("positions.min()", stateStart)
        assertTrue("missing intervalFill in SelectionActionBar.kt", stateStart >= 0)
        assertTrue("missing empty selection guard in SelectionActionBar.kt", stateGuard > stateStart)
        assertTrue("empty selection guard must precede positions.min()", stateGuard < stateMin)

        // 旧 RSS 适配器口径：checkSelectedInterval() 内先判空再 Collections.min。
        legacyAdapters.forEach { relativePath ->
            val source = File(sourceRoot, relativePath).readText().lines()
                .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
                .joinToString("\n")
            val methodStart = source.indexOf("fun checkSelectedInterval()")
            val guard = source.indexOf("if (selectedPosition.isEmpty()) return", methodStart)
            val min = source.indexOf("Collections.min(selectedPosition)", methodStart)

            assertTrue("missing checkSelectedInterval in $relativePath", methodStart >= 0)
            assertTrue("missing empty selection guard in $relativePath", guard > methodStart)
            assertTrue("empty selection guard must precede Collections.min in $relativePath", guard < min)
        }

        // 书源列表已 Compose 化，区间全选收口到 SourceManageViewModel.selectCheckedInterval()：
        // 同样必须先判空，再取 positions.min()/max()，空选择不得读下标边界。
        val viewModel = File(
            sourceRoot,
            "io/legado/app/ui/book/source/manage/SourceManageViewModel.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val methodStart = viewModel.indexOf("fun selectCheckedInterval()")
        val guard = viewModel.indexOf("if (positions.isEmpty()) return", methodStart)
        val min = viewModel.indexOf("positions.min()", methodStart)
        assertTrue("missing selectCheckedInterval in SourceManageViewModel.kt", methodStart >= 0)
        assertTrue("missing empty selection guard in SourceManageViewModel.kt", guard > methodStart)
        assertTrue("empty selection guard must precede positions.min()", guard < min)
    }

    @Test
    fun `book selection uses stable book urls`() {
        // Compose 多选态以 bookUrl 稳定键维护：键集合是 String 集，键提取器 keyOf 由宿主书卷传入。
        val state = File(
            sourceRoot,
            "io/legado/app/ui/components/SelectionActionBar.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(state.contains("mutableStateSetOf<String>"))
        assertTrue(state.contains("keyOf"))
        assertTrue(state.contains("selectedKeys.contains(keyOf("))

        val activity = File(
            sourceRoot,
            "io/legado/app/ui/book/manage/BookshelfManageActivity.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(activity.contains("keyOf = { it.bookUrl }"))
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        val legacyAdapters = listOf(
            "io/legado/app/ui/rss/source/manage/RssSourceAdapter.kt",
        )
    }
}
