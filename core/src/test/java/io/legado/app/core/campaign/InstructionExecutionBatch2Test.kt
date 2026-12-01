package io.legado.app.core.campaign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 指令执行契约第二批单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：本批 4 种动作（SIEGE_ENGINE / BREAKTHROUGH / AMBUSH / RETREAT）主路径终态互斥；
 * 条件不成立（无器械 / 城已破 / 地形不利 / 兵力比不足 / 已暴露 / 敌未入圈 / 退路断 /
 * 士气崩 / 追兵压倒）落 Rejected；缺字段、目标缺失、已出局、重复执行、终局阶段落对应封闭态；
 * 未知动作落 Unsupported，不按默认成功兜底。
 */
class InstructionExecutionBatch2Test {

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

    private fun context(
        siegeMachines: Int? = 5,
        wallDurability: Int? = 30,
        attackerStrength: Double? = 100.0,
        defenderStrength: Double? = 40.0,
        terrain: InstructionExecutionBatch2Contract.TerrainGrade =
            InstructionExecutionBatch2Contract.TerrainGrade.OPEN,
        ambushExposed: Boolean? = false,
        enemyInKillZone: Boolean? = true,
        retreatPathOpen: Boolean? = true,
        pursuerStrength: Double? = 30.0,
    ) = InstructionExecutionBatch2Contract.EngagementContext(
        siegeMachines = siegeMachines,
        wallDurability = wallDurability,
        attackerStrength = attackerStrength,
        defenderStrength = defenderStrength,
        terrain = terrain,
        ambushExposed = ambushExposed,
        enemyInKillZone = enemyInKillZone,
        retreatPathOpen = retreatPathOpen,
        pursuerStrength = pursuerStrength,
    )

    private fun snapshot(
        armies: List<InstructionExecutionContract.ArmySnapshot> = listOf(army()),
        ctx: InstructionExecutionBatch2Contract.EngagementContext = context(),
        phase: InstructionExecutionContract.CampaignPhase =
            InstructionExecutionContract.CampaignPhase.ONGOING,
        turn: Int = 3,
        executed: Set<String> = emptySet(),
    ) = InstructionExecutionBatch2Contract.EngagementSnapshot(
        base = InstructionExecutionContract.CampaignSnapshot(
            phase = phase,
            turn = turn,
            armies = armies,
            executedInstructionIds = executed,
        ),
        context = ctx,
    )

    private fun instruction(
        action: InstructionExecutionBatch2Contract.Batch2Action?,
        targetId: String? = "red1",
        id: String = "ev-b2-1",
        rawLabel: String = "siegeEngine",
        reason: String = "第二批测试事件",
    ) = InstructionExecutionBatch2Contract.Batch2Instruction(
        id = id,
        rawLabel = rawLabel,
        action = action,
        targetId = targetId,
        reason = reason,
    )

    private fun applied(result: InstructionExecutionBatch2Contract.Batch2Result) =
        result as InstructionExecutionBatch2Contract.Batch2Result.Applied

    // ── 主路径：本批 4 种动作各一条 ──────────────────────────────

    @Test
    fun `siege engine breaks wall when machines enough`() {
        // 主路径①攻城器械：5 架 × 单架毁伤 10 ≥ 耐久 30，破城；城墙剩余耐久钳到 0。
        val result = InstructionExecutionBatch2Contract.Contract.execute(
            snapshot(),
            instruction(
                InstructionExecutionBatch2Contract.Batch2Action.SIEGE_ENGINE,
                rawLabel = "siegeEngine",
            ),
        )
        assertTrue("攻城器械应生效",
            result is InstructionExecutionBatch2Contract.Batch2Result.Applied)
        val change = applied(result).change
        assertEquals("目标标识回源快照", "red1", change.targetId)
        assertEquals("破城后城墙耐久钳到 0", 0, change.wallRemaining)
        assertEquals("破城后守军士气击溃", DefendHoldContract.MoraleGrade.BROKEN, change.morale)
        assertEquals("破城后意图落 SEIZE",
            InstructionExecutionContract.IntentGrade.SEIZE, change.intent)
        assertEquals("攻城不改出局位", true, change.alive)
        assertNull("突破比与追兵比本动作不填写", change.localRatio)
        assertNull("追兵比本动作不填写", change.pursuerRatio)
        assertTrue("变更描述应点明破城", change.description.contains("破城"))
    }

