package io.legado.app.ui.book.import

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ImportSelectionCountResetTest {

    @Test
    fun `successful imports reset selection through adapter callback`() {
        val localAction = mainAction(
            projectFile("src/main/java/io/legado/app/ui/book/import/local/ImportBookActivity.kt"),
            "\n    private fun alertDirectoryGroup",
        )
        val remoteAction = mainAction(
            projectFile("src/main/java/io/legado/app/ui/book/import/remote/RemoteBookActivity.kt")
        )

        // 改判据（2026-12-10）：本地导入早已改为文档集合（selected: HashSet<ImportBook>），
        // 复位靠回调里 this.selected.clear() + selectionTick/docsTick 刷新；远端仍走 adapter.selectAll(false)。
        // 但两者都禁止 adapter.selected.clear() / adapter.notifyDataSetChanged()——绕封装直接改集合会漏掉选中态刷新。
        assertTrue("本地导入成功后必须复位选中集合", localAction.contains("this.selected.clear()"))
        assertTrue("远端导入成功后必须复位选中集合", remoteAction.contains("adapter.selectAll(false)"))
        listOf(localAction, remoteAction).forEach { action ->
            assertFalse(action.contains("adapter.selected.clear()"))
            assertFalse(action.contains("adapter.notifyDataSetChanged()"))
        }
    }

    private fun mainAction(file: File, endMarker: String = "\n    private fun"): String {
        val source = file.readText()
        val start = source.indexOf("override fun onClickSelectBarMainAction()")
        val end = source.indexOf(endMarker, start)
        assertTrue(start >= 0)
        assertTrue(end > start)
        return source.substring(start, end)
    }

    private fun projectFile(pathInApp: String): File =
        sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
            ?: error("Missing project file: $pathInApp")
}
