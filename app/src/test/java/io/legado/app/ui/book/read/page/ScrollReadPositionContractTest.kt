package io.legado.app.ui.book.read.page

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ScrollReadPositionContractTest {

    // 已退役两例（旧 ReadBookActivity / ReadStyleDialog 随 08fd6668b 删除，新壳无对应物）：
    //  1. `applying preset updates the reader before reflecting radio selection`
    //     → 旧样式对话框 changeBgTextConfig 先 upPageAnim 再 upView、updatingPageAnim 单选回环守卫；
    //       新壳样式面板无翻页动画预设项（缺口 A-样式面板预设时序 / F-单选回环守卫）。
    //  2. `initial content waits for the reader layout`
    //     → 旧 Activity onPostCreate doOnLayout → idleHandler → viewModel.initData 首屏时序锚点；
    //       新壳内容就绪由 InkReadController / ReadBookTextDataSource 派生，未回证「等布局再初始化」
    //       时序（缺口 F-首屏布局等待时序）。

    @Test
    fun `scroll reading saves and restores the first visible line`() {
        // 旧 Activity onPause（先 updateScrollReadPosition 再 saveRead）与 UP_CONFIG 配置变更先记位置
        // 再套值的宿主接线随 08fd6668b 删除；新壳未承接暂停保存 / 配置变更位置记录（缺口 F-位置时序宿主接线）。
        // 此处回证引擎层存活的首可见行存取与恢复口径。
        val readView = source("app/src/main/java/io/legado/app/ui/book/read/page/ReadView.kt")
        val savePosition = readView.substringAfter("fun updateScrollReadPosition(")
            .substringBefore("fun getReadAloudPos()")
        assertTrue(savePosition.contains("getReadPosition()"))
        assertTrue(savePosition.contains("ReadBook.msg != null || !ReadBook.isLayoutAvailable"))
        assertTrue(savePosition.contains("if (isScroll || (preserveText && ReadBook.isScroll))"))
        assertTrue(savePosition.contains("ReadBook.durChapterPos = line.chapterPosition"))
        assertTrue(savePosition.contains("curPage.textPage.textChapter !== ReadBook.curTextChapter"))
        assertTrue(savePosition.contains("!preserveText || ReadBook.durChapterPos !in line.chapterIndices"))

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
        return File(root, relativePath).readText().replace("\r\n", "\n")
    }
}