    @Test
    fun `breakthrough succeeds on open ground with numeric edge`() {
        // 主路径②突破：开阔地形，攻 100 / 守 40 = 2.5 ≥ 门槛 2.0，凿穿当面守军。
        val result = InstructionExecutionBatch2Contract.Contract.execute(
            snapshot(),
            instruction(
                InstructionExecutionBatch2Contract.Batch2Action.BREAKTHROUGH,
                rawLabel = "breakthrough",
            ),
        )
        assertTrue("突破应生效",
            result is InstructionExecutionBatch2Contract.Batch2Result.Applied)
        val change = applied(result).change
        assertEquals("局部攻/守比", 2.5, change.localRatio!!, 1e-9)
        assertEquals("突破后意图落 BREAKOUT",
            InstructionExecutionContract.IntentGrade.BREAKOUT, change.intent)
        assertEquals("突破不改士气档（回源快照）",
            DefendHoldContract.MoraleGrade.STEADY, change.morale)
        assertNull("城墙耐久本动作不填写", change.wallRemaining)
        assertTrue("变更描述应点明凿穿", change.description.contains("凿穿"))
    }

    @Test
    fun `ambush springs when hidden and enemy in kill zone`() {
        // 主路径③伏击：伏兵未暴露 + 敌已入圈，骤然发难；兵力与存活位不动。
        val result = InstructionExecutionBatch2Contract.Contract.execute(
            snapshot(),
            instruction(
                InstructionExecutionBatch2Contract.Batch2Action.AMBUSH,
                rawLabel = "ambush",
            ),
        )
        assertTrue("伏击应生效",
            result is InstructionExecutionBatch2Contract.Batch2Result.Applied)
        val change = applied(result).change
        assertEquals("伏击发动标记", true, change.ambushSprung)
        assertEquals("伏击后意图落 AMBUSH",
            InstructionExecutionContract.IntentGrade.AMBUSH, change.intent)
        assertEquals("伏击不改规模", 80.0, change.strength, 1e-9)
        assertTrue("变更描述应点明伏击", change.description.contains("伏击"))
    }

    @Test
    fun `retreat proceeds with open route and contained pursuit`() {
        // 主路径④撤退：退路尚存、士气平稳、追兵 30 / 己军 80 = 0.375 ≤ 安全余量 1.5。
        val result = InstructionExecutionBatch2Contract.Contract.execute(
            snapshot(),
            instruction(
                InstructionExecutionBatch2Contract.Batch2Action.RETREAT,
                rawLabel = "retreat",
            ),
        )
        assertTrue("撤退应生效",
            result is InstructionExecutionBatch2Contract.Batch2Result.Applied)
        val change = applied(result).change
        assertEquals("追兵/己军比", 0.375, change.pursuerRatio!!, 1e-9)
        assertEquals("撤退后意图落 RETREAT",
            InstructionExecutionContract.IntentGrade.RETREAT, change.intent)
        assertEquals("撤退不改士气档（回源快照）",
            DefendHoldContract.MoraleGrade.STEADY, change.morale)
        assertTrue("变更描述应点明撤退", change.description.contains("撤退"))
    }

    // ── 边界：攻城器械 ──────────────────────────────────────────

    @Test
    fun `siege with zero machines rejected`() {
        // 边界：器械数为 0 → Rejected，不用默认器械数凑成攻坚。
        val result = InstructionExecutionBatch2Contract.Contract.execute(
            snapshot(ctx = context(siegeMachines = 0)),
            instruction(InstructionExecutionBatch2Contract.Batch2Action.SIEGE_ENGINE),
        )
        assertTrue("无器械应落 Rejected",
            result is InstructionExecutionBatch2Contract.Batch2Result.Rejected)
        val rejected = result as InstructionExecutionBatch2Contract.Batch2Result.Rejected
        assertTrue("理由应点明无器械", rejected.reason.contains("无可用攻城器械"))
    }

