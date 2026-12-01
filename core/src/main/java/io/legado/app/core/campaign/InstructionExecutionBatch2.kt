package io.legado.app.core.campaign

/**
 * 战役沙盘 · 指令 → 执行后果 纯函数内核（W05 第二批，功能侧冻结项）。
 *
 * 边界口径同 [InstructionExecutionContract]：本契约只声明本批四动作所需的战场态势快照
 * [EngagementSnapshot]、指令 [Batch2Instruction]、封闭执行结果 [Batch2Result] 与判定纯函数
 * [Contract]；事件日志、动画、寻路与回合调度归上层与视觉侧，core 零 `android.*` /
 * `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔只读复用 W04 口径·冻结〕阶段 / 回合 / 军队表 / 已执行指令集合直接复用 W04 的
 * [InstructionExecutionContract.CampaignSnapshot]；士气档复用既有镜像
 * [DefendHoldContract.MoraleGrade]；意图档复用 W04 [InstructionExecutionContract.IntentGrade]。
 * W04 契约文件本单只读不改一字：本批动作枚举自成 [Batch2Action]，结果形状镜像 W04 的
 * Applied / Rejected / Unsupported 三态（W04 sealed 携带的是其自有 `ExecutionChange`，
 * 本批后果字段不同，故另立 [Batch2Change] 与 [Batch2Result]，不回写 W04 文件）。
 *
 * 〔批次口径·冻结〕本批收口 4 种动作：SIEGE_ENGINE（攻城器械）/ BREAKTHROUGH（突破）/
 * AMBUSH（伏击）/ RETREAT（撤退）。判定要点：
 *  - 攻城器械：器械数对城墙耐久——单架器械毁伤集中折算，器械为 0 或城墙耐久已为 0 属重复结算 / 无械可施；
 *  - 突破：局部兵力比 + 地形——须开阔地形且攻方对守方兵力比达门槛；
 *  - 伏击：未暴露 + 敌方进入伏击圈——两条件同时成立方可骤然发难；
 *  - 撤退：退路存在 + 士气未崩 + 追击方规模未占压倒优势——三条任一不满足即被截或溃散。
 * 其余 B15 动作留后续批次；未知 action 一律落 [Batch2Result.Unsupported]，不静默按成功兜底。
 *
 * 〔边界口径·冻结〕指令无法识别 → [Batch2Result.Unsupported]；快照缺目标 / 目标已出局 /
 * 阶段已终局 / 重复执行同指令 / 快照字段越界或缺失 → [Batch2Result.Rejected]，各带中文理由；
 * 不抛异常、不猜最近条目、不用默认值凑成成功态。
 */
interface InstructionExecutionBatch2Contract {

    /** 本批收口的指令动作封闭枚举；外部标签经 [Contract.parseAction] 解析。 */
    enum class Batch2Action {
        /** 攻城器械：回回炮 / 攻城槌临城，以器械毁伤比对城墙耐久。 */
        SIEGE_ENGINE,

        /** 突破：楔形阵凿穿当面守军，判局部兵力比与地形。 */
        BREAKTHROUGH,

        /** 伏击：伏兵骤然发难，前提是未暴露且敌入伏击圈。 */
        AMBUSH,

        /** 撤退：脱离接战，前提是退路尚存、士气未崩、追兵未压倒。 */
        RETREAT,
    }

    /**
     * 战场地形轻量镜像枚举：core 只取「是否利于正面突破」的归类，不移植活栈栅格高程 /
     * 河网（`TerrainAnalyzer`）的像素判读；B 段由上层把 `TerrainData` 归并到本枚举。
     */
    enum class TerrainGrade {
        /** 开阔平地：兵力可展开集中，是唯一利于正面突破的地形。 */
        OPEN,

        /** 要塞 / 坚壁：守方有工事依托，正面突破被工事抵消。 */
        FORTIFIED,

        /** 江河隔阻：阵形被水道割裂，无法形成集中突破。 */
        RIVER,

        /** 山地崎岖：兵力展开受限，突破通道被地形收窄。 */
        MOUNTAIN,
    }

