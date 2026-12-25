package io.legado.app.help.audio.bgm

import io.legado.app.model.sim.TurnResult
import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.EventAttribution
import io.legado.app.ui.map.crossing.model.EventEntry
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.Geo
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * GOTY-34 PaceClassifier → BgmController 供料线接线单测（纯 JVM，不接音频硬件 / Android Context）。
 *
 * 把守口径：
 * ① 快照事实经 [BgmController.checkSnapshotPhase] 交 [PaceClassifier] 裁决，产出的阶段驱动
 *    既有切轨链路（spy 池记录阶段与资产键）；
 * ② 空快照 / 缺事实按分类器保守档回落，不抛异常；
 * ③ 旧 `TurnResult` 入口 [BgmController.checkPhase] 保留为回退路径，行为不被本接线改动。
 */
class PaceWireTest {

    /** 假池 spy：只记调用次数、命中阶段与命中资产键，不发声。 */
    private class SpyPool : BgmController.BgmPool {
        var playCount = 0
        val phases = mutableListOf<BgmPhase>()
        val keys = mutableListOf<String>()

        override fun play(assetKey: String, phase: BgmPhase) {
            playCount++
            phases += phase
            keys += assetKey
        }
    }

    @After
    fun tearDown() {
        BgmController.resetForTest()
    }

    @Test
    fun `快照含遭遇战事件供料切 CLASH 琵琶轨`() {
        val pool = SpyPool()
        BgmController.bindPool(pool)

        val snapshot = snapshot(
            turn = 1,
            status = BattleStatus.ONGOING,
            events = listOf(EventEntry(EventAttribution.NEUTRAL, "遭遇战：甲军 对 乙军")),
            corps = listOf(corpsView(route = emptyList())),
        )
        BgmController.checkSnapshotPhase(snapshot, "A")

        assertEquals(listOf(BgmPhase.CLASH), pool.phases)
        assertEquals(listOf(BgmAssetKeys.PIPA_SCRATCH), pool.keys)
    }

    @Test
    fun `空快照回落 MARCH 不抛异常`() {
        val pool = SpyPool()
        BgmController.bindPool(pool)

        BgmController.checkSnapshotPhase(null, "A")

        assertEquals(listOf(BgmPhase.MARCH), pool.phases)
        assertEquals(listOf(BgmAssetKeys.ERHU_SHORT_BOW), pool.keys)
    }

    @Test
    fun `终局胜方与己方一致供料切 POST_WIN 箫轨`() {
        val pool = SpyPool()
        BgmController.bindPool(pool)

        val finished = snapshot(
            turn = 5,
            status = BattleStatus.VICTORY,
            winnerSide = "A",
            events = emptyList(),
            corps = emptyList(),
        )
        BgmController.checkSnapshotPhase(finished, "A")

        assertEquals(listOf(BgmPhase.POST_WIN), pool.phases)
        assertEquals(listOf(BgmAssetKeys.XIAO_ECHO), pool.keys)
    }

    @Test
    fun `战后轨之后第二读经分类器进 FINALE 序列`() {
        val pool = SpyPool()
        BgmController.bindPool(pool)

        val finished = snapshot(
            turn = 5,
            status = BattleStatus.VICTORY,
            winnerSide = "A",
            events = emptyList(),
            corps = emptyList(),
        )
        BgmController.checkSnapshotPhase(finished, "A")
        BgmController.checkSnapshotPhase(finished, "A")

        assertEquals(listOf(BgmPhase.POST_WIN, BgmPhase.FINALE), pool.phases)
        assertEquals(listOf(BgmAssetKeys.XIAO_ECHO, BgmAssetKeys.XIAO_ECHO), pool.keys)
    }

    @Test
    fun `同一快照重复喂阶段未变只起一轨`() {
        val pool = SpyPool()
        BgmController.bindPool(pool)

        val snapshot = snapshot(
            turn = 1,
            status = BattleStatus.ONGOING,
            events = emptyList(),
            corps = listOf(corpsView(route = listOf(Geo(30.0, 120.0)))),
        )
        BgmController.checkSnapshotPhase(snapshot, "A")
        BgmController.checkSnapshotPhase(snapshot, "A")

        assertEquals("阶段未变不得重起同轨", 1, pool.playCount)
        assertEquals(listOf(BgmPhase.MARCH), pool.phases)
    }

    @Test
    fun `OFF 闸门下快照入口同样不触达底层池`() {
        val pool = SpyPool()
        BgmController.bindPool(pool)
        BgmController.bindStore(MemoryStore(BgmSwitch.OFF.code))

        val snapshot = snapshot(
            turn = 1,
            status = BattleStatus.ONGOING,
            events = listOf(EventEntry(EventAttribution.NEUTRAL, "遭遇战：甲军 对 乙军")),
            corps = emptyList(),
        )
        BgmController.checkSnapshotPhase(snapshot, "A")

        assertEquals("OFF 态快照入口应提前返回，底层池零调用", 0, pool.playCount)
    }

    @Test
    fun `旧 TurnResult 路径保留可回退`() {
        val pool = SpyPool()
        BgmController.bindPool(pool)

        BgmController.checkPhase(
            TurnResult(
                turn = 0,
                moves = emptyList(),
                encounters = emptyList(),
                highlights = emptyList(),
                events = emptyList(),
                notes = emptyList(),
                victory = null,
            ),
        )

        assertEquals(listOf(BgmPhase.DEPLOY), pool.phases)
        assertEquals(listOf(BgmAssetKeys.DRUM_BASS), pool.keys)
    }

    /** 内存偏好桩：null 表示无偏好写入过，read 返回 -1 供默认值回退判定。 */
    private class MemoryStore(private var code: Int? = null) : BgmController.BgmSwitchStore {
        override fun readSwitchCode(): Int = code ?: -1
        override fun writeSwitchCode(code: Int) {
            this.code = code
        }
    }

    private fun snapshot(
        turn: Int,
        status: BattleStatus,
        winnerSide: String? = null,
        events: List<EventEntry>,
        corps: List<CorpsView>,
    ): TurnSnapshot = TurnSnapshot(
        turn = turn,
        elapsedDays = turn,
        status = status,
        winnerSide = winnerSide,
        corps = corps,
        events = events,
    )

    private fun corpsView(route: List<Geo>): CorpsView = CorpsView(
        id = "c1",
        name = "甲军",
        sideId = "A",
        role = FactionRole.OWN,
        type = ArmyType.REGULAR,
        strength = 100.0,
        fatigue = 0.0,
        morale = Morale.STEADY,
        intent = null,
        lat = 30.0,
        lng = 120.0,
        targetLat = null,
        targetLng = null,
        alive = true,
        surrendered = false,
        route = route,
    )
}
