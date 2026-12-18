package io.legado.app.ui.map.crossing.engine

import io.legado.app.help.audio.bgm.BgmController
import io.legado.app.help.audio.bgm.BgmPhase
import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * GOTY-02-TURN-RESULT-MAPPER 桥接投影单测（纯 JVM，不依赖真实音频硬件 / Android Context）。
 *
 * 把守五条口径（对应审计单 2 验收断言）：
 * ① turn=0 且无 moves / encounters → 可喂出 DEPLOY；
 * ② 有 moves 无 encounters → MARCH；
 * ③ 有 encounters → CLASH；
 * ④ victory.winner 与绑定己方相等 → POST_WIN，不等 → POST_LOSE；
 * ⑤ 空快照不抛、字段为空表而非 null。
 *
 * 阶段命中一律经真实链路 `BgmController.checkPhase` 喂入桩池捕获，不自行复刻判据。
 */
class CampaignTurnResultMapperTest {

    /** 假池 spy：只记录命中阶段，不发声；阶段未变不重起同轨的去重由控制器侧把守。 */
    private class SpyPool : BgmController.BgmPool {
        val phases = mutableListOf<BgmPhase>()

        override fun play(assetKey: String, phase: BgmPhase) {
            phases += phase
        }
    }

    @After
    fun tearDown() {
        // 清掉控制器内存态（池 / 阵营绑定 / 上一阶段），避免用例间串态。
        BgmController.resetForTest()
    }

    /** 桩造一支棋子视图；坐标 / 兵力为占位值，桥接断言不读数值。 */
    private fun view(
        id: String = "c1",
        sideId: String = "red",
        intent: Intent? = Intent.ADVANCE,
    ): CorpsView = CorpsView(
        id = id,
        name = "测试军",
        sideId = sideId,
        role = FactionRole.OWN,
        type = ArmyType.REGULAR,
        strength = 100.0,
        fatigue = 0.0,
        morale = Morale.STEADY,
        intent = intent,
        lat = 30.0,
        lng = 120.0,
        targetLat = null,
        targetLng = null,
        alive = true,
        surrendered = false,
        route = emptyList(),
    )

    /** 桩造一回合快照；corps / events 缺省空表，断言不依赖壳层装配。 */
    private fun snapshot(
        turn: Int,
        winnerSide: String? = null,
        status: BattleStatus = BattleStatus.ONGOING,
    ): TurnSnapshot = TurnSnapshot(
        turn = turn,
        elapsedDays = turn,
        status = status,
        winnerSide = winnerSide,
        corps = emptyList(),
        events = emptyList(),
    )

    @Test
    fun `① turn=0 且无 moves encounters 投影后可喂出 DEPLOY`() {
        val result = CampaignTurnResultMapper.toTurnResult(snapshot(turn = 0))

        assertEquals(0, result.turn)
        assertTrue("无行军时 moves 为空表", result.moves.isEmpty())
        assertTrue("无交战时 encounters 为空表", result.encounters.isEmpty())
        assertNull("未终局时 victory 为 null", result.victory)

        // 真实判据链：checkPhase 按 turn==0 命中 DEPLOY 鼓点轨。
        val pool = SpyPool()
        BgmController.bindPool(pool)
        BgmController.checkPhase(result)
        assertEquals(listOf(BgmPhase.DEPLOY), pool.phases)
    }

    @Test
    fun `② 有 moves 无 encounters 投影后可喂出 MARCH`() {
        val result = CampaignTurnResultMapper.toTurnResult(
            snapshot = snapshot(turn = 1),
            movedCorps = listOf(view()),
        )

        assertTrue("有行军时 moves 非空", result.moves.isNotEmpty())
        assertTrue("无交战时 encounters 为空表", result.encounters.isEmpty())
        assertNull("未终局时 victory 为 null", result.victory)

        val pool = SpyPool()
        BgmController.bindPool(pool)
        BgmController.checkPhase(result)
        assertEquals(listOf(BgmPhase.MARCH), pool.phases)
    }

    @Test
    fun `③ 有 encounters 投影后可喂出 CLASH`() {
        val result = CampaignTurnResultMapper.toTurnResult(
            snapshot = snapshot(turn = 1),
            clashedCorps = listOf(view()),
        )

        assertTrue("有交战时 encounters 非空", result.encounters.isNotEmpty())

        val pool = SpyPool()
        BgmController.bindPool(pool)
        BgmController.checkPhase(result)
        assertEquals(listOf(BgmPhase.CLASH), pool.phases)
    }

    @Test
    fun `④ victory winner 等于绑定己方命中 POST_WIN，不等命中 POST_LOSE`() {
        val result = CampaignTurnResultMapper.toTurnResult(
            snapshot(turn = 3, winnerSide = "red", status = BattleStatus.VICTORY),
        )

        val victory = result.victory
        assertNotNull("终局快照应带 victory", victory)
        assertEquals("胜方透传快照 winnerSide", "red", victory?.winner)

        // 绑定己方 = 胜方：战后胜轨。
        val winPool = SpyPool()
        BgmController.bindPool(winPool)
        BgmController.bindPlayerSide("red")
        BgmController.checkPhase(result)
        assertEquals(listOf(BgmPhase.POST_WIN), winPool.phases)

        // 复位后绑定己方 ≠ 胜方：战后败轨；不复用池与上一阶段记忆。
        BgmController.resetForTest()
        val losePool = SpyPool()
        BgmController.bindPool(losePool)
        BgmController.bindPlayerSide("blue")
        BgmController.checkPhase(result)
        assertEquals(listOf(BgmPhase.POST_LOSE), losePool.phases)
    }

    @Test
    fun `⑤ 空快照不抛异常且各字段为空表而非 null`() {
        val result = CampaignTurnResultMapper.toTurnResult(null)

        assertEquals(0, result.turn)
        assertNotNull("moves 不得为 null", result.moves)
        assertTrue("moves 为空表", result.moves.isEmpty())
        assertNotNull("encounters 不得为 null", result.encounters)
        assertTrue("encounters 为空表", result.encounters.isEmpty())
        assertNotNull("highlights 不得为 null", result.highlights)
        assertTrue("highlights 为空表", result.highlights.isEmpty())
        assertNotNull("events 不得为 null", result.events)
        assertTrue("events 为空表", result.events.isEmpty())
        assertNotNull("notes 不得为 null", result.notes)
        assertTrue("notes 为空表", result.notes.isEmpty())
        assertNull("victory 为 null", result.victory)
    }
}