    /**
     * 本批四动作专属战场态势：不可变纯数据。各字段按动作取用，未参与本动作裁决的字段留档
     * 不补默认值；null = 快照缺该字段，交对应动作落 [Batch2Result.Rejected]，不猜最近值。
     *
     * @param siegeMachines 可用攻城器械数（架）；SIEGE_ENGINE 取用，必须 ≥ 0
     * @param wallDurability 当面城墙剩余耐久（点）；SIEGE_ENGINE 取用，必须 ≥ 0
     * @param attackerStrength 局部攻方可战规模；BREAKTHROUGH 取用，必须 ≥ 0
     * @param defenderStrength 局部守方可战规模；BREAKTHROUGH 取用，必须 ≥ 0
     * @param terrain 当面地形归类；BREAKTHROUGH 取用
     * @param ambushExposed 伏兵是否已暴露；AMBUSH 取用，true = 敌已戒备
     * @param enemyInKillZone 敌方是否已进入伏击圈；AMBUSH 取用，false = 敌尚未入圈
     * @param retreatPathOpen 退路是否尚存可通行；RETREAT 取用，false = 退路被截断
     * @param pursuerStrength 追击方可战规模；RETREAT 取用，必须 ≥ 0
     */
    data class EngagementContext(
        val siegeMachines: Int?,
        val wallDurability: Int?,
        val attackerStrength: Double?,
        val defenderStrength: Double?,
        val terrain: TerrainGrade?,
        val ambushExposed: Boolean?,
        val enemyInKillZone: Boolean?,
        val retreatPathOpen: Boolean?,
        val pursuerStrength: Double?,
    )

    /**
     * 战役态势快照：W04 基础快照 + 本批专属上下文组合，不可变。
     *
     * @param base W04 战役快照：阶段 / 回合 / 军队表 / 已执行指令集合，只读复用不改
     * @param context 本批四动作专属战场态势；动作各自校验所需字段是否齐备
     */
    data class EngagementSnapshot(
        val base: InstructionExecutionContract.CampaignSnapshot,
        val context: EngagementContext,
    )

    /**
     * 待执行指令：不可变。字段口径同 W04 `Instruction`，仅动作类型换成本批枚举。
     *
     * @param id 指令唯一标识；重复执行闸门按此 id 比对，空白串不登记
     * @param rawLabel JSON 原始 action 标签（回源 / 告警用）
     * @param action 已解析动作；null = 未知标签，落 Unsupported
     * @param targetId 目标军队 id；空白 / 快照查无此军落 Rejected
     * @param reason 事件缘由（进变更描述，可直接展示）
     */
    data class Batch2Instruction(
        val id: String,
        val rawLabel: String,
        val action: Batch2Action?,
        val targetId: String?,
        val reason: String,
    )

    /**
     * 执行后军队后果回写记录：字段为指令生效后的终态，供上层回放进活栈。动作专属 aftermath
     * 字段按动作填写，未取用的留 null（不臆造数值）。
     *
     * @param targetId 目标军队标识（回源核对用）
     * @param targetName 目标军队可读名
     * @param action 本次生效的动作
     * @param strength 生效后可战规模
     * @param morale 生效后士气档
     * @param intent 生效后意图档；null = 该动作不改写意图
     * @param alive 生效后是否仍在作战序列
     * @param surrendered 生效后是否被俘
     * @param wallRemaining SIEGE_ENGINE 生效后城墙剩余耐久；其余动作 null
     * @param localRatio BREAKTHROUGH 生效时局部攻 / 守兵力比；其余动作 null
     * @param ambushSprung AMBUSH 生效标记（伏击骤然发动）；其余动作 null
     * @param pursuerRatio RETREAT 生效时追兵 / 撤退方规模比；其余动作 null
     * @param description 可读变更说明（中文短句，可直接进事件日志）
     */
    data class Batch2Change(
        val targetId: String,
        val targetName: String,
        val action: Batch2Action,
        val strength: Double,
        val morale: DefendHoldContract.MoraleGrade,
        val intent: InstructionExecutionContract.IntentGrade?,
        val alive: Boolean,
        val surrendered: Boolean,
        val wallRemaining: Int?,
        val localRatio: Double?,
        val ambushSprung: Boolean?,
        val pursuerRatio: Double?,
        val description: String,
    )

