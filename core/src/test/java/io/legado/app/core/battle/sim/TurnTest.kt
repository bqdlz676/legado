package io.legado.app.core.battle.sim

import io.legado.app.core.battle.sim.turn.TurnNote
import io.legado.app.core.battle.sim.turn.TurnPlan
import io.legado.app.core.battle.sim.turn.TurnRules
import io.legado.app.core.battle.sim.turn.TurnScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 回合行动序排程单测（纯 JVM，只用 org.junit，不引平台类型）。
 *
 * 断言回源生产件口径：速度降序、同速按名典序、回合上限、非法输入阻断不抛；
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class TurnTest {

    /** 行动方便捷构造：时间戳固定入参，避免测试依赖系统钟。 */
    private fun act(
        id: String,
        name: String,
        faction: String = "red",
        speed: Int = 5,
    ) = TurnPlan.ActTicket(actorId = id, actorName = name, factionId = faction, speed = speed)

    /** 排程便捷入口：回合号 / 上限 / 行动表均可覆盖。 */
    private fun plan(
        round: Int = 1,
        max: Int = TurnRules.DEFAULT_MAX_ROUNDS,
        acts: List<TurnPlan.ActTicket>,
    ) = TurnScheduler.plan(round, max, acts, 12345L)

    /** 速度高者先动；改坏降序会按录入顺序排。 */
    @Test
    fun speed_higherActsFirst() {
        val result = plan(acts = listOf(act("a", "甲", speed = 3), act("b", "乙", speed = 8), act("c", "丙", speed = 5)))
        assertTrue("合法输入应正常排程", result is TurnPlan.Scheduled)
        val scheduled = result as TurnPlan.Scheduled
        assertEquals("首位为速度 8 的乙", "b", scheduled.acts[0].actorId)
        assertEquals("次位为速度 5 的丙", "c", scheduled.acts[1].actorId)
        assertEquals("末位为速度 3 的甲", "a", scheduled.acts[2].actorId)
    }

    /** 同速按名称典序升序；改坏平局规则会保留录入顺序。 */
    @Test
    fun sameSpeed_tieBrokenByNameLex() {
        val result = plan(acts = listOf(act("b", "乙", speed = 5), act("a", "甲", speed = 5), act("c", "丙", speed = 5)))
        val scheduled = result as TurnPlan.Scheduled
        // compareTo 按 Unicode 码点字典序：丙(4E19) < 乙(4E59) < 甲(7532)，故序为丙、乙、甲（非拼音习惯序）。
        assertEquals("字典序首位为丙", "丙", scheduled.acts[0].actorName)
        assertEquals("字典序次位为乙", "乙", scheduled.acts[1].actorName)
        assertEquals("字典序末位为甲", "甲", scheduled.acts[2].actorName)
        assertTrue("同速组应记典序破平局留痕", scheduled.notes.contains(TurnNote.TieBrokenByName))
    }

    /** 排程结果回带回合号 / 时间戳 / 行动位序号；改坏会丢字段或序号错位。 */
    @Test
    fun scheduled_carriesRoundNowMsAndPositions() {
        val result = plan(round = 7, acts = listOf(act("a", "甲"), act("b", "乙")))
        val scheduled = result as TurnPlan.Scheduled
        assertEquals("回合号如实回带", 7, scheduled.round)
        assertEquals("时间戳由入参携带", 12345L, scheduled.nowMs)
        assertEquals("行动位序号从 0 起", 0, scheduled.acts[0].position)
    }

    /** 阵营标识原样保留；改坏会在排序中丢归属。 */
    @Test
    fun factionId_preserved() {
        val result = plan(acts = listOf(act("a", "甲", faction = "blue")))
        val scheduled = result as TurnPlan.Scheduled
        assertEquals("阵营标识回带", "blue", scheduled.acts[0].factionId)
    }

    /** 回合号达上限走 LimitReached；改坏会继续排行动序。 */
    @Test
    fun limitReached_returnsLimitReached() {
        val result = plan(round = 30, max = 30, acts = listOf(act("a", "甲")))
        assertTrue("触上限应走 LimitReached", result is TurnPlan.LimitReached)
        val reached = result as TurnPlan.LimitReached
        assertEquals("上限如实回带", 30, reached.maxRounds)
        assertTrue("应记触上限留痕", reached.notes.contains(TurnNote.RoundLimitReached))
    }

    /** 负回合号阻断；改坏会钳到 0 继续排程。 */
    @Test
    fun negativeRound_blocked() {
        val result = plan(round = -1, acts = listOf(act("a", "甲")))
        assertTrue("负回合号应阻断", result is TurnPlan.Blocked)
        val blocked = result as TurnPlan.Blocked
        assertTrue("理由应点明回合号", blocked.reason.contains("回合号"))
        assertTrue("应记回合号非法留痕", blocked.notes.contains(TurnNote.InvalidRound))
    }

    /** 回合上限 <1 阻断；改坏会用 0 上限静默兜底。 */
    @Test
    fun invalidMaxRounds_blocked() {
        val result = plan(max = 0, acts = listOf(act("a", "甲")))
        assertTrue("非法上限应阻断", result is TurnPlan.Blocked)
        assertTrue("理由应点明上限", (result as TurnPlan.Blocked).reason.contains("上限"))
    }

    /** 空白行动方标识阻断；改坏会把无名队伍排进序列。 */
    @Test
    fun blankActorId_blocked() {
        val result = plan(acts = listOf(act("  ", "甲")))
        assertTrue("空白标识应阻断", result is TurnPlan.Blocked)
        assertTrue("应记空白标识留痕", (result as TurnPlan.Blocked).notes.contains(TurnNote.BlankActorId))
    }

    /** 空白行动方名称阻断（无法典序定序）；改坏会拿空串参与比较。 */
    @Test
    fun blankActorName_blocked() {
        val result = plan(acts = listOf(act("a", "  ")))
        assertTrue("空白名称应阻断", result is TurnPlan.Blocked)
        assertTrue("应记空白名称留痕", (result as TurnPlan.Blocked).notes.contains(TurnNote.BlankActorName))
    }

    /** 负速度阻断；改坏会按 0 速度静默兜底。 */
    @Test
    fun negativeSpeed_blocked() {
        val result = plan(acts = listOf(act("a", "甲", speed = -2)))
        assertTrue("负速度应阻断", result is TurnPlan.Blocked)
        assertTrue("应记负速度留痕", (result as TurnPlan.Blocked).notes.contains(TurnNote.NegativeSpeed))
    }

    /** 重复行动方标识阻断；改坏会合并成同一方静默推进。 */
    @Test
    fun duplicateActorId_blocked() {
        val result = plan(acts = listOf(act("a", "甲"), act("a", "甲二号")))
        assertTrue("重复标识应阻断", result is TurnPlan.Blocked)
        assertTrue("应记重复登记留痕", (result as TurnPlan.Blocked).notes.contains(TurnNote.DuplicateActorId))
    }

    /** 空行动表阻断；改坏会按「单方无事」兜底成空排程。 */
    @Test
    fun emptyActors_blocked() {
        val result = plan(acts = emptyList())
        assertTrue("空行动表应阻断", result is TurnPlan.Blocked)
        assertTrue("应记空表留痕", (result as TurnPlan.Blocked).notes.contains(TurnNote.EmptyActors))
    }

    /** 同速组内行动方标 tieBroken，异速行动方不标；改坏会全标或全不标。 */
    @Test
    fun tieBrokenFlag_setOnTieGroupOnly() {
        val result = plan(acts = listOf(act("b", "乙", speed = 5), act("a", "甲", speed = 5), act("c", "丙", speed = 9)))
        val scheduled = result as TurnPlan.Scheduled
        assertEquals("异速行动方不标平局", false, scheduled.acts[0].tieBroken)
        assertEquals("同速行动方标平局", true, scheduled.acts[1].tieBroken)
        assertEquals("同速行动方标平局", true, scheduled.acts[2].tieBroken)
    }
}
