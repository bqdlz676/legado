package io.legado.app.core.campaign

/**
 * 战役沙盘 · 指令 → 执行后果 纯函数内核（W04 第一批，功能侧冻结项）。
 *
 * 边界口径同 [DefendHoldContract]：本契约只声明不可变战役快照 [CampaignSnapshot]、指令
 * [Instruction]、封闭执行结果 [ExecutionResult] 与判定纯函数 [Contract]；事件日志、动画、
 * 寻路与回合调度归上层与视觉侧，core 零 `android.*` / `io.legado.app.ui.*` import
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔背景〕活栈 `CampaignController.applyEvent`
 * （`app/.../crossing/engine/CampaignController.kt:359`）以可变 Corps 就地改字段；本内核把
 * 「指令作用于一支军队」的后果抽成纯函数：输入不可变快照 + 一条指令，输出 sealed 执行结果，
 * 不做 IO、不持可变状态、不依赖 app 包。B 段接战役引擎时由上层把快照字段映射到活栈 Corps、
 * 把 [ExecutionResult.Applied] 的终态回放进活栈；core 不移植活栈的 mutable 结构。
 *
 * 〔批次口径·冻结〕本批只收口 4 种动作：ROUT（溃散）/ CAPTURE（被俘）/ ANNIHILATE（全歼）/
 * DEFEND_FALL（据点失守殉国）。其余 B15 动作留 W05 与后续批次；未知 action 一律落
 * [ExecutionResult.Unsupported]，不静默按成功兜底。
 *
 * 〔自建镜像说明〕活栈 `Morale` / `Intent` 枚举位于 ui 包，core 纯度闸禁止反向依赖；士气档
 * 只读复用既有镜像 [DefendHoldContract.MoraleGrade]（同包既有契约，未改一字），意图档内建
 * 同序镜像 [IntentGrade]，条目顺序与 `app/.../crossing/model/Enums.kt` 的 Intent 一一对应，
 * B 段由上层做枚举映射，core 不移植活栈的意图裁决方法。
 *
 * 〔边界口径·冻结〕指令无法识别 → [ExecutionResult.Unsupported]；快照缺目标 / 目标已出局 /
 * 阶段已终局 / 重复执行同指令 / 快照字段越界 → [ExecutionResult.Rejected]，各带中文理由；
 * 不抛异常、不猜最近条目、不用默认值凑成成功态。
 */
interface InstructionExecutionContract {

    /** 战役阶段镜像：终局后不再接纳任何指令变更（对齐活栈 `status != ONGOING` 早返回口径）。 */
    enum class CampaignPhase {
        /** 进行中：指令可正常结算。 */
        ONGOING,

        /** 已终局：胜负已定，所有指令落 Rejected。 */
        FINISHED,
    }

    /**
     * 意图档镜像：顺序与 app Intent 一致；core 只记录指令生效后的意图落位，不移植
     * `IntentResolver` 的规则裁决——下回合意图是否被规则改写归上层裁决链。
     */
    enum class IntentGrade {
        FIGHT,
        ROUT,
        BREAKOUT,
        AMBUSH,
        RETREAT,
        SUPPORT,
        ADVANCE,
        FLANK,
        SEIZE,
        RAPID,
        CONTINUE,
        HOLD,
    }

    /** 本批收口的指令动作封闭枚举；外部标签经 [Contract.parseAction] 解析。 */
    enum class InstructionAction {
        /** 溃散：士气触溃散下限，意图转溃逃（混合型，不出局）。 */
        ROUT,

        /** 被俘：标记投降并解散出局；士气档保持快照原值（不另判崩溃）。 */
        CAPTURE,

        /** 全歼：解散出局、兵力归零、士气崩溃；非投降，被俘标记保持原值。 */
        ANNIHILATE,

        /** 据点失守：守军殉国解散出局、兵力归零、士气崩溃；明确非投降。 */
        DEFEND_FALL,
    }