    @Test
    fun `siege against zero wall durability rejected as repeat`() {
        // 边界：城墙耐久为 0（城已破）→ Rejected，按重复结算口径，不再架器械攻城。
        val result = InstructionExecutionBatch2Contract.Contract.execute(
            snapshot(ctx = context(wallDurability = 0)),
            instruction(InstructionExecutionBatch2Contract.Batch2Action.SIEGE_ENGINE),
        )
        assertTrue("耐久为 0 应落 Rejected",
            result is InstructionExecutionBatch2Contract.Batch2Result.Rejected)
        val rejected = result as InstructionExecutionBatch2Contract.Batch2Result.Rejected
        assertTrue("理由应点明城已破", rejected.reason.contains("城已破"))
    }

    @Test
    fun `siege rejected when damage insufficient`() {
        // 边界：1 架器械毁伤 10 < 耐久 30，未能破城 → Rejected，不部分扣耐久凑成功。
        val result = InstructionExecutionBatch2Contract.Contract.execute(
            snapshot(ctx = context(siegeMachines = 1, wallDurability = 30)),
            instruction(InstructionExecutionBatch2Contract.Batch2Action.SIEGE_ENGINE),
        )
        assertTrue("毁伤不足应落 Rejected",
            result is InstructionExecutionBatch2Contract.Batch2Result.Rejected)
        val rejected = result as InstructionExecutionBatch2Contract.Batch2Result.Rejected
        assertTrue("理由应点明毁伤不足", rejected.reason.contains("毁伤"))
    }

    // ── 边界：突破 ──────────────────────────────────────────────

    @Test
    fun `breakthrough rejected on fortified terrain`() {
        // 边界：要塞地形抵消集中优势 → Rejected，不因兵力比达标而放行。
        val result = InstructionExecutionBatch2Contract.Contract.execute(
            snapshot(
                ctx = context(
                    terrain = InstructionExecutionBatch2Contract.TerrainGrade.FORTIFIED,
                ),
            ),
            instruction(InstructionExecutionBatch2Contract.Batch2Action.BREAKTHROUGH),
        )
        assertTrue("地形不利应落 Rejected",
            result is InstructionExecutionBatch2Contract.Batch2Result.Rejected)
        val rejected = result as InstructionExecutionBatch2Contract.Batch2Result.Rejected
        assertTrue("理由应点明地形", rejected.reason.contains("地形"))
    }

    @Test
    fun `breakthrough rejected when ratio below threshold`() {
        // 边界：攻 50 / 守 40 = 1.25 < 门槛 2.0 → Rejected，凿穿失败。
        val result = InstructionExecutionBatch2Contract.Contract.execute(
            snapshot(ctx = context(attackerStrength = 50.0, defenderStrength = 40.0)),
            instruction(InstructionExecutionBatch2Contract.Batch2Action.BREAKTHROUGH),
        )
        assertTrue("兵力比不足应落 Rejected",
            result is InstructionExecutionBatch2Contract.Batch2Result.Rejected)
        val rejected = result as InstructionExecutionBatch2Contract.Batch2Result.Rejected
        assertTrue("理由应点明兵力比", rejected.reason.contains("兵力比"))
    }

    // ── 边界：伏击 ──────────────────────────────────────────────

    @Test
    fun `ambush rejected when already exposed`() {
        // 边界：伏兵已暴露 → Rejected，敌有戒备，伏击不再奏效。
        val result = InstructionExecutionBatch2Contract.Contract.execute(
            snapshot(ctx = context(ambushExposed = true)),
            instruction(InstructionExecutionBatch2Contract.Batch2Action.AMBUSH),
        )
        assertTrue("已暴露应落 Rejected",
            result is InstructionExecutionBatch2Contract.Batch2Result.Rejected)
        val rejected = result as InstructionExecutionBatch2Contract.Batch2Result.Rejected
        assertTrue("理由应点明暴露", rejected.reason.contains("暴露"))
    }

    @Test
    fun `ambush rejected when enemy not in kill zone`() {
        // 边界：敌尚未入圈 → Rejected，骤然发难会落空。
        val result = InstructionExecutionBatch2Contract.Contract.execute(
            snapshot(ctx = context(enemyInKillZone = false)),
            instruction(InstructionExecutionBatch2Contract.Batch2Action.AMBUSH),
        )
        assertTrue("敌未入圈应落 Rejected",
            result is InstructionExecutionBatch2Contract.Batch2Result.Rejected)
        val rejected = result as InstructionExecutionBatch2Contract.Batch2Result.Rejected
        assertTrue("理由应点明伏击圈", rejected.reason.contains("伏击圈"))
    }

