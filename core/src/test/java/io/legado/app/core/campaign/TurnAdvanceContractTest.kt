package io.legado.app.core.campaign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 回合推进与终局判定契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：主路径继续推进附三项变更量；五类终局各一条主路径；同时成立按写死优先级收口；
 * 缺字段 / 回合越界 / 空军队列表 / 负规模 / 重复阵营落 Blocked，不按默认继续兜底；
 * 双方同时覆没落僵持（无胜负），不归全军覆没。
 */
class TurnAdvanceContractTest {

    private fun side(
        sideId: String = "red",
        sideName: String = "红方",
        strengthBefore: Double = 80.0,
        strengthAfter: Double = 70.0,
        moraleBefore: DefendHoldContract.MoraleGrade = DefendHoldContract.MoraleGrade.STEADY,
        moraleAfter: DefendHoldContract.MoraleGrade = DefendHoldContract.MoraleGrade.WAVERING,
        supplyBefore: Double = 30.0,
        supplyAfter: Double = 24.0,
        withdrawn: Boolean = false,
        combatReady: Boolean = true,
    ) = TurnAdvanceContract.SideTurnRecord(
        sideId = sideId,
        sideName = sideName,
        strengthBefore = strengthBefore,
        strengthAfter = strengthAfter,
        moraleBefore = moraleBefore,
        moraleAfter = moraleAfter,
        supplyBefore = supplyBefore,
        supplyAfter = supplyAfter,
        withdrawn = withdrawn,
        combatReady = combatReady,
    )

    private fun snapshot(
        sides: List<TurnAdvanceContract.SideTurnRecord> = listOf(
            side(),
            side(sideId = "blue", sideName = "蓝方"),
        ),
        phase: InstructionExecutionContract.CampaignPhase =
            InstructionExecutionContract.CampaignPhase.ONGOING,
        turn: Int = 3,
        duration: Int = 30,
        objectiveAchieved: Boolean? = false,
        stalemateTurns: Int? = 0,
    ) = TurnAdvanceContract.TurnAdvanceSnapshot(
        phase = phase,
        turn = turn,
        duration = duration,
        objectiveAchieved = objectiveAchieved,
        stalemateTurns = stalemateTurns,
        sides = sides,
    )

    private fun continuing(result: TurnAdvanceContract.TurnOutcome) =
        result as TurnAdvanceContract.TurnOutcome.Continuing

    private fun ended(result: TurnAdvanceContract.TurnOutcome) =
        result as TurnAdvanceContract.TurnOutcome.Ended

    private fun blocked(result: TurnAdvanceContract.TurnOutcome) =
        result as TurnAdvanceContract.TurnOutcome.Blocked

    // ── 主路径：继续推进 ────────────────────────────────────────

    @Test
    fun `ongoing snapshot advances to next turn with non-empty delta`() {
        // 主路径①：双方可战、未达成、未撤离、未超时、僵持计数为零 → Continuing；
        // nextTurn 递增，三项变更量按快照前后值汇总，不是空转。
        val result = TurnAdvanceContract.Contract.advance(snapshot())
        assertTrue("未命中终局应继续推进", result is TurnAdvanceContract.TurnOutcome.Continuing)
        val next = continuing(result)
        assertEquals("下一回合号 = 当前回合号 + 1", 4, next.nextTurn)
        assertEquals("兵力变更量：双方各折损 10", -20.0, next.delta.strength, 1e-9)
        assertEquals("补给变更量：双方各消耗 6", -12.0, next.delta.supply, 1e-9)
        assertEquals("士气变更量：两档同降一级归一化后取均值",
            -1.0 / 3.0, next.delta.morale, 1e-9)
        assertTrue("推进说明应点明下一回合", next.note.contains("第 4 回合"))
    }

    // ── 主路径：五种结局各一条 ──────────────────────────────────

