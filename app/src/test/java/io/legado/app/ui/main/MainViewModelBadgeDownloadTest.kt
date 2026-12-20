package io.legado.app.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 主视图模型角标收口与预下载区间钳制纯 JVM 单测。
 *
 * 改坏会红在：关闭等待数后完成态残留非零角标、空目录 / 越界章序被排入下载队列、
 * 起点晚于终点仍入队。
 */
class MainViewModelBadgeDownloadTest {

    @Test
    fun `idle completion posts zero even when wait count hidden`() {
        // 旧口径：showWaitUpCount=false 且 reset=false 不上发，角标残留；新口径空闲收口一律归零。
        assertEquals(0, MainViewModel.resolveUpBadgeValue(showWaitUpCount = false, reset = false, pendingCount = 3))
        assertEquals(0, MainViewModel.resolveUpBadgeValue(showWaitUpCount = false, reset = true, pendingCount = 3))
    }

    @Test
    fun `refreshing posts pending count`() {
        assertEquals(5, MainViewModel.resolveUpBadgeValue(showWaitUpCount = true, reset = false, pendingCount = 5))
        // 显式复位优先归零。
        assertEquals(0, MainViewModel.resolveUpBadgeValue(showWaitUpCount = true, reset = true, pendingCount = 5))
    }

    @Test
    fun `empty chapter list returns null range`() {
        assertNull(MainViewModel.clampDownloadRange(totalChapterNum = 0, durChapterIndex = 0, preDownloadNum = 3))
    }

    @Test
    fun `out of current chapter index returns null range`() {
        assertNull(MainViewModel.clampDownloadRange(totalChapterNum = 10, durChapterIndex = -1, preDownloadNum = 3))
        assertNull(MainViewModel.clampDownloadRange(totalChapterNum = 10, durChapterIndex = 10, preDownloadNum = 3))
        assertNull(MainViewModel.clampDownloadRange(totalChapterNum = 10, durChapterIndex = 12, preDownloadNum = 3))
    }

    @Test
    fun `normal range clamps end to last chapter`() {
        val range = MainViewModel.clampDownloadRange(totalChapterNum = 10, durChapterIndex = 8, preDownloadNum = 5)
        assertEquals(8..9, range)
    }

    @Test
    fun `zero pre download collapses to single chapter range`() {
        // preDownloadNum=0 在调用层先 return；区间口径上起点即终点，不越界。
        assertEquals(3..3, MainViewModel.clampDownloadRange(totalChapterNum = 10, durChapterIndex = 3, preDownloadNum = 0))
    }
}