    /** 执行封闭结果：已生效 / 被拒绝 / 不支持，三态互斥，禁 null 兜底。 */
    sealed interface Batch2Result {

        /** 指令生效：[change] 记录终态与变更说明。 */
        data class Applied(val change: Batch2Change) : Batch2Result

        /**
         * 指令被拒绝：阶段冲突 / 目标缺失 / 已出局 / 重复执行 / 字段越界或缺失 / 条件不成立；
         * [reason] 写明拒绝原因，上层据此记日志，不把本态解释成「指令已生效」。
         */
        data class Rejected(val reason: String) : Batch2Result

        /** 指令动作不在本批注册表内：不猜最近动作、不按默认成功处理。 */
        data class Unsupported(val reason: String) : Batch2Result
    }

    /** 判定规则口径（纯函数，阈值常量单一来源，供单测逐例核对）。 */
    object Contract {

        /**
         * 单架攻城器械单次攻程可摧毁的城墙耐久点。
         *
         * 依据：活栈 `siegeEngine` 口径为重挫守军（`EventTrigger.kt:133`），core 不折兵力，
         * 改以「器械数 × 单架毁伤 ≥ 城墙耐久」的比对收口；系数集中此处，不在分支散落魔法数。
         */
        const val SIEGE_DAMAGE_PER_MACHINE: Int = 10

        /**
         * 正面突破所需局部兵力比门槛：攻方规模 / 守方规模 ≥ 本值方可凿穿。
         *
         * 依据：楔形阵中央突破须形成集中优势兵力；常规遭遇战战力比为 1.0 上下，突破取 2.0
         * 的优势门槛，与 `CombatResolver` 伏击加成系数口径错开，集中此处单一来源。
         */
        const val BREAKTHROUGH_RATIO: Double = 2.0

        /**
         * 撤退安全余量：追兵规模 / 撤退方规模超过本值即视为追兵压倒，撤退将被截。
         *
         * 依据：以少退多须留机动余量，1.5 为「尚可控」与「势不可挡」的分界；低于 1.0 属追兵
         * 落后，高于本值属被咬住溃退，阈值集中此处。
         */
        const val PURSUER_OVERWHELM_RATIO: Double = 1.5

        /** 利于正面突破的地形归类：仅开阔平地；其余地形一律抵消集中优势。 */
        private val BREAKTHROUGH_FAVORABLE_TERRAIN: Set<TerrainGrade> = setOf(TerrainGrade.OPEN)

        /**
         * 外部标签解析动作：接受 JSON camelCase 标签、枚举名、snake_case 别名与中文叫法；
         * 识别不出返回 null（交 [execute] 落 [Batch2Result.Unsupported] 分支），
         * 不抛异常、不猜最近条目。
         */
        fun parseAction(label: String?): Batch2Action? {
            val key = label?.trim()?.lowercase().orEmpty()
            if (key.isEmpty()) return null
            return Batch2Action.entries.firstOrNull { entry ->
                entry.name.equals(key, ignoreCase = true) ||
                    ACTION_ALIASES[entry].orEmpty().contains(key)
            }
        }