    @Test
    fun `objective achieved ends with objective met`() {
        // 结局①目标达成：达成标志为真即收场；胜方归属留待上层补记，本内核不猜。
        val result = TurnAdvanceContract.Contract.advance(
            snapshot(objectiveAchieved = true),
        )
        assertTrue("达成标志为真应终局", result is TurnAdvanceContract.TurnOutcome.Ended)
        val ended = ended(result)
        assertEquals("终局类型为目标达成",
            TurnAdvanceContract.EndType.OBJECTIVE_MET, ended.type)
        assertNull("本内核不猜胜方归属", ended.winnerSideId)
        assertTrue("判定依据应点明目标达成", ended.reason.contains("目标已达成"))
    }

    @Test
    fun `one side wiped ends with annihilation`() {
        // 结局②全军覆没：仅蓝方失去作战能力，红方仍可战 → 红胜蓝覆没。
        val result = TurnAdvanceContract.Contract.advance(
            snapshot(
                sides = listOf(
                    side(),
                    side(sideId = "blue", sideName = "蓝方", combatReady = false),
                ),
            ),
        )
        assertTrue("一方覆没应终局", result is TurnAdvanceContract.TurnOutcome.Ended)
        val ended = ended(result)
        assertEquals("终局类型为全军覆没",
            TurnAdvanceContract.EndType.ANNIHILATED, ended.type)
        assertEquals("胜方为仍可战的红方", "red", ended.winnerSideId)
        assertEquals("败方为覆没的蓝方", "blue", ended.loserSideId)
        assertTrue("判定依据应点明覆没", ended.reason.contains("全军覆没"))
    }

    @Test
    fun `all sides withdrawn ends with mutual withdrawal`() {
        // 结局③双方撤离：全部参战方均已下令撤离，不论剩余兵力。
        val result = TurnAdvanceContract.Contract.advance(
            snapshot(
                sides = listOf(
                    side(withdrawn = true),
                    side(sideId = "blue", sideName = "蓝方", withdrawn = true),
                ),
            ),
        )
        assertTrue("全员撤离应终局", result is TurnAdvanceContract.TurnOutcome.Ended)
        val ended = ended(result)
        assertEquals("终局类型为双方撤离",
            TurnAdvanceContract.EndType.MUTUAL_WITHDRAWAL, ended.type)
        assertNull("撤离收场无胜方", ended.winnerSideId)
        assertTrue("判定依据应点明撤离", ended.reason.contains("撤离"))
    }

    @Test
    fun `turn reaches duration ends with timeout`() {
        // 结局④超时：回合号达到上限，胜负 / 撤离均未命中。
        val result = TurnAdvanceContract.Contract.advance(
            snapshot(turn = 30, duration = 30),
        )
        assertTrue("达到上限应终局", result is TurnAdvanceContract.TurnOutcome.Ended)
        val ended = ended(result)
        assertEquals("终局类型为超时", TurnAdvanceContract.EndType.TIMEOUT, ended.type)
        assertTrue("判定依据应点明回合上限", ended.reason.contains("上限 30"))
    }

    @Test
    fun `stalemate counter threshold ends with stalemate`() {
        // 结局⑤僵持：双方均可战，但连续无进展回合数触顶。
        val result = TurnAdvanceContract.Contract.advance(
            snapshot(stalemateTurns = 6),
        )
        assertTrue("僵持计数触顶应终局", result is TurnAdvanceContract.TurnOutcome.Ended)
        val ended = ended(result)
        assertEquals("终局类型为僵持", TurnAdvanceContract.EndType.STALEMATE, ended.type)
        assertNull("僵持收场无胜方", ended.winnerSideId)
        assertTrue("判定依据应点明僵持门槛", ended.reason.contains("僵持门槛"))
    }

    // ── 优先级：同时成立的两类按写死顺序取舍 ─────────────────────

    @Test
    fun `objective met beats annihilation when both hold`() {
        // 优先级①>②：目标已达成且一方覆没同时成立 → 取目标达成，不记全军覆没。
        val result = TurnAdvanceContract.Contract.advance(
            snapshot(
                objectiveAchieved = true,
                sides = listOf(
                    side(),
                    side(sideId = "blue", sideName = "蓝方", combatReady = false),
                ),
            ),
        )
        val ended = ended(result)
        assertEquals("达成与覆没同时成立取目标达成",
            TurnAdvanceContract.EndType.OBJECTIVE_MET, ended.type)
    }