    /**
     * 军队快照：不可变纯数据；执行函数只持引用读取，变更终态落在 [ExecutionChange]。
     *
     * @param id 军队标识；快照内按 id 匹配指令目标，空白串不进匹配
     * @param name 军队可读名（仅用于变更描述回源，不参与裁决）
     * @param sideId 阵营标识；本批动作不按阵营过滤，留档供上层归属标注
     * @param strength 当前可战规模（人 / 队计）；必须 ≥ 0，0 即无可战之兵
     * @param morale 当前士气档；复用既有镜像 [DefendHoldContract.MoraleGrade]
     * @param intent 当前意图档；null = 快照缺意图位，本批动作不补默认意图
     * @param alive 是否仍在作战序列；false = 已出局 / 解散，不再重复结算
     * @param surrendered 是否被俘；true 为投降口径，与全歼 / 殉国互斥
     */
    data class ArmySnapshot(
        val id: String,
        val name: String,
        val sideId: String,
        val strength: Double,
        val morale: DefendHoldContract.MoraleGrade,
        val intent: IntentGrade?,
        val alive: Boolean,
        val surrendered: Boolean,
    )

    /**
     * 战役快照：不可变。
     *
     * @param phase 当前阶段；[CampaignPhase.FINISHED] 时所有指令落 Rejected
     * @param turn 当前回合号；必须 ≥ 0，仅回源留档，不参与本批后果裁决
     * @param armies 场上军队快照表；目标查无此军即 Rejected
     * @param executedInstructionIds 已执行指令标识集合；同 id 重复执行落 Rejected
     */
    data class CampaignSnapshot(
        val phase: CampaignPhase,
        val turn: Int,
        val armies: List<ArmySnapshot>,
        val executedInstructionIds: Set<String>,
    )

    /**
     * 待执行指令：不可变。
     *
     * @param id 指令唯一标识；重复执行闸门按此 id 比对，空白串不登记
     * @param rawLabel JSON 原始 action 标签（回源 / 告警用）
     * @param action 已解析动作；null = 未知标签，落 Unsupported
     * @param targetId 目标军队 id；空白 / 快照查无此军落 Rejected
     * @param reason 事件缘由（进变更描述，可直接展示）
     */
    data class Instruction(
        val id: String,
        val rawLabel: String,
        val action: InstructionAction?,
        val targetId: String?,
        val reason: String,
    )

    /**
     * 执行后军队后果回写记录：字段为指令生效后的终态，供上层回放进活栈。
     *
     * @param targetId 目标军队标识（回源核对用）
     * @param targetName 目标军队可读名
     * @param action 本次生效的动作
     * @param strength 生效后可战规模
     * @param morale 生效后士气档
     * @param intent 生效后意图档；null = 该动作不改写意图
     * @param alive 生效后是否仍在作战序列
     * @param surrendered 生效后是否被俘
     * @param description 可读变更说明（中文短句，可直接进事件日志）
     */
    data class ExecutionChange(
        val targetId: String,
        val targetName: String,
        val action: InstructionAction,
        val strength: Double,
        val morale: DefendHoldContract.MoraleGrade,
        val intent: IntentGrade?,
        val alive: Boolean,
        val surrendered: Boolean,
        val description: String,
    )

    /** 执行封闭结果：已生效 / 被拒绝 / 不支持，三态互斥，禁 null 兜底。 */
    sealed interface ExecutionResult {

        /** 指令生效：[change] 记录终态与变更描述。 */
        data class Applied(val change: ExecutionChange) : ExecutionResult

        /**
         * 指令被拒绝：阶段冲突 / 目标缺失 / 已出局 / 重复执行 / 字段越界；
         * [reason] 写明拒绝原因，上层据此记日志，不把本态解释成「指令已生效」。
         */
        data class Rejected(val reason: String) : ExecutionResult

        /** 指令动作不在本批注册表内：不猜最近动作、不按默认成功处理。 */
        data class Unsupported(val reason: String) : ExecutionResult
    }