        /**
         * 纯函数执行：态势快照 + 指令 → 封闭结果。
         *
         * 校验顺序：动作识别 → 阶段闸门 → 指令标识重复闸门 → 目标匹配 → 目标存活闸门 →
         * 字段合法性 → 按动作校验专属条件并收口后果。任一前置边界命中即返回对应封闭态，
         * 不继续改下游字段。本函数纯：不读时钟、不读平台状态、不抛运行时异常。
         */
        fun execute(
            snapshot: EngagementSnapshot,
            instruction: Batch2Instruction,
        ): Batch2Result {
            val action = instruction.action ?: return Batch2Result.Unsupported(
                "未知 action「${instruction.rawLabel}」，本批内核不支持该指令",
            )

            if (snapshot.base.phase != InstructionExecutionContract.CampaignPhase.ONGOING) {
                return Batch2Result.Rejected(
                    "战役已终局（阶段 ${snapshot.base.phase}），指令「${instruction.reason}」不再生效",
                )
            }

            val instructionId = instruction.id.trim()
            if (instructionId.isEmpty()) {
                return Batch2Result.Rejected(
                    "指令标识为空，无法登记执行记录，重复执行闸门判定不成立",
                )
            }
            if (instructionId in snapshot.base.executedInstructionIds) {
                return Batch2Result.Rejected(
                    "指令「$instructionId」已执行过，不重复结算",
                )
            }

            val targetId = instruction.targetId?.trim().orEmpty()
            if (targetId.isEmpty()) {
                return Batch2Result.Rejected(
                    "指令「${instruction.reason}」目标缺失，未指定军队",
                )
            }
            val target = snapshot.base.armies.firstOrNull { it.id == targetId }
                ?: return Batch2Result.Rejected(
                    "目标军队「$targetId」不在当前快照中，指令未生效",
                )

            if (!target.alive) {
                return Batch2Result.Rejected(
                    "目标「${target.name}」已失去作战能力，指令 ${action.name} 不重复结算",
                )
            }
            if (target.strength < 0.0) {
                return Batch2Result.Rejected(
                    "目标「${target.name}」规模为负（${target.strength}），快照数据异常",
                )
            }
            if (snapshot.base.turn < 0) {
                return Batch2Result.Rejected(
                    "回合号为负（${snapshot.base.turn}），快照数据异常",
                )
            }

            return when (action) {
                Batch2Action.SIEGE_ENGINE -> applySiegeEngine(snapshot.context, target, instruction)
                Batch2Action.BREAKTHROUGH -> applyBreakthrough(snapshot.context, target, instruction)
                Batch2Action.AMBUSH -> applyAmbush(snapshot.context, target, instruction)
                Batch2Action.RETREAT -> applyRetreat(snapshot.context, target, instruction)
            }
        }

        /** SIEGE_ENGINE：器械数 × 单架毁伤比对城墙耐久；无械 / 墙已破 / 毁伤不足均拒绝。 */
        private fun applySiegeEngine(
            context: EngagementContext,
            target: InstructionExecutionContract.ArmySnapshot,
            instruction: Batch2Instruction,
        ): Batch2Result {
            val machines = context.siegeMachines
                ?: return Batch2Result.Rejected(
                    "快照缺攻城器械数，无法判定临城攻坚",
                )
            val durability = context.wallDurability
                ?: return Batch2Result.Rejected(
                    "快照缺城墙耐久，无法判定破城进度",
                )
            if (machines < 0 || durability < 0) {
                return Batch2Result.Rejected(
                    "器械数（$machines）或城墙耐久（$durability）为负，快照数据异常",
                )
            }
            if (machines == 0) {
                return Batch2Result.Rejected(
                    "无可用攻城器械，${target.name} 临城攻坚不成立",
                )
            }
            if (durability == 0) {
                return Batch2Result.Rejected(
                    "城墙耐久已为 0（城已破），无需再架器械攻城，指令重复结算",
                )
            }

            val totalDamage = machines * SIEGE_DAMAGE_PER_MACHINE
            if (totalDamage < durability) {
                return Batch2Result.Rejected(
                    "器械毁伤 $totalDamage 不足城墙耐久 $durability，未能破城",
                )
            }

            val wallRemaining = (durability - totalDamage).coerceAtLeast(0)
            val change = Batch2Change(
                targetId = target.id,
                targetName = target.name,
                action = Batch2Action.SIEGE_ENGINE,
                strength = target.strength,
                morale = DefendHoldContract.MoraleGrade.BROKEN,
                intent = InstructionExecutionContract.IntentGrade.SEIZE,
                alive = target.alive,
                surrendered = target.surrendered,
                wallRemaining = wallRemaining,
                localRatio = null,
                ambushSprung = null,
                pursuerRatio = null,
                description = "事件「${instruction.reason}」：${target.name} 以 $machines 架器械破城，城墙耐久余 $wallRemaining",
            )
            return Batch2Result.Applied(change)
        }

