package io.legado.app.ui.book.read.page

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ScrollReadPositionContractTest {

    @Test
    fun `applying preset updates the reader before reflecting radio selection`() {
        // R11：旧 RadioGroup（rgPageAnim）接收器随旧布局移除，不留双轨；预设点选逻辑
        // changeBgTextConfig 作为私有件保留。排序口径：翻页模式刷新 upPageAnim 先于配置
        // 广播 UP_CONFIG（旧 upView() 程序化回显单选态在 Compose 下由状态派生，无程序化 check）。
        val dialog = source("app/src/main/java/io/legado/app/ui/book/read/config/ReadStyleDialog.kt")
        val change = dialog.substringAfter("private fun changeBgTextConfig(")
            .substringBefore("private fun showBgTextConfig")
        val apply = change.indexOf("callBack?.upPageAnim(false)")
        assertTrue(apply >= 0)
        val broadcast = change.indexOf("postEvent(EventBus.UP_CONFIG, arrayListOf(1, 2, 5))")
        assertTrue(broadcast > apply)
        assertTrue(change.contains("if (index != oldIndex)"))
        assertTrue(
            change.contains("if (ReadBook.pageAnim() != oldPageAnim) callBack?.upPageAnim(false)")
        )
        assertTrue(change.contains("postEvent(EventBus.UPDATE_READ_ACTION_BAR, true)"))
        // 旧单选回显 / 重入闸双轨已清：壳层不再持有 RadioGroup 程序化 check 或监听回连。
        assertFalse(dialog.contains("rgPageAnim"))
        assertFalse(dialog.contains("updatingPageAnim"))
        assertFalse(dialog.contains("setOnCheckedChangeListener"))
    }

    @Test
    fun `initial content waits for the reader layout`() {
        val activity = source("app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt")
        val onPostCreate = activity.substringAfter("override fun onPostCreate")
            .substringBefore("override fun onNewIntent")
        val layout = onPostCreate.indexOf("readView.doOnLayout")
        val idle = onPostCreate.indexOf("Looper.myQueue().addIdleHandler")
        val init = onPostCreate.indexOf("viewModel.initData(intent)")

        assertTrue(layout >= 0)
        assertTrue(layout < idle)
        assertTrue(idle < init)
    }

    @Test
    fun `scroll reading saves and restores the first visible line`() {
        val activity = source("app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt")
        val onPause = activity.substringAfter("override fun onPause()")
            .substringBefore("override fun onCompatCreateOptionsMenu")
        assertTrue(onPause.contains("updateScrollReadPosition()"))
        assertTrue(onPause.contains("ReadBook.saveRead()"))
        assertTrue(
            onPause.indexOf("updateScrollReadPosition()") <
                onPause.indexOf("ReadBook.saveRead()")
        )
        val readView = source("app/src/main/java/io/legado/app/ui/book/read/page/ReadView.kt")
        val savePosition = readView.substringAfter("fun updateScrollReadPosition(")
            .substringBefore("fun getReadAloudPos()")
        assertTrue(savePosition.contains("getReadPosition()"))
        assertTrue(savePosition.contains("ReadBook.msg != null || !ReadBook.isLayoutAvailable"))
        assertTrue(savePosition.contains("if (isScroll || (preserveText && ReadBook.isScroll))"))
        assertTrue(savePosition.contains("ReadBook.durChapterPos = line.chapterPosition"))
        assertTrue(savePosition.contains("curPage.textPage.textChapter !== ReadBook.curTextChapter"))
        assertTrue(savePosition.contains("!preserveText || ReadBook.durChapterPos !in line.chapterIndices"))
        assertTrue(activity.contains("resetPageOffset = ReadBook.isScroll"))
        val configUpdate = activity.substringAfter(
            "observeEvent<ArrayList<Int>>(EventBus.UP_CONFIG)"
        ).substringBefore("observeEvent<Int>(EventBus.ALOUD_STATE)")
        assertTrue(configUpdate.contains("if (5 in values && isInitFinish)"))
        val capturePosition = configUpdate.indexOf("updateScrollReadPosition(")
        val applyConfig = configUpdate.indexOf("values.forEach")
        assertTrue(capturePosition >= 0)
        assertTrue(applyConfig > capturePosition)
        assertTrue(
            configUpdate.contains(
                "readPositionVersion = readView.getReadPositionVersion()"
            )
        )

        val pageView = source("app/src/main/java/io/legado/app/ui/book/read/page/PageView.kt")
        assertTrue(pageView.contains("chapterPosition: Int = ReadBook.durChapterPos"))
        assertTrue(pageView.contains("restorePageOffset(chapterPosition)"))

        val contentView = source(
            "app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt"
        )
        assertTrue(contentView.contains("firstOrNull { it.chapterPosition == chapterPos }"))
        assertTrue(
            contentView.contains(
                "chapterPos in it.chapterPosition..<it.chapterPosition + it.charSize"
            )
        )
        assertTrue(contentView.contains("line === textPage.lines.firstOrNull()"))
        assertTrue(contentView.contains("scroll((ChapterProvider.paddingTop - line.lineTop).toInt())"))
        val readPosition = contentView.substringAfter("fun getReadPosition()")
            .substringBefore("fun getReadAloudPos()")
        assertTrue(readPosition.contains("if (textPage.isMsgPage) return null"))
        assertTrue(readPosition.contains("firstOrNull { it.isVisible(offset) }"))
        assertTrue(readPosition.contains("?: textPage.lines.lastOrNull()"))
    }

    private fun source(relativePath: String): String {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        val root = generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
        return File(root, relativePath).readText()
    }
}
