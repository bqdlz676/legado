package io.legado.app.core.campaign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 指令执行契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：本批 4 种动作（ROUT / CAPTURE / ANNIHILATE / DEFEND_FALL）主路径终态互斥；
 * 未知动作落 Unsupported；目标缺失 / 已出局 / 重复执行 / 终局阶段 / 字段越界落 Rejected，
 * 不按默认成功兜底；被俘与全歼 / 殉国的投降标记口径不得串账。
 */
class InstructionExecutionContractTest {

    private fun army(
        id: String = "red1",
        name: String = "红一军",
        strength: Double = 80.0,
        morale: DefendHoldContract.MoraleGrade = DefendHoldContract.MoraleGrade.STEADY,
        intent: InstructionExecutionContract.IntentGrade =
            InstructionExecutionContract.IntentGrade.HOLD,
        alive: Boolean = true,
        surrendered: Boolean = false,
    ) = InstructionExecutionContract.ArmySnapshot(
        id = id,
        name = name,
        sideId = "red",
        strength = strength,
        morale = morale,
        intent = intent,
        alive = alive,
        surrendered = surrendered,
    )

    private fun snapshot(
        armies: List<InstructionExecutionContract.ArmySnapshot> = listOf(army()),
        phase: InstructionExecutionContract.CampaignPhase =
            InstructionExecutionContract.CampaignPhase.ONGOING,
        turn: Int = 3,
        executed: Set<String> = emptySet(),
    ) = InstructionExecutionContract.CampaignSnapshot(
        phase = phase,
        turn = turn,
        armies = armies,
        executedInstructionIds = executed,
    )

    private fun instruction(
        action: InstructionExecutionContract.InstructionAction?,
        targetId: String? = "red1",
        id: String = "ev-1",
        rawLabel: String = "rout",
        reason: String = "测试事件",
    ) = InstructionExecutionContract.Instruction(
        id = id,
        rawLabel = rawLabel,
        action = action,
        targetId = targetId,
        reason = reason,
    )

    private fun applied(result: InstructionExecutionContract.ExecutionResult) =
        result as InstructionExecutionContract.ExecutionResult.Applied

    // ── 主路径：本批 4 种动作各一条 ──────────────────────────────

    @Test
    fun `rout breaks morale and switches intent to rout`() {
        // 主路径①ROUT：士气触溃散下限、意图转溃逃；兵力与存活位不动。
        val result = InstructionExecutionContract.Contract.execute(
            snapshot(),
            instruction(InstructionExecutionContract.InstructionAction.ROUT),
        )
        assertTrue("ROUT 应生效", result is InstructionExecutionContract.ExecutionResult.Applied)
        val change = applied(result).change
        assertEquals("目标标识回源快照", "red1", change.targetId)
        assertEquals("溃散后士气档", DefendHoldContract.MoraleGrade.BROKEN, change.morale)
        assertEquals("溃散后意图档", InstructionExecutionContract.IntentGrade.ROUT, change.intent)
        assertEquals("ROUT 不出局，规模回源快照", 80.0, change.strength, 1e-9)
        assertTrue("ROUT 不出局", change.alive)
        assertFalse("ROUT 不标被俘", change.surrendered)
        assertTrue("变更描述应点明溃散", change.description.contains("溃散"))
    }

    @Test
    fun `capture marks surrendered and puts army out of action`() {
        // 主路径②CAPTURE：被俘标记置真、解散出局、规模归零；士气档保持快照原值。
        val result = InstructionExecutionContract.Contract.execute(
            snapshot(
                armies = listOf(
                    army(morale = DefendHoldContract.MoraleGrade.WAVERING),
                ),
            ),
            instruction(InstructionExecutionContract.InstructionAction.CAPTURE, rawLabel = "capture"),
        )
        assertTrue("CAPTURE 应生效", result is InstructionExecutionContract.ExecutionResult.Applied)
        val change = applied(result).change
        assertTrue("被俘标记置真", change.surrendered)
        assertFalse("被俘后出局", change.alive)
        assertEquals("出局规模归零", 0.0, change.strength, 1e-9)
        assertEquals("被俘不另判崩溃，士气回源快照",
            DefendHoldContract.MoraleGrade.WAVERING, change.morale)
        assertEquals("被俘意图回源快照",
            InstructionExecutionContract.IntentGrade.HOLD, change.intent)
        assertTrue("变更描述应点明被俘", change.description.contains("被俘"))
    }