        /** BREAKTHROUGH：须开阔地形且局部攻 / 守比达门槛；地形不利或兵力不足均拒绝。 */
        private fun applyBreakthrough(
            context: EngagementContext,
            target: InstructionExecutionContract.ArmySnapshot,
            instruction: Batch2Instruction,
        ): Batch2Result {
            val attacker = context.attackerStrength
                ?: return Batch2Result.Rejected(
                    "快照缺攻方规模，无法判定局部兵力比",
                )
            val defender = context.defenderStrength
                ?: return Batch2Result.Rejected(
                    "快照缺守方规模，无法判定局部兵力比",
                )
            val terrain = context.terrain
                ?: return Batch2Result.Rejected(
                    "快照缺地形归类，无法判定突破通道",
                )
            if (attacker < 0.0 || defender < 0.0) {
                return Batch2Result.Rejected(
                    "攻方规模（$attacker）或守方规模（$defender）为负，快照数据异常",
                )
            }
            if (defender <= 0.0) {
                return Batch2Result.Rejected(
                    "当面守军已无可战之兵，突破指令属重复结算",
                )
            }
            if (terrain !in BREAKTHROUGH_FAVORABLE_TERRAIN) {
                return Batch2Result.Rejected(
                    "地形 $terrain 不利于正面展开，${target.name} 无法凿穿当面守军",
                )
            }

            val ratio = attacker / defender
            if (ratio < BREAKTHROUGH_RATIO) {
                return Batch2Result.Rejected(
                    "局部兵力比 ${"%.2f".format(ratio)} 未达突破门槛 $BREAKTHROUGH_RATIO，凿穿失败",
                )
            }

            val change = Batch2Change(
                targetId = target.id,
                targetName = target.name,
                action = Batch2Action.BREAKTHROUGH,
                strength = target.strength,
                morale = target.morale,
                intent = InstructionExecutionContract.IntentGrade.BREAKOUT,
                alive = target.alive,
                surrendered = target.surrendered,
                wallRemaining = null,
                localRatio = ratio,
                ambushSprung = null,
                pursuerRatio = null,
                description = "事件「${instruction.reason}」：${target.name} 借开阔地形凿穿当面守军，兵力比 ${"%.2f".format(ratio)}",
            )
            return Batch2Result.Applied(change)
        }

        /** AMBUSH：未暴露且敌入伏击圈方可发难；已暴露 / 敌未入圈均拒绝。 */
        private fun applyAmbush(
            context: EngagementContext,
            target: InstructionExecutionContract.ArmySnapshot,
            instruction: Batch2Instruction,
        ): Batch2Result {
            val exposed = context.ambushExposed
                ?: return Batch2Result.Rejected(
                    "快照缺伏兵暴露状态，无法判定伏击是否隐蔽",
                )
            val inKillZone = context.enemyInKillZone
                ?: return Batch2Result.Rejected(
                    "快照缺敌方入圈状态，无法判定伏击时机",
                )
            if (exposed) {
                return Batch2Result.Rejected(
                    "伏兵已暴露，敌方有戒备，${target.name} 的伏击不再奏效",
                )
            }
            if (!inKillZone) {
                return Batch2Result.Rejected(
                    "敌方尚未进入伏击圈，${target.name} 骤然发难会落空",
                )
            }

            val change = Batch2Change(
                targetId = target.id,
                targetName = target.name,
                action = Batch2Action.AMBUSH,
                strength = target.strength,
                morale = target.morale,
                intent = InstructionExecutionContract.IntentGrade.AMBUSH,
                alive = target.alive,
                surrendered = target.surrendered,
                wallRemaining = null,
                localRatio = null,
                ambushSprung = true,
                pursuerRatio = null,
                description = "事件「${instruction.reason}」：${target.name} 伏兵未露，敌入伏击圈，骤然发难",
            )
            return Batch2Result.Applied(change)
        }

