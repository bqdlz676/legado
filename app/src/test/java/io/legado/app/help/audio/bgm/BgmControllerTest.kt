package io.legado.app.help.audio.bgm

import io.legado.app.help.sim.CombatResolver
import io.legado.app.help.sim.MoveRecord
import io.legado.app.help.sim.TurnResult
import io.legado.app.help.sim.VictoryResult
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D26 推演 BGM · 批 0 骨架单测（纯 JVM，不依赖真实音频硬件 / Android Context）。
 *
 * 把守口径（docs/路线-D26-推演BGM.md:198 至 docs/路线-D26-推演BGM.md:201）：
 * ① OFF 态 checkPhase 不触达底层池（spy 计数 0）；
 * ② 无偏好读回默认 ON（docs/落文-规格切片/切片-22-推演BGM.md:70）；
 * ③ 三态循环切换经偏好桩读写持久化；
 * ④ BgmPhase 六值、BgmAssetKeys 五键齐全（计数断言 + 名字断言双写，不恒真）。
 */
class BgmControllerTest {

    /** 内存偏好桩：null 表示无偏好写入过，read 返回 -1 供默认值回退判定。 */
    private class MemoryStore(private var code: Int? = null) : BgmController.BgmSwitchStore {
        override fun readSwitchCode(): Int = code ?: -1
        override fun writeSwitchCode(code: Int) {
            this.code = code
        }
    }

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

    /** 告警记录桩：逐条留存消息，供断言未绑定己方阵营时降级告警被触发（不触达 Android 日志）。 */
    private class RecordingSink : BgmWarningSink {
        val messages = mutableListOf<String>()

        override fun onBgmWarning(message: String, throwable: Throwable?) {
            messages += message
        }
    }

    /** 桩造一个无遭遇、无移动、无胜利的回合结果；字段对齐 TurnResult 七字段，不跑真实 SimEngine。 */
    private fun stubResult(
        turn: Int = 1,
        moves: List<MoveRecord> = emptyList(),
        encounters: List<CombatResolver.CombatResult> = emptyList(),
        victory: VictoryResult? = null,
    ): TurnResult = TurnResult(
        turn = turn,
        moves = moves,
        encounters = encounters,
        highlights = emptyList(),
        events = emptyList(),
        notes = emptyList(),
        victory = victory,
    )

    private fun stubMove(): MoveRecord = MoveRecord(
        armyId = "army-1",
        name = "测试军",
        side = "red",
        intent = "advance",
        from = doubleArrayOf(0.0, 0.0),
        to = doubleArrayOf(1.0, 1.0),
        reason = "行军",
        animation = "move",
    )

    private fun stubCombat(): CombatResolver.CombatResult = CombatResolver.CombatResult(
        winnerId = "army-1",
        loserId = "army-2",
        attackerId = "army-1",
        defenderId = "army-2",
        attackerLoss = 1,
        defenderLoss = 2,
        pos = doubleArrayOf(2.0, 2.0),
    )

    @After
    fun tearDown() {
        BgmController.resetForTest()
    }

    @Test
    fun `OFF 态 checkPhase 不触达底层池`() {
        val pool = SpyPool()
        BgmController.bindPool(pool)
        BgmController.bindStore(MemoryStore(BgmSwitch.OFF.code))

        BgmController.checkPhase(null)

        assertEquals("OFF 闸门应提前返回，底层池零调用", 0, pool.playCount)
    }

    @Test
    fun `无偏好读回默认 ON，未知码同样回退 ON`() {
        BgmController.bindStore(MemoryStore(null))
        assertEquals("无偏好应回退默认 ON", BgmSwitch.ON, BgmController.currentSwitch)
        assertEquals("缺失码 -1 回退 ON", BgmSwitch.ON, BgmSwitch.fromCode(-1))
        assertEquals("未知码 99 回退 ON", BgmSwitch.ON, BgmSwitch.fromCode(99))
    }

