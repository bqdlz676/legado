package io.legado.app.ui.map.replay

import io.legado.app.ui.map.pack.SceneReturnAnchor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MAP-REPLAY-01 契约单测：退出带回原文锚点、暂停 / seek 状态断言、缺数据入口置灰。纯 JVM。
 */
class ReplayReturnContractTest {

    private fun anchor() = SceneReturnAnchor(
        bookKey = "honglou", chapterRef = 17, sceneId = "hl_yhy", returnAnchor = "para-12",
    )

    @Test
    fun `退出回放带回原文锚点`() {
        val c = ReplayReturnContract(dataAvailable = true)
        c.enter(anchor())
        assertEquals(anchor(), c.exit())
        // 退出后锚点清空，二次退出为 null
        assertNull(c.exit())
    }

    @Test
    fun `暂停恢复状态流转`() {
        val c = ReplayReturnContract(dataAvailable = true)
        c.enter(anchor())
        c.pause()
        assertEquals(ReplayPlayState.PAUSED, c.playState())
        c.resume()
        assertEquals(ReplayPlayState.PLAYING, c.playState())
    }

    @Test
    fun `seek 记录回合且不越负`() {
        val c = ReplayReturnContract(dataAvailable = true)
        c.seek(12.5)
        assertEquals(12.5, c.currentTurn(), 1e-9)
        c.seek(-4.0)
        assertEquals(0.0, c.currentTurn(), 1e-9)
    }

    @Test
    fun `数据缺失入口置灰不假点`() {
        val c = ReplayReturnContract(dataAvailable = false)
        assertFalse(c.entryEnabled())
    }

    @Test
    fun `轨道复用登记可回填`() {
        val c = ReplayReturnContract(dataAvailable = true)
        c.tracks = c.tracks.copy(camera = true, light = true)
        assertTrue(c.tracks.camera)
        assertTrue(c.tracks.light)
        assertFalse(c.tracks.weather)
    }
}