    @Test
    fun `annihilate wipes out army without surrender flag`() {
        // 主路径③ANNIHILATE：全歼出局、规模归零、士气崩溃；非投降，被俘标记保持原值 false。
        val result = InstructionExecutionContract.Contract.execute(
            snapshot(),
            instruction(InstructionExecutionContract.InstructionAction.ANNIHILATE, rawLabel = "annihilate"),
        )
        assertTrue("ANNIHILATE 应生效", result is InstructionExecutionContract.ExecutionResult.Applied)
        val change = applied(result).change
        assertFalse("全歼出局", change.alive)
        assertEquals("全歼规模归零", 0.0, change.strength, 1e-9)
        assertEquals("全歼后士气崩溃", DefendHoldContract.MoraleGrade.BROKEN, change.morale)
        assertFalse("全歼非投降，被俘标记不为真", change.surrendered)
        assertTrue("变更描述应点明覆没", change.description.contains("覆没"))
    }

    @Test
    fun `defend fall disbands martyr without surrender flag`() {
        // 主路径④DEFEND_FALL：据点失守殉国出局；与全歼的区分是描述口径，投降标记同样为 false。
        val result = InstructionExecutionContract.Contract.execute(
            snapshot(),
            instruction(
                InstructionExecutionContract.InstructionAction.DEFEND_FALL,
                rawLabel = "defendFall",
            ),
        )
        assertTrue("DEFEND_FALL 应生效", result is InstructionExecutionContract.ExecutionResult.Applied)
        val change = applied(result).change
        assertFalse("殉国出局", change.alive)
        assertEquals("殉国规模归零", 0.0, change.strength, 1e-9)
        assertEquals("殉国后士气崩溃", DefendHoldContract.MoraleGrade.BROKEN, change.morale)
        assertFalse("殉国非投降", change.surrendered)
        assertTrue("变更描述应点明殉国", change.description.contains("殉国"))
    }

    // ── 边界：未知动作 / 缺字段 / 重复 / 阶段冲突 ─────────────────

    @Test
    fun `unknown action label yields unsupported`() {
        // 边界：未知 action 解析不出 → Unsupported，不猜最近动作、不按成功兜底。
        val parsed = InstructionExecutionContract.Contract.parseAction("fireAttack")
        assertEquals("未知标签应解析不出", null, parsed)
        val result = InstructionExecutionContract.Contract.execute(
            snapshot(),
            instruction(action = null, rawLabel = "fireAttack"),
        )
        assertTrue("未知动作应落 Unsupported",
            result is InstructionExecutionContract.ExecutionResult.Unsupported)
        val unsupported = result as InstructionExecutionContract.ExecutionResult.Unsupported
        assertTrue("理由应点明未知 action", unsupported.reason.contains("未知 action"))
    }

    @Test
    fun `target army absent from snapshot yields rejected`() {
        // 边界：目标 id 在快照军队表中查无此军 → Rejected，不补默认军队。
        val result = InstructionExecutionContract.Contract.execute(
            snapshot(),
            instruction(
                InstructionExecutionContract.InstructionAction.ROUT,
                targetId = "ghost",
            ),
        )
        assertTrue("查无此军应落 Rejected",
            result is InstructionExecutionContract.ExecutionResult.Rejected)
        val rejected = result as InstructionExecutionContract.ExecutionResult.Rejected
        assertTrue("理由应点明目标缺失", rejected.reason.contains("不在当前快照"))
    }

    @Test
    fun `blank target id yields rejected`() {
        // 边界：目标 id 空白 → Rejected，不允许全局空目标指令静默生效。
        val result = InstructionExecutionContract.Contract.execute(
            snapshot(),
            instruction(
                InstructionExecutionContract.InstructionAction.ROUT,
                targetId = "   ",
            ),
        )
        assertTrue("空白目标应落 Rejected",
            result is InstructionExecutionContract.ExecutionResult.Rejected)
        val rejected = result as InstructionExecutionContract.ExecutionResult.Rejected
        assertTrue("理由应点明目标缺失", rejected.reason.contains("目标缺失"))
    }

    @Test
    fun `already out of action target rejected`() {
        // 边界：目标已出局（alive=false）不再重复结算；ROUT 也不例外回补。
        val result = InstructionExecutionContract.Contract.execute(
            snapshot(armies = listOf(army(alive = false))),
            instruction(InstructionExecutionContract.InstructionAction.ROUT),
        )
        assertTrue("已出局目标应落 Rejected",
            result is InstructionExecutionContract.ExecutionResult.Rejected)
        val rejected = result as InstructionExecutionContract.ExecutionResult.Rejected
        assertTrue("理由应点明失去作战能力", rejected.reason.contains("作战能力"))
    }

