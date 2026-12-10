package io.legado.app.lib.cronet

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Cronet 下载互斥状态纯并发单测（纯 JVM，JUnit4；状态由 AtomicBoolean 守护，不引平台时钟）。
 *
 * 覆盖：同一时刻只允许一个下载在跑，运行中重复启动被拒；完成后释放占用，可再次启动。
 */
class CronetDownloadStateTest {

    @Test
    fun `only one download can run at a time`() {
        val state = CronetDownloadState()

        assertFalse("初始态无下载在跑", state.isRunning)
        assertTrue(state.tryStart())
        assertTrue(state.isRunning)
        assertFalse(state.tryStart())
    }

    @Test
    fun `download can retry after completion`() {
        val state = CronetDownloadState()

        assertTrue(state.tryStart())
        state.finish()

        assertFalse(state.isRunning)
        assertTrue(state.tryStart())
    }
}