    @Test
    fun `annihilation beats withdrawal when both hold`() {
        // 优先级②>③：一方覆没且双方均下令撤离同时成立 → 取全军覆没，战损优先于撤离姿态。
        val result = TurnAdvanceContract.Contract.advance(
            snapshot(
                sides = listOf(
                    side(withdrawn = true),
                    side(
                        sideId = "blue",
                        sideName = "蓝方",
                        withdrawn = true,
                        combatReady = false,
                    ),
                ),
            ),
        )
        val ended = ended(result)
        assertEquals("覆没与撤离同时成立取全军覆没",
            TurnAdvanceContract.EndType.ANNIHILATED, ended.type)
        assertEquals("败方仍记为覆没的蓝方", "blue", ended.loserSideId)
    }

    @Test
    fun `withdrawal beats timeout when both hold`() {
        // 优先级③>④：全员撤离且回合已达上限同时成立 → 取双方撤离，主动终局先于被动时限。
        val result = TurnAdvanceContract.Contract.advance(
            snapshot(
                turn = 30,
                duration = 30,
                sides = listOf(
                    side(withdrawn = true),
                    side(sideId = "blue", sideName = "蓝方", withdrawn = true),
                ),
            ),
        )
        val ended = ended(result)
        assertEquals("撤离与超时同时成立取双方撤离",
            TurnAdvanceContract.EndType.MUTUAL_WITHDRAWAL, ended.type)
    }

    @Test
    fun `timeout beats stalemate when both hold`() {
        // 优先级④>⑤：僵持计数触顶且回合已达上限同时成立 → 取超时，不记僵持获胜。
        val result = TurnAdvanceContract.Contract.advance(
            snapshot(turn = 30, duration = 30, stalemateTurns = 6),
        )
        val ended = ended(result)
        assertEquals("超时与僵持同时成立取超时",
            TurnAdvanceContract.EndType.TIMEOUT, ended.type)
    }

    // ── 边界：缺字段 / 越界 / 空表 / 双覆没 / 补给归零 ────────────

    @Test
    fun `missing objective flag yields blocked`() {
        // 边界：达成标志缺位 → Blocked，不补默认「未达成」继续推进。
        val result = TurnAdvanceContract.Contract.advance(
            snapshot(objectiveAchieved = null),
        )
        assertTrue("缺达成标志应阻断", result is TurnAdvanceContract.TurnOutcome.Blocked)
        assertTrue("理由应点明缺达成标志", blocked(result).reason.contains("目标达成标志"))
    }

    @Test
    fun `missing stalemate counter yields blocked`() {
        // 边界：僵持计数缺位 → Blocked，不用 0 默认值兜底。
        val result = TurnAdvanceContract.Contract.advance(
            snapshot(stalemateTurns = null),
        )
        assertTrue("缺僵持计数应阻断", result is TurnAdvanceContract.TurnOutcome.Blocked)
        assertTrue("理由应点明僵持计数", blocked(result).reason.contains("僵持回合数"))
    }

    @Test
    fun `negative turn yields blocked`() {
        // 边界：回合号为负属快照数据异常 → Blocked。
        val result = TurnAdvanceContract.Contract.advance(snapshot(turn = -1))
        assertTrue("负回合号应阻断", result is TurnAdvanceContract.TurnOutcome.Blocked)
        assertTrue("理由应点明回合号异常", blocked(result).reason.contains("回合号"))
    }

    @Test
    fun `both sides wiped ends as stalemate without victor`() {
        // 边界：双方同时覆没（均不可战、未撤离）→ 僵持无胜负，不归全军覆没（覆没须有一方幸存）。
        val result = TurnAdvanceContract.Contract.advance(
            snapshot(
                sides = listOf(
                    side(combatReady = false),
                    side(sideId = "blue", sideName = "蓝方", combatReady = false),
                ),
            ),
        )
        val ended = ended(result)
        assertEquals("双方同时覆没落僵持",
            TurnAdvanceContract.EndType.STALEMATE, ended.type)
        assertNull("僵局无胜方", ended.winnerSideId)
        assertNull("僵局无败方", ended.loserSideId)
        assertTrue("判定依据应点明同时覆没", ended.reason.contains("同时覆没"))
    }