    @Test
    fun `repeated instruction id rejected`() {
        // 边界：同一指令 id 已在已执行集合中 → Rejected，不重复产生变更。
        val result = InstructionExecutionContract.Contract.execute(
            snapshot(executed = setOf("ev-1")),
            instruction(InstructionExecutionContract.InstructionAction.ROUT, id = "ev-1"),
        )
        assertTrue("重复执行应落 Rejected",
            result is InstructionExecutionContract.ExecutionResult.Rejected)
        val rejected = result as InstructionExecutionContract.ExecutionResult.Rejected
        assertTrue("理由应点明已执行过", rejected.reason.contains("已执行过"))
    }

    @Test
    fun `finished phase rejects any instruction`() {
        // 边界：战役已终局阶段，指令与当前阶段冲突 → Rejected，不再改下游字段。
        val result = InstructionExecutionContract.Contract.execute(
            snapshot(phase = InstructionExecutionContract.CampaignPhase.FINISHED),
            instruction(InstructionExecutionContract.InstructionAction.ROUT),
        )
        assertTrue("终局阶段应落 Rejected",
            result is InstructionExecutionContract.ExecutionResult.Rejected)
        val rejected = result as InstructionExecutionContract.ExecutionResult.Rejected
        assertTrue("理由应点明终局", rejected.reason.contains("终局"))
    }

    @Test
    fun `negative snapshot strength yields rejected`() {
        // 边界：快照规模为负属数据异常 → Rejected，不用 0 或默认规模兜底。
        val result = InstructionExecutionContract.Contract.execute(
            snapshot(armies = listOf(army(strength = -5.0))),
            instruction(InstructionExecutionContract.InstructionAction.ROUT),
        )
        assertTrue("负规模应落 Rejected",
            result is InstructionExecutionContract.ExecutionResult.Rejected)
        val rejected = result as InstructionExecutionContract.ExecutionResult.Rejected
        assertTrue("理由应点明数据异常", rejected.reason.contains("数据异常"))
    }

    @Test
    fun `negative turn yields rejected`() {
        // 边界：回合号为负属快照数据异常 → Rejected。
        val result = InstructionExecutionContract.Contract.execute(
            snapshot(turn = -1),
            instruction(InstructionExecutionContract.InstructionAction.ROUT),
        )
        assertTrue("负回合号应落 Rejected",
            result is InstructionExecutionContract.ExecutionResult.Rejected)
        val rejected = result as InstructionExecutionContract.ExecutionResult.Rejected
        assertTrue("理由应点明回合号异常", rejected.reason.contains("回合号"))
    }

    @Test
    fun `action aliases parse known labels and reject unknown`() {
        // 标签解析：camelCase / 英文 / 中文别名命中本批四动作；陌生标签与空标签返回 null。
        assertEquals("rout 标签命中",
            InstructionExecutionContract.InstructionAction.ROUT,
            InstructionExecutionContract.Contract.parseAction("rout"))
        assertEquals("capture 标签命中",
            InstructionExecutionContract.InstructionAction.CAPTURE,
            InstructionExecutionContract.Contract.parseAction("capture"))
        assertEquals("annihilate 标签命中",
            InstructionExecutionContract.InstructionAction.ANNIHILATE,
            InstructionExecutionContract.Contract.parseAction("annihilate"))
        assertEquals("defendFall 驼峰标签命中",
            InstructionExecutionContract.InstructionAction.DEFEND_FALL,
            InstructionExecutionContract.Contract.parseAction("defendFall"))
        assertEquals("中文别名「全歼」命中",
            InstructionExecutionContract.InstructionAction.ANNIHILATE,
            InstructionExecutionContract.Contract.parseAction("全歼"))
        assertEquals("陌生标签解析不出", null,
            InstructionExecutionContract.Contract.parseAction("ambush"))
        assertEquals("空标签解析不出", null,
            InstructionExecutionContract.Contract.parseAction(null))
    }

    @Test
    fun `capture keeps original intent unlike rout`() {
        // 口径区分：CAPTURE 不改写意图；ROUT 才把意图落到 ROUT。两动作意图终态不得串账。
        val holdArmy = army(intent = InstructionExecutionContract.IntentGrade.ADVANCE)
        val captureResult = InstructionExecutionContract.Contract.execute(
            snapshot(armies = listOf(holdArmy)),
            instruction(InstructionExecutionContract.InstructionAction.CAPTURE),
        )
        val captureChange = applied(captureResult).change
        assertEquals("被俘保留原意图 ADVANCE",
            InstructionExecutionContract.IntentGrade.ADVANCE, captureChange.intent)

        val routResult = InstructionExecutionContract.Contract.execute(
            snapshot(armies = listOf(holdArmy)),
            instruction(InstructionExecutionContract.InstructionAction.ROUT),
        )
        val routChange = applied(routResult).change
        assertEquals("溃散意图落 ROUT",
            InstructionExecutionContract.IntentGrade.ROUT, routChange.intent)
    }
}