    @Test
    fun `三态循环 ON→LOW→OFF→ON 并经偏好桩持久化读写`() {
        val store = MemoryStore(null)
        BgmController.bindStore(store)

        assertEquals(BgmSwitch.LOW, BgmController.cycleSwitch())
        assertEquals("LOW 码应写回偏好桩", BgmSwitch.LOW.code, store.readSwitchCode())

        assertEquals(BgmSwitch.OFF, BgmController.cycleSwitch())
        assertEquals("OFF 码应写回偏好桩", BgmSwitch.OFF.code, store.readSwitchCode())

        assertEquals(BgmSwitch.ON, BgmController.cycleSwitch())
        assertEquals("ON 码应写回偏好桩", BgmSwitch.ON.code, store.readSwitchCode())
    }

    @Test
    fun `BgmPhase 六值齐全且名字逐一对应`() {
        assertEquals(6, BgmPhase.entries.size)
        assertEquals(
            setOf("DEPLOY", "MARCH", "CLASH", "POST_WIN", "POST_LOSE", "FINALE"),
            BgmPhase.entries.map { it.name }.toSet(),
        )
    }

    @Test
    fun `BgmAssetKeys 五键齐全、无重复且键名逐一对应`() {
        assertEquals(5, BgmAssetKeys.ALL.size)
        assertEquals(
            setOf(
                "bgm.drum_bass",
                "bgm.pipa_scratch",
                "bgm.xiao_echo",
                "bgm.erhu_short_bow",
                "bgm.cello_pizzicato",
            ),
            BgmAssetKeys.ALL.toSet(),
        )
        assertEquals("五键不得重复", 5, BgmAssetKeys.ALL.distinct().size)
    }

    @Test
    fun `ALL 表元素与具名常量逐一相等`() {
        assertEquals(
            listOf(
                BgmAssetKeys.DRUM_BASS,
                BgmAssetKeys.PIPA_SCRATCH,
                BgmAssetKeys.XIAO_ECHO,
                BgmAssetKeys.ERHU_SHORT_BOW,
                BgmAssetKeys.CELLO_PIZZICATO,
            ),
            BgmAssetKeys.ALL,
        )
    }

    // ---- 批 2：六路径桩驱动切轨（docs/锚点/D26-批2-六路径.md:21 至 :25） ----

    @Test
    fun `部署路径 turn 为 0 命中 DEPLOY 鼓点轨`() {
        val pool = SpyPool()
        BgmController.bindPool(pool)

        BgmController.checkPhase(stubResult(turn = 0))

        assertEquals(listOf(BgmPhase.DEPLOY), pool.phases)
        assertEquals(listOf(BgmAssetKeys.DRUM_BASS), pool.keys)
    }

    @Test
    fun `行军路径有移动无遭遇命中 MARCH 二胡轨`() {
        val pool = SpyPool()
        BgmController.bindPool(pool)

        BgmController.checkPhase(stubResult(moves = listOf(stubMove())))

        assertEquals(listOf(BgmPhase.MARCH), pool.phases)
        assertEquals(listOf(BgmAssetKeys.ERHU_SHORT_BOW), pool.keys)
    }

    @Test
    fun `交战路径有遭遇命中 CLASH 琵琶扫弦轨`() {
        val pool = SpyPool()
        BgmController.bindPool(pool)

        BgmController.checkPhase(stubResult(encounters = listOf(stubCombat())))

        assertEquals(listOf(BgmPhase.CLASH), pool.phases)
        assertEquals(listOf(BgmAssetKeys.PIPA_SCRATCH), pool.keys)
    }

    @Test
    fun `战后胜路径 winner 等于己方命中 POST_WIN 箫轨`() {
        val pool = SpyPool()
        BgmController.bindPool(pool)
        BgmController.bindPlayerSide("red")

        BgmController.checkPhase(stubResult(victory = VictoryResult("red", "annihilate", "测试胜利")))

        assertEquals(listOf(BgmPhase.POST_WIN), pool.phases)
        assertEquals(listOf(BgmAssetKeys.XIAO_ECHO), pool.keys)
    }