    /** 判定规则口径（纯函数，阈值常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 出局口径：被俘 / 全歼 / 殉国的军队规模一律钳到 0，不保留残留规模。 */
        const val OUT_OF_ACTION_STRENGTH: Double = 0.0

        /**
         * 外部标签解析动作：接受 JSON camelCase 标签、枚举名、snake_case 别名与中文叫法；
         * 识别不出返回 null（交 [execute] 落 [ExecutionResult.Unsupported] 分支），
         * 不抛异常、不猜最近条目。
         */
        fun parseAction(label: String?): InstructionAction? {
            val key = label?.trim()?.lowercase().orEmpty()
            if (key.isEmpty()) return null
            return InstructionAction.entries.firstOrNull { entry ->
                entry.name.equals(key, ignoreCase = true) ||
                    ACTION_ALIASES[entry].orEmpty().contains(key)
            }
        }

        /**
         * 纯函数执行：快照 + 指令 → 封闭结果。
         *
         * 校验顺序：动作识别 → 阶段闸门 → 指令标识重复闸门 → 目标匹配 → 目标存活闸门 →
         * 字段合法性 → 按动作收口后果。任一前置边界命中即返回对应封闭态，不继续改下游字段。
         * 本函数纯：不读时钟、不读平台状态、不抛运行时异常。
         */
        fun execute(
            snapshot: CampaignSnapshot,
            instruction: Instruction,
        ): ExecutionResult {
            val action = instruction.action ?: return ExecutionResult.Unsupported(
                "未知 action「${instruction.rawLabel}」，本批内核不支持该指令",
            )

            if (snapshot.phase != CampaignPhase.ONGOING) {
                return ExecutionResult.Rejected(
                    "战役已终局（阶段 ${snapshot.phase}），指令「${instruction.reason}」不再生效",
                )
            }

            val instructionId = instruction.id.trim()
            if (instructionId.isEmpty()) {
                return ExecutionResult.Rejected(
                    "指令标识为空，无法登记执行记录，重复执行闸门判定不成立",
                )
            }
            if (instructionId in snapshot.executedInstructionIds) {
                return ExecutionResult.Rejected(
                    "指令「$instructionId」已执行过，不重复结算",
                )
            }

            val targetId = instruction.targetId?.trim().orEmpty()
            if (targetId.isEmpty()) {
                return ExecutionResult.Rejected(
                    "指令「${instruction.reason}」目标缺失，未指定军队",
                )
            }
            val target = snapshot.armies.firstOrNull { it.id == targetId }
                ?: return ExecutionResult.Rejected(
                    "目标军队「$targetId」不在当前快照中，指令未生效",
                )

            if (!target.alive) {
                return ExecutionResult.Rejected(
                    "目标「${target.name}」已失去作战能力，指令 ${action.name} 不重复结算",
                )
            }
            if (target.strength < 0.0) {
                return ExecutionResult.Rejected(
                    "目标「${target.name}」规模为负（${target.strength}），快照数据异常",
                )
            }
            if (snapshot.turn < 0) {
                return ExecutionResult.Rejected(
                    "回合号为负（${snapshot.turn}），快照数据异常",
                )
            }

            return when (action) {
                InstructionAction.ROUT -> applyRout(target, instruction)
                InstructionAction.CAPTURE -> applyCapture(target, instruction)
                InstructionAction.ANNIHILATE -> applyAnnihilate(target, instruction)
                InstructionAction.DEFEND_FALL -> applyDefendFall(target, instruction)
            }
        }

        /** ROUT：士气触溃散下限、意图转溃逃；兵力与存活位不动（混合型，不出局）。 */
        private fun applyRout(
            target: ArmySnapshot,
            instruction: Instruction,
        ): ExecutionResult {
            val change = ExecutionChange(
                targetId = target.id,
                targetName = target.name,
                action = InstructionAction.ROUT,
                strength = target.strength,
                morale = DefendHoldContract.MoraleGrade.BROKEN,
                intent = IntentGrade.ROUT,
                alive = target.alive,
                surrendered = target.surrendered,
                description = "事件「${instruction.reason}」：${target.name} 溃散，转入溃逃",
            )
            return ExecutionResult.Applied(change)
        }

