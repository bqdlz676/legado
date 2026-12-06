package io.legado.app.core.reading.page.progress

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PageProgress] / [ProgressMath] / [ProgressPersist] / [ProgressMigrate] 单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：除零返 0、单页 100%、剩余页不为负；快照非法串回落默认；
 * 旧版迁移补默认并升版本号，越界字段经夹取。
 */
class ProgressTest {

    @Test
    fun `零页进度百分比返 0 不除零`() {
        assertEquals(0, ProgressMath.percent(0, 0))
        assertEquals(0, ProgressMath.percent(3, 0))
    }

    @Test
    fun `单页百分比返 100`() {
        assertEquals(100, ProgressMath.percent(0, 1))
    }

    @Test
    fun `三页中间页百分比 50`() {
        assertEquals(50, ProgressMath.percent(1, 3))
    }

    @Test
    fun `剩余页按 total-1-current 计`() {
        assertEquals(3, ProgressMath.remaining(1, 5))
    }

    @Test
    fun `贴尾与超前剩余页记 0`() {
        assertEquals(0, ProgressMath.remaining(4, 5))
        assertEquals(0, ProgressMath.remaining(9, 5))
    }

    @Test
    fun `百分比反查页号居中`() {
        assertEquals(1, ProgressMath.pageForPercent(50, 3))
    }

    @Test
    fun `百分比超 100 夹末页`() {
        assertEquals(2, ProgressMath.pageForPercent(150, 3))
    }

    @Test
    fun `空拓扑反查页号返 0`() {
        assertEquals(0, ProgressMath.pageForPercent(80, 0))
    }

    @Test
    fun `构造夹取超界当前页`() {
        val p = PageProgress.of(9, 3, 5)
        assertEquals(2, p.currentPage)
        assertEquals(3, p.totalPages)
        assertEquals(5, p.firstCharIndex)
    }

    @Test
    fun `构造夹取负首字符下标`() {
        assertEquals(0, PageProgress.of(0, 3, -7).firstCharIndex)
    }

    @Test
    fun `空章进度归零`() {
        val p = PageProgress.of(2, 0, -1)
        assertEquals(0, p.currentPage)
        assertEquals(0, p.totalPages)
        assertEquals(0, p.firstCharIndex)
    }

    @Test
    fun `快照恢复原路往返相等`() {
        val p = PageProgress.of(2, 5, 40)
        assertEquals(p, ProgressPersist.restore(ProgressPersist.snapshot(p)))
    }

    @Test
    fun `非法快照串回落空进度`() {
        assertEquals(PageProgress.Empty, ProgressPersist.restore("v1:1:x:3"))
        assertEquals(PageProgress.Empty, ProgressPersist.restore(null))
        assertEquals(PageProgress.Empty, ProgressPersist.restore(""))
    }

    @Test
    fun `v0 旧版迁移补首字符并标升级`() {
        val out = ProgressMigrate.migrate("v0:2:5")
        assertEquals(2, out.progress.currentPage)
        assertEquals(5, out.progress.totalPages)
        assertEquals(0, out.progress.firstCharIndex)
        assertTrue(out.upgraded)
    }

    @Test
    fun `迁移越界字段经夹取`() {
        val out = ProgressMigrate.migrate("9:3:-1")
        assertEquals(2, out.progress.currentPage)
        assertEquals(0, out.progress.firstCharIndex)
    }

    @Test
    fun `垃圾串迁移回落默认`() {
        val out = ProgressMigrate.migrate("garbage")
        assertEquals(PageProgress.Empty, out.progress)
    }

    @Test
    fun `裸二整数旧形升级补默认`() {
        val out = ProgressMigrate.migrate("1:4")
        assertEquals(1, out.progress.currentPage)
        assertEquals(4, out.progress.totalPages)
        assertEquals(0, out.progress.firstCharIndex)
        assertTrue(out.upgraded)
    }
}