    // ── 边界：撤退 ──────────────────────────────────────────────

    @Test
    fun `retreat rejected when route cut off`() {
        // 边界：退路被截断 → Rejected，无路可退。
        val result = InstructionExecutionBatch2Contract.Contract.execute(
            snapshot(ctx = context(retreatPathOpen = false)),
            instruction(InstructionExecutionBatch2Contract.Batch2Action.RETREAT),
        )
        assertTrue("退路被断应落 Rejected",
            result is InstructionExecutionBatch2Contract.Batch2Result.Rejected)
        val rejected = result as InstructionExecutionBatch2Contract.Batch2Result.Rejected
        assertTrue("理由应点明退路", rejected.reason.contains("退路"))
    }

    @Test
    fun `retreat rejected when morale broken`() {
        // 边界：士气已崩（BROKEN）→ Rejected，无法成建制组织撤退。
        val result = InstructionExecutionBatch2Contract.Contract.execute(
            snapshot(
                armies = listOf(army(morale = DefendHoldContract.MoraleGrade.BROKEN)),
            ),
            instruction(InstructionExecutionBatch2Contract.Batch2Action.RETREAT),
        )
        assertTrue("士气已崩应落 Rejected",
            result is InstructionExecutionBatch2Contract.Batch2Result.Rejected)
        val rejected = result as InstructionExecutionBatch2Contract.Batch2Result.Rejected
        assertTrue("理由应点明士气", rejected.reason.contains("士气"))
    }

    @Test
    fun `retreat rejected when pursuer overwhelming`() {
        // 边界：追兵 200 / 己军 80 = 2.5 > 安全余量 1.5 → Rejected，撤退将被咬住。
        val result = InstructionExecutionBatch2Contract.Contract.execute(
            snapshot(ctx = context(pursuerStrength = 200.0)),
            instruction(InstructionExecutionBatch2Contract.Batch2Action.RETREAT),
        )
        assertTrue("追兵压倒应落 Rejected",
            result is InstructionExecutionBatch2Contract.Batch2Result.Rejected)
        val rejected = result as InstructionExecutionBatch2Contract.Batch2Result.Rejected
        assertTrue("理由应点明追兵", rejected.reason.contains("追兵"))
    }

    // ── 边界：快照缺字段 / 重复 / 未知 / 终局 ─────────────────────

    @Test
    fun `missing context field rejected without default`() {
        // 边界：快照缺攻城器械数 → Rejected，不补默认器械数凑成攻坚。
        val result = InstructionExecutionBatch2Contract.Contract.execute(
            snapshot(ctx = context(siegeMachines = null)),
            instruction(InstructionExecutionBatch2Contract.Batch2Action.SIEGE_ENGINE),
        )
        assertTrue("缺字段应落 Rejected",
            result is InstructionExecutionBatch2Contract.Batch2Result.Rejected)
        val rejected = result as InstructionExecutionBatch2Contract.Batch2Result.Rejected
        assertTrue("理由应点明缺字段", rejected.reason.contains("缺"))
    }

    @Test
    fun `repeated instruction id rejected`() {
        // 边界：同一指令 id 已在已执行集合中 → Rejected，不重复产生变更。
        val result = InstructionExecutionBatch2Contract.Contract.execute(
            snapshot(executed = setOf("ev-b2-1")),
            instruction(InstructionExecutionBatch2Contract.Batch2Action.AMBUSH),
        )
        assertTrue("重复执行应落 Rejected",
            result is InstructionExecutionBatch2Contract.Batch2Result.Rejected)
        val rejected = result as InstructionExecutionBatch2Contract.Batch2Result.Rejected
        assertTrue("理由应点明已执行过", rejected.reason.contains("已执行过"))
    }

    @Test
    fun `unknown action label yields unsupported`() {
        // 边界：未知 action 解析不出 → Unsupported，不猜最近动作、不按成功兜底。
        val parsed = InstructionExecutionBatch2Contract.Contract.parseAction("fireAttack")
        assertEquals("未知标签应解析不出", null, parsed)
        val result = InstructionExecutionBatch2Contract.Contract.execute(
            snapshot(),
            instruction(action = null, rawLabel = "fireAttack"),
        )
        assertTrue("未知动作应落 Unsupported",
            result is InstructionExecutionBatch2Contract.Batch2Result.Unsupported)
        val unsupported = result as InstructionExecutionBatch2Contract.Batch2Result.Unsupported
        assertTrue("理由应点明未知 action", unsupported.reason.contains("未知 action"))
    }