    @Test
    fun `战后败路径 winner 不等于己方命中 POST_LOSE 大提琴轨`() {
        val pool = SpyPool()
        BgmController.bindPool(pool)
        BgmController.bindPlayerSide("red")

        BgmController.checkPhase(stubResult(victory = VictoryResult("blue", "rout", "测试败北")))

        assertEquals(listOf(BgmPhase.POST_LOSE), pool.phases)
        assertEquals(listOf(BgmAssetKeys.CELLO_PIZZICATO), pool.keys)
    }

    // ---- D1 收尾口径（第①案 宿主定格通知）：FINALE 由宿主调 finale() 显式进入 ----

    @Test
    fun `宿主定格通知 finale 单次调用进入 FINALE 箫轨`() {
        val pool = SpyPool()
        BgmController.bindPool(pool)
        BgmController.bindPlayerSide("red")

        BgmController.finale()

        assertEquals(listOf(BgmPhase.FINALE), pool.phases)
        assertEquals(listOf(BgmAssetKeys.XIAO_ECHO), pool.keys)
    }

    @Test
    fun `finale 重复调用幂等只播放一次不重播`() {
        val pool = SpyPool()
        BgmController.bindPool(pool)
        BgmController.bindPlayerSide("red")

        BgmController.finale()
        BgmController.finale()

        assertEquals("FINALE 重复通知不得重播同轨", 1, pool.playCount)
        assertEquals(listOf(BgmPhase.FINALE), pool.phases)
    }

    @Test
    fun `未绑定己方阵营调用 finale 先告警再进入 FINALE`() {
        val pool = SpyPool()
        val sink = RecordingSink()
        BgmController.bindPool(pool)
        BgmController.bindWarningSink(sink)

        BgmController.finale()

        assertEquals(listOf(BgmPhase.FINALE), pool.phases)
        assertTrue("未绑定己方阵营须留一条降级告警", sink.messages.isNotEmpty())
        assertTrue(sink.messages.any { it.contains("己方阵营") })
    }

    @Test
    fun `战后轨之后宿主定格通知进入 FINALE 序列`() {
        val pool = SpyPool()
        BgmController.bindPool(pool)
        BgmController.bindPlayerSide("red")
        val victory = VictoryResult("red", "annihilate", "测试胜利")

        BgmController.checkPhase(stubResult(victory = victory))
        BgmController.finale()

        assertEquals(listOf(BgmPhase.POST_WIN, BgmPhase.FINALE), pool.phases)
        assertEquals(listOf(BgmAssetKeys.XIAO_ECHO, BgmAssetKeys.XIAO_ECHO), pool.keys)
    }

    @Test
    fun `阶段未变不重起同轨连续两次仅播放一次`() {
        val pool = SpyPool()
        BgmController.bindPool(pool)
        val result = stubResult(moves = listOf(stubMove()))

        BgmController.checkPhase(result)
        BgmController.checkPhase(result)

        assertEquals("阶段未变不得重起同轨", 1, pool.playCount)
        assertEquals(listOf(BgmPhase.MARCH), pool.phases)
    }

    @Test
    fun `未绑定己方阵营且胜利非空按 POST_WIN 播放并记录告警`() {
        val pool = SpyPool()
        val sink = RecordingSink()
        BgmController.bindPool(pool)
        BgmController.bindWarningSink(sink)

        BgmController.checkPhase(stubResult(victory = VictoryResult("blue", "rout", "测试未绑定")))

        assertEquals(listOf(BgmPhase.POST_WIN), pool.phases)
        assertTrue("未绑定己方阵营须留一条降级告警", sink.messages.isNotEmpty())
        assertTrue(sink.messages.any { it.contains("己方阵营") })
    }
}