        /** CAPTURE：标记被俘并解散出局；士气档与意图保持快照原值，不另判崩溃。 */
        private fun applyCapture(
            target: ArmySnapshot,
            instruction: Instruction,
        ): ExecutionResult {
            val change = ExecutionChange(
                targetId = target.id,
                targetName = target.name,
                action = InstructionAction.CAPTURE,
                strength = OUT_OF_ACTION_STRENGTH,
                morale = target.morale,
                intent = target.intent,
                alive = false,
                surrendered = true,
                description = "事件「${instruction.reason}」：${target.name} 被俘",
            )
            return ExecutionResult.Applied(change)
        }

        /** ANNIHILATE：全歼出局、兵力归零、士气崩溃；非投降，被俘标记保持原值。 */
        private fun applyAnnihilate(
            target: ArmySnapshot,
            instruction: Instruction,
        ): ExecutionResult {
            val change = ExecutionChange(
                targetId = target.id,
                targetName = target.name,
                action = InstructionAction.ANNIHILATE,
                strength = OUT_OF_ACTION_STRENGTH,
                morale = DefendHoldContract.MoraleGrade.BROKEN,
                intent = target.intent,
                alive = false,
                surrendered = target.surrendered,
                description = "事件「${instruction.reason}」：${target.name} 全军覆没",
            )
            return ExecutionResult.Applied(change)
        }

        /** DEFEND_FALL：据点失守殉国出局；明确非投降，被俘标记强制置 false。 */
        private fun applyDefendFall(
            target: ArmySnapshot,
            instruction: Instruction,
        ): ExecutionResult {
            val change = ExecutionChange(
                targetId = target.id,
                targetName = target.name,
                action = InstructionAction.DEFEND_FALL,
                strength = OUT_OF_ACTION_STRENGTH,
                morale = DefendHoldContract.MoraleGrade.BROKEN,
                intent = target.intent,
                alive = false,
                surrendered = false,
                description = "事件「${instruction.reason}」：${target.name} 据点失守，守军殉国",
            )
            return ExecutionResult.Applied(change)
        }

        /** 指令别名表：中文 / 英文常见叫法集中登记，供标签解析回源核对。 */
        private val ACTION_ALIASES: Map<InstructionAction, List<String>> = mapOf(
            InstructionAction.ROUT to listOf(
                "rout", "flee", "溃逃", "溃散", "溃退",
            ),
            InstructionAction.CAPTURE to listOf(
                "capture", "被俘", "俘获", "俘虏",
            ),
            InstructionAction.ANNIHILATE to listOf(
                "annihilate", "全歼", "覆没", "全军覆没",
            ),
            InstructionAction.DEFEND_FALL to listOf(
                "defendfall", "defend_fall", "据点失守", "殉国", "城破",
            ),
        )
    }
}

/**
 * 指令执行纯函数顾问（归功能侧）：规则全部收口在 [InstructionExecutionContract.Contract]，
 * 本对象只做门面转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕同 [DefendHoldContract]：实现体内一律用全限定嵌套类型，
 * 不裸写嵌套类型、不用 typealias 绕行。
 */
object InstructionExecutionAdvisor : InstructionExecutionContract {

    /** 执行门面：委托 [InstructionExecutionContract.Contract.execute]，纯函数无附加状态。 */
    fun execute(
        snapshot: InstructionExecutionContract.CampaignSnapshot,
        instruction: InstructionExecutionContract.Instruction,
    ): InstructionExecutionContract.ExecutionResult =
        InstructionExecutionContract.Contract.execute(snapshot, instruction)

    /** 标签解析门面：委托 [InstructionExecutionContract.Contract.parseAction]。 */
    fun parseAction(label: String?): InstructionExecutionContract.InstructionAction? =
        InstructionExecutionContract.Contract.parseAction(label)
}
