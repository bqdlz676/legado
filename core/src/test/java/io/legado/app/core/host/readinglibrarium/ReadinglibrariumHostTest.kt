package io.legado.app.core.host.readinglibrarium

import io.legado.app.core.host.readinglibrarium.LibrariumEvent
import io.legado.app.core.host.readinglibrarium.LibrariumHost
import io.legado.app.core.host.readinglibrarium.LibrariumStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书橱间单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 纯 JVM，不读文件系统、网络与系统时钟。
 */
class ReadinglibrariumHostTest {

    @Test
    fun `判据1 橱格低于下限钳到1并计钳制`() {
        val host = LibrariumHost()
        host.dispatch(LibrariumEvent.SetCubbies(0))
        assertEquals(1, host.state.spec.cubbyCount)
        assertEquals(1, host.stats.clampedCount)
    }

    @Test
    fun `判据1 橱格高于上限钳到160并计钳制`() {
        val host = LibrariumHost()
        host.dispatch(LibrariumEvent.SetCubbies(400))
        assertEquals(160, host.state.spec.cubbyCount)
        assertEquals(1, host.stats.clampedCount)
    }

    @Test
    fun `判据2 防潮低于下限钳到0并计钳制`() {
        val host = LibrariumHost()
        host.dispatch(LibrariumEvent.SetDry(-3))
        assertEquals(0, host.state.spec.dryRounds)
        assertEquals(1, host.stats.clampedCount)
    }

    @Test
    fun `判据2 防潮高于上限钳到14并计钳制`() {
        val host = LibrariumHost()
        host.dispatch(LibrariumEvent.SetDry(30))
        assertEquals(14, host.state.spec.dryRounds)
        assertEquals(1, host.stats.clampedCount)
    }

    @Test
    fun `判据3 满橱格满防潮保全度为1`() {
        val host = LibrariumHost()
        host.dispatch(LibrariumEvent.SetCubbies(160))
        host.dispatch(LibrariumEvent.SetDry(14))
        assertEquals(1f, host.state.preservation, 1e-6f)
    }

    @Test
    fun `判据3 半橱格半防潮保全度为0点5`() {
        val host = LibrariumHost()
        host.dispatch(LibrariumEvent.SetCubbies(80))
        host.dispatch(LibrariumEvent.SetDry(7))
        assertEquals(0.5f, host.state.preservation, 1e-6f)
    }

    @Test
    fun `判据4 防潮小于2判霉变并计数`() {
        val host = LibrariumHost()
        host.dispatch(LibrariumEvent.SetDry(1))
        assertTrue(host.state.mouldering)
        assertEquals(1, host.stats.moulderingCount)
    }

    @Test
    fun `判据4 防潮等于2不霉变`() {
        val host = LibrariumHost()
        host.dispatch(LibrariumEvent.SetDry(2))
        assertFalse(host.state.mouldering)
    }

    @Test
    fun `判据5 重复相同橱格计幂等`() {
        val host = LibrariumHost()
        host.dispatch(LibrariumEvent.SetCubbies(40))
        host.dispatch(LibrariumEvent.SetCubbies(40))
        assertEquals(1, host.stats.idempotentCount)
    }

    @Test
    fun `判据6 初始为Empty态`() {
        val host = LibrariumHost()
        assertEquals(LibrariumStage.Empty, host.stage)
    }

    @Test
    fun `判据6 干净取值落Ready态`() {
        val host = LibrariumHost()
        host.dispatch(LibrariumEvent.SetCubbies(80))
        host.dispatch(LibrariumEvent.SetDry(7))
        assertEquals(LibrariumStage.Ready, host.stage)
    }

    @Test
    fun `判据6 有钳制落Degraded态`() {
        val host = LibrariumHost()
        host.dispatch(LibrariumEvent.SetCubbies(400))
        assertEquals(LibrariumStage.Degraded, host.stage)
    }

    @Test
    fun `复位回到Empty且事件统计不清零`() {
        val host = LibrariumHost()
        host.dispatch(LibrariumEvent.SetDry(5))
        host.dispatch(LibrariumEvent.Reset)
        assertEquals(LibrariumStage.Empty, host.stage)
        assertEquals(2, host.stats.eventTotal)
        assertEquals(0f, host.state.preservation, 1e-6f)
    }

    // 主路径：设橱格 + 设防潮两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val host = LibrariumHost()
        host.dispatch(LibrariumEvent.SetCubbies(80))
        host.dispatch(LibrariumEvent.SetDry(7))
        assertEquals(2, host.stats.successCount)
    }

    // 边界：只设满橱格 160、防潮未设取下限 0，保全度 = 160/160×0.35 + 0/14×0.65 = 0.35，防潮 0 判霉变。
    @Test
    fun `cubbies only blends minimum dry part`() {
        val host = LibrariumHost()
        host.dispatch(LibrariumEvent.SetCubbies(160))
        assertEquals(0.35f, host.state.preservation, 1e-6f)
        assertTrue(host.state.mouldering)
    }
}