        /** RETREAT：退路尚存 + 士气未崩 + 追兵未压倒；退路断 / 士气崩 / 追兵过甚均拒绝。 */
        private fun applyRetreat(
            context: EngagementContext,
            target: InstructionExecutionContract.ArmySnapshot,
            instruction: Batch2Instruction,
        ): Batch2Result {
            val pathOpen = context.retreatPathOpen
                ?: return Batch2Result.Rejected(
                    "快照缺退路通行状态，无法判定撤退路线",
                )
            val pursuer = context.pursuerStrength
                ?: return Batch2Result.Rejected(
                    "快照缺追兵规模，无法判定撤退是否会被截",
                )
            if (pursuer < 0.0) {
                return Batch2Result.Rejected(
                    "追兵规模（$pursuer）为负，快照数据异常",
                )
            }
            if (!pathOpen) {
                return Batch2Result.Rejected(
                    "退路已被截断，${target.name} 无路可退",
                )
            }
            if (target.morale == DefendHoldContract.MoraleGrade.BROKEN) {
                return Batch2Result.Rejected(
                    "${target.name} 士气已崩，无法成建制组织撤退",
                )
            }
            if (target.strength <= 0.0) {
                return Batch2Result.Rejected(
                    "${target.name} 已无可战之兵，撤退口径不成立",
                )
            }

            val pursuerRatio = pursuer / target.strength
            if (pursuerRatio > PURSUER_OVERWHELM_RATIO) {
                return Batch2Result.Rejected(
                    "追兵 / 己军比 ${"%.2f".format(pursuerRatio)} 超过安全余量 $PURSUER_OVERWHELM_RATIO，撤退将被咬住",
                )
            }

            val change = Batch2Change(
                targetId = target.id,
                targetName = target.name,
                action = Batch2Action.RETREAT,
                strength = target.strength,
                morale = target.morale,
                intent = InstructionExecutionContract.IntentGrade.RETREAT,
                alive = target.alive,
                surrendered = target.surrendered,
                wallRemaining = null,
                localRatio = null,
                ambushSprung = null,
                pursuerRatio = pursuerRatio,
                description = "事件「${instruction.reason}」：${target.name} 沿退路有序撤退，追兵 / 己军比 ${"%.2f".format(pursuerRatio)}",
            )
            return Batch2Result.Applied(change)
        }

        /** 指令别名表：中文 / 英文常见叫法集中登记，供标签解析回源核对。 */
        private val ACTION_ALIASES: Map<Batch2Action, List<String>> = mapOf(
            Batch2Action.SIEGE_ENGINE to listOf(
                "siegeengine", "siege_engine", "siege", "攻城器械", "攻城", "回回炮", "攻城槌",
            ),
            Batch2Action.BREAKTHROUGH to listOf(
                "breakthrough", "break_through", "breakout", "突破", "中央突破", "凿穿",
            ),
            Batch2Action.AMBUSH to listOf(
                "ambush", "伏击", "埋伏", "设伏", "伏兵",
            ),
            Batch2Action.RETREAT to listOf(
                "retreat", "retreat_", "撤退", "退兵", "撤军", "后撤",
            ),
        )
    }
}

/**
 * 指令执行纯函数顾问（归功能侧）：规则全部收口在
 * [InstructionExecutionBatch2Contract.Contract]，本对象只做门面转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕同 [DefendHoldContract]：实现体内一律用全限定嵌套类型，
 * 不裸写嵌套类型、不用 typealias 绕行。
 */
object InstructionExecutionBatch2Advisor : InstructionExecutionBatch2Contract {

    /** 执行门面：委托 [InstructionExecutionBatch2Contract.Contract.execute]，纯函数无附加状态。 */
    fun execute(
        snapshot: InstructionExecutionBatch2Contract.EngagementSnapshot,
        instruction: InstructionExecutionBatch2Contract.Batch2Instruction,
    ): InstructionExecutionBatch2Contract.Batch2Result =
        InstructionExecutionBatch2Contract.Contract.execute(snapshot, instruction)

    /** 标签解析门面：委托 [InstructionExecutionBatch2Contract.Contract.parseAction]。 */
    fun parseAction(label: String?): InstructionExecutionBatch2Contract.Batch2Action? =
        InstructionExecutionBatch2Contract.Contract.parseAction(label)
}