    @Test
    fun `empty army list yields blocked`() {
        // 边界：阵营军队列表为空 → Blocked，不按「单方无事」兜底成继续推进。
        val result = TurnAdvanceContract.Contract.advance(snapshot(sides = emptyList()))
        assertTrue("空军队列表应阻断", result is TurnAdvanceContract.TurnOutcome.Blocked)
        assertTrue("理由应点明军队列表为空", blocked(result).reason.contains("军队列表为空"))
    }

    @Test
    fun `supply depleted but other gates open continues`() {
        // 边界：补给归零但目标未达成、未覆没、未撤离、未超时、僵持未触顶 → 继续推进；
        // 补给变更量如实记为消耗，不因补给归零直接判终局。
        val result = TurnAdvanceContract.Contract.advance(
            snapshot(
                sides = listOf(
                    side(supplyBefore = 30.0, supplyAfter = 0.0),
                    side(sideId = "blue", sideName = "蓝方", supplyBefore = 30.0, supplyAfter = 0.0),
                ),
            ),
        )
        assertTrue("补给归零未到终局应继续推进",
            result is TurnAdvanceContract.TurnOutcome.Continuing)
        val next = continuing(result)
        assertEquals("补给变更量：双方各耗尽 30", -60.0, next.delta.supply, 1e-9)
        assertEquals("下一回合号仍正常递增", 4, next.nextTurn)
    }

    @Test
    fun `negative strength yields blocked`() {
        // 边界：回合后兵力为负属数据异常 → Blocked，不用 0 兜底。
        val result = TurnAdvanceContract.Contract.advance(
            snapshot(sides = listOf(side(strengthAfter = -5.0))),
        )
        assertTrue("负兵力应阻断", result is TurnAdvanceContract.TurnOutcome.Blocked)
        assertTrue("理由应点明兵力异常", blocked(result).reason.contains("兵力为负"))
    }

    @Test
    fun `duplicate side id yields blocked`() {
        // 边界：阵营标识重复登记 → Blocked，不合并成同一方静默推进。
        val result = TurnAdvanceContract.Contract.advance(
            snapshot(
                sides = listOf(
                    side(),
                    side(sideId = "red", sideName = "红方乙"),
                ),
            ),
        )
        assertTrue("重复阵营标识应阻断", result is TurnAdvanceContract.TurnOutcome.Blocked)
        assertTrue("理由应点明重复登记", blocked(result).reason.contains("重复登记"))
    }

    @Test
    fun `illegal duration yields blocked`() {
        // 边界：回合上限小于 1 属数据异常 → Blocked。
        val result = TurnAdvanceContract.Contract.advance(snapshot(duration = 0))
        assertTrue("非法回合上限应阻断", result is TurnAdvanceContract.TurnOutcome.Blocked)
        assertTrue("理由应点明回合上限", blocked(result).reason.contains("回合上限"))
    }

    @Test
    fun `finished phase yields blocked`() {
        // 边界：阶段已终局，不再接纳回合推进。
        val result = TurnAdvanceContract.Contract.advance(
            snapshot(phase = InstructionExecutionContract.CampaignPhase.FINISHED),
        )
        assertTrue("终局阶段应阻断", result is TurnAdvanceContract.TurnOutcome.Blocked)
        assertTrue("理由应点明终局阶段", blocked(result).reason.contains("终局"))
    }

    @Test
    fun `negative supply yields blocked`() {
        // 边界：回合后补给为负属数据异常 → Blocked。
        val result = TurnAdvanceContract.Contract.advance(
            snapshot(sides = listOf(side(supplyAfter = -2.0))),
        )
        assertTrue("负补给应阻断", result is TurnAdvanceContract.TurnOutcome.Blocked)
        assertTrue("理由应点明补给异常", blocked(result).reason.contains("补给为负"))
    }
}
