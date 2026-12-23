package io.legado.app.ui.map.crossing.engine

import io.legado.app.help.audio.bgm.BgmController
import io.legado.app.help.audio.bgm.BgmWarningSink
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.EventAttribution
import io.legado.app.ui.map.crossing.model.EventEntry
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P1-5 活栈壳 BGM 接线纯函数单测：阵营绑定透传、终局只读状态、终局单边沿、
 * 后台单次恢复闸、用户音乐叠播闸、音乐上下沿、交战计数，以及未绑阵营走控制器既有告警路径。
 *
 * 纯 JVM，不启 Compose 运行时；阶段分流 / 胜败对照 / 降级告警口径分别归 [PaceClassifier]
 * 与 [BgmController] 既有实现，本层不复刻判据。
 */
class BgmShellWireTest {

    private fun snap(
        turn: Int = 5,
        status: BattleStatus = BattleStatus.ONGOING,
        winnerSide: String? = null,
    ) = TurnSnapshot(
        turn = turn,
        elapsedDays = turn,
        status = status,
        winnerSide = winnerSide,
        corps = emptyList(),
        events = emptyList(),
    )

    private fun event(text: String) = EventEntry(EventAttribution.NEUTRAL, text)

    @After
    fun tearDown() {
        BgmController.resetForTest()
    }

    @Test
    fun `绑定阵营透传己方 id 与宿主相等`() {
        assertEquals("red", BgmShellWire.sideToBind("red"))
        assertEquals("blue", BgmShellWire.sideToBind("blue"))
    }

    @Test
    fun `未绑阵营 null 原样上交不兜底不改名`() {
        assertNull(BgmShellWire.sideToBind(null))
    }

    @Test
    fun `终局只读状态不对照胜方匹配与否`() {
        // 胜方与己方不一致：壳层仍只认 status，不判败；胜败分流归分类器既有口径。
        val victory = snap(status = BattleStatus.VICTORY, winnerSide = "red")
        val defeat = snap(status = BattleStatus.DEFEAT, winnerSide = "blue")
        val draw = snap(status = BattleStatus.DRAW, winnerSide = null)
        assertTrue(BgmShellWire.isFinished(victory))
        assertTrue(BgmShellWire.isFinished(defeat))
        assertTrue(BgmShellWire.isFinished(draw))
        assertFalse(BgmShellWire.isFinished(snap()))
        assertFalse(BgmShellWire.isFinished(null))
    }

    @Test
    fun `终局边沿只在进行中转终局那一帧触发`() {
        assertTrue(BgmShellWire.shouldFinishNow(wasFinished = false, finished = true))
        assertFalse(BgmShellWire.shouldFinishNow(wasFinished = true, finished = true))
        assertFalse(BgmShellWire.shouldFinishNow(wasFinished = false, finished = false))
        assertFalse(BgmShellWire.shouldFinishNow(wasFinished = true, finished = false))
    }

    @Test
    fun `后台停轨回前台只在停过时补一次恢复`() {
        assertTrue(BgmShellWire.shouldResumeAfterBackground(stopped = true))
        assertFalse(BgmShellWire.shouldResumeAfterBackground(stopped = false))
    }

    @Test
    fun `用户音乐在播时不叠播 BGM`() {
        assertFalse(BgmShellWire.canPlayBgm(userMusicPlaying = true))
        assertTrue(BgmShellWire.canPlayBgm(userMusicPlaying = false))
    }

    @Test
    fun `音乐上下沿起播让位停播接管稳态不动`() {
        assertEquals(BgmShellWire.MusicEdge.YIELD, BgmShellWire.musicEdge(true, false))
        assertEquals(BgmShellWire.MusicEdge.RESTORE, BgmShellWire.musicEdge(false, true))
        assertEquals(BgmShellWire.MusicEdge.STEADY, BgmShellWire.musicEdge(false, false))
        assertEquals(BgmShellWire.MusicEdge.STEADY, BgmShellWire.musicEdge(true, true))
    }

    @Test
    fun `交战计数只数遭遇战前缀条目`() {
        val events = listOf(
            event("遭遇战：红军 对 蓝军"),
            event("遭遇战：红军 对 绿军"),
            event("行军：红军 推进"),
            event("补给：粮草入库"),
        )
        assertEquals(2, BgmShellWire.clashCount(events))
        assertEquals(0, BgmShellWire.clashCount(emptyList()))
    }

    @Test
    fun `未绑阵营终局快照走控制器既有告警不静默`() {
        val sink = RecordingSink()
        BgmController.bindWarningSink(sink)
        val finished = snap(status = BattleStatus.VICTORY, winnerSide = "red")
        // ownSideId 传 null：与控制器未绑降级口径一致，告警由控制器既有链路留痕，壳层不吞掉。
        BgmController.checkSnapshotPhase(finished, null)
        assertTrue(sink.messages.isNotEmpty())
    }

    /** 告警记录桩：逐条留存消息，不触达 Android 日志。 */
    private class RecordingSink : BgmWarningSink {
        val messages = mutableListOf<String>()

        override fun onBgmWarning(message: String, throwable: Throwable?) {
            messages += message
        }
    }
}