    @Test
    fun `finished phase rejects any instruction`() {
        // 边界：战役已终局阶段，指令与当前阶段冲突 → Rejected，不再改下游字段。
        val result = InstructionExecutionBatch2Contract.Contract.execute(
            snapshot(phase = InstructionExecutionContract.CampaignPhase.FINISHED),
            instruction(InstructionExecutionBatch2Contract.Batch2Action.RETREAT),
        )
        assertTrue("终局阶段应落 Rejected",
            result is InstructionExecutionBatch2Contract.Batch2Result.Rejected)
        val rejected = result as InstructionExecutionBatch2Contract.Batch2Result.Rejected
        assertTrue("理由应点明终局", rejected.reason.contains("终局"))
    }

    @Test
    fun `target army absent from snapshot rejected`() {
        // 边界：目标 id 查无此军 → Rejected，不补默认军队。
        val result = InstructionExecutionBatch2Contract.Contract.execute(
            snapshot(),
            instruction(
                InstructionExecutionBatch2Contract.Batch2Action.BREAKTHROUGH,
                targetId = "ghost",
            ),
        )
        assertTrue("查无此军应落 Rejected",
            result is InstructionExecutionBatch2Contract.Batch2Result.Rejected)
        val rejected = result as InstructionExecutionBatch2Contract.Batch2Result.Rejected
        assertTrue("理由应点明目标缺失", rejected.reason.contains("不在当前快照"))
    }

    @Test
    fun `action aliases parse known labels and reject unknown`() {
        // 标签解析：camelCase / 英文 / 中文别名命中本批四动作；陌生标签与空标签返回 null。
        assertEquals("siegeEngine 驼峰标签命中",
            InstructionExecutionBatch2Contract.Batch2Action.SIEGE_ENGINE,
            InstructionExecutionBatch2Contract.Contract.parseAction("siegeEngine"))
        assertEquals("breakthrough 标签命中",
            InstructionExecutionBatch2Contract.Batch2Action.BREAKTHROUGH,
            InstructionExecutionBatch2Contract.Contract.parseAction("breakthrough"))
        assertEquals("中文别名「伏击」命中",
            InstructionExecutionBatch2Contract.Batch2Action.AMBUSH,
            InstructionExecutionBatch2Contract.Contract.parseAction("伏击"))
        assertEquals("中文别名「撤退」命中",
            InstructionExecutionBatch2Contract.Batch2Action.RETREAT,
            InstructionExecutionBatch2Contract.Contract.parseAction("撤退"))
        assertEquals("陌生标签解析不出", null,
            InstructionExecutionBatch2Contract.Contract.parseAction("navalRout"))
        assertEquals("空标签解析不出", null,
            InstructionExecutionBatch2Contract.Contract.parseAction(null))
    }

    @Test
    fun `negative target strength rejected as data anomaly`() {
        // 边界：快照规模为负属数据异常 → Rejected，不用 0 或默认规模兜底。
        val result = InstructionExecutionBatch2Contract.Contract.execute(
            snapshot(armies = listOf(army(strength = -5.0))),
            instruction(InstructionExecutionBatch2Contract.Batch2Action.AMBUSH),
        )
        assertTrue("负规模应落 Rejected",
            result is InstructionExecutionBatch2Contract.Batch2Result.Rejected)
        val rejected = result as InstructionExecutionBatch2Contract.Batch2Result.Rejected
        assertTrue("理由应点明数据异常", rejected.reason.contains("数据异常"))
    }

    @Test
    fun `siege change keeps surrender flag untouched`() {
        // 口径区分：攻城破城不改被俘标记；目标既有被俘位原样回写，不与全歼 / 殉国串账。
        val result = InstructionExecutionBatch2Contract.Contract.execute(
            snapshot(armies = listOf(army(surrendered = true))),
            instruction(InstructionExecutionBatch2Contract.Batch2Action.SIEGE_ENGINE),
        )
        val change = applied(result).change
        assertTrue("既有被俘标记原样保留", change.surrendered)
        assertTrue("破城不强制出局", change.alive)
    }
}
