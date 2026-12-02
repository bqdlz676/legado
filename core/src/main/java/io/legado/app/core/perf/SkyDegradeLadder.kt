package io.legado.app.core.perf

/**
 * 星空「帧预算降级阶梯与恢复迟滞」纯 JVM 内核件（core 纯判定，零平台依赖）。
 *
 * 归属理由：星空整体降级（连续 3 帧超预算 → 关流星 → 关尘粒 → 降 magLimit 到 9 →
 * 关银河）此前只在异象演出编排里被局部裁过一次（`core/anomaly/AnomalyDirector.kt`
 * 私有 `applyDowngrade`，随一条演出时间轴一次性裁层，无连续帧计数、无恢复迟滞、无
 * 全局档位状态）；本件把星空域的降级阶梯提成独立单一事实源：吃入最近帧耗时序列、
 * 帧预算、低端机标记与当前档位，只出「新档位 + 三层开关 + 生效 magLimit + 触发原因
 * + 恢复剩余帧数 + 是否最严档 + 是否迟滞窗口」，不绘制、不读时钟 / 网络 / 文件、
 * 不绑界面框架与图形栈；平台包与视觉包一律不引入（纯度闸 check-core-purity.py 判红）。
 *
 * 〔规格口径〕
 * - 降档触发：连续 [DEGRADE_STREAK] 帧 > 帧预算才降一档，单帧毛刺不动档位
 *   （切片-26 §六 第 4 条，规格:300）；降档次序固定：先关流星、再关尘粒、再降
 *   magLimit 到 9、最后关银河；全程不改布局与选中态——本件不输出任何布局或选中
 *   字段（切片-26 §六 第 4 条「不改布局与选中态」）。
 * - 低端机交叉规则：`skyBlend` 仍连续，magLimit 封顶 [MAG_BRIGHT_ENTITY] 6.5，
 *   银河 / 尘粒 / 流星关闭（切片-26 §四 第 5 条，规格:212）；与阶梯档位取更严者。
 * - 恢复迟滞：降级中须连续 [RECOVER_STREAK] 帧健康（耗时 ≤ 预算 ×
 *   [RECOVER_BUDGET_RATIO]）才回升一档；临界带（介于健康线与预算之间）两计数保持，
 *   防阈值线附近逐帧振荡。恢复帧数与阈值规格未给，属兜底取值，理由见常量注释。
 * - magLimit 闭区间 [MAG_BRIGHT_ENTITY, MAG_DEPTH_LIMIT]：不得深于深度上限，
 *   不得浅于实体星下限；低端机封顶 6.5 与阶梯值取更严（更小）者。
 *
 * 边界口径（禁 null 兜底、禁裸抛）：预算非正 / 非有限、当前档位越界、当前 magLimit
 * 非有限、帧序列过滤后为空，各自落 sealed 结论分支；非法帧时长（0 / 负 / 非有限 /
 * 超过 [MAX_FRAME_MS]）先过滤留痕，不污染连续计数。同输入两次判定逐序一致。
 */
object SkyDegradeLadder {

    // ── 规格锚定常量（值与出处见报告阶梯表；兜底值在同处说明理由） ──

    /** 兜底帧预算（毫秒）：调用方未显式传入时的参照值（切片-26 §六 第 4 条，规格:300）。 */
    const val FRAME_BUDGET_MS: Double = 16.0

    /** 降档触发连续帧数：连续 3 帧超预算才降一档（切片-26 §六 第 4 条，规格:300）。 */
    const val DEGRADE_STREAK: Int = 3

    /**
     * 恢复迟滞连续帧数（兜底）：规格未给回升所需帧数；取与降级阈值同长 3 帧，
     * 对称迟滞——回升与降档一样不被单帧抖动触发。为什么不取 1：临界帧偶发健康就
     * 回升，会在阈值线附近逐帧振荡；为什么不取更长：过长会让负载恢复后观感迟迟回不来。
     */
    const val RECOVER_STREAK: Int = 3

    /**
     * 健康帧预算占比（兜底）：帧耗时 ≤ 预算 × 此比例才计入恢复计数。规格未给恢复
     * 阈值；取 0.5（预算一半）作为「留有明确余量」的健康线，介于健康线与预算之间的
     * 帧为中性带，既不推进恢复计数也不重置迟滞窗口。
     */
    const val RECOVER_BUDGET_RATIO: Double = 0.5

    /** 单帧耗时异常上限（毫秒，兜底）：超过此值视为异常采样，过滤留痕，不进连续计数。 */
    const val MAX_FRAME_MS: Double = 1_000.0

    /** 星等深度上限 11.5（切片-26 §2.2 第 5 条，规格:349，写死不许改）。 */
    const val MAG_DEPTH_LIMIT: Double = 11.5

    /** 实体星与密度层分界 6.5（切片-26 §2.2 第 6 条，规格:350）；星等下限兼低端机封顶。 */
    const val MAG_BRIGHT_ENTITY: Double = 6.5

    /** 降档第三级 magLimit 封顶 9.0（切片-26 §六 第 4 条，规格:300）。 */
    const val MAG_DEGRADED_LIMIT: Double = 9.0

    // ── 档位枚举 ──

    /**
     * 降级阶梯五级：0 基线全层 → 1 关流星 → 2 关尘粒 → 3 降 magLimit 到 9 → 4 关银河。
     * 次序与切片-26 §六 第 4 条（规格:300）逐字对应；[magLimit] 为该阶梯档的裸值，
     * 低端机交叉封顶在装配阶段再取更严者。
     *
     * @param meteorOn 流星层开关
     * @param dustOn 尘粒层开关
     * @param galaxyOn 银河层开关
     * @param magLimit 本档星等裁剪上限（未叠加低端机封顶）
     * @param stepLabel 本档动作短句，可直接回源留痕，不在分支里拼字符串
     */
    enum class SkyLevel(
        val meteorOn: Boolean,
        val dustOn: Boolean,
        val galaxyOn: Boolean,
        val magLimit: Double,
        val stepLabel: String,
    ) {
        /** L0 基线：流星 / 尘粒 / 银河全开，magLimit 深度上限 11.5。 */
        L0_FULL(true, true, true, MAG_DEPTH_LIMIT, "基线全层"),

        /** L1：关流星（阶梯第一步，规格:300）。 */
        L1_METEOR_OFF(false, true, true, MAG_DEPTH_LIMIT, "关流星"),

        /** L2：关尘粒（阶梯第二步，规格:300）。 */
        L2_DUST_OFF(false, false, true, MAG_DEPTH_LIMIT, "关尘粒"),

        /** L3：magLimit 降到 9（阶梯第三步，规格:300）。 */
        L3_MAG_LIMIT(false, false, true, MAG_DEGRADED_LIMIT, "magLimit 降到 9"),

        /** L4：关银河（阶梯第四步，规格:300）；最严档，不再继续砍层。 */
        L4_GALAXY_OFF(false, false, false, MAG_DEGRADED_LIMIT, "关银河"),
        ;

        companion object {
            /** 按档位序号取档；序号越界由入口校验先拦截，此处只做有序表直取。 */
            fun ofLevel(level: Int): SkyLevel = enumValues<SkyLevel>()[level]
        }
    }

    /**
     * 本轮判定原因枚举；每条对应阶梯上一个显式动作或保持态，单测按次序核对。
     */
    enum class TriggerReason {
        /** 基线档保持：当前为 L0，本轮无降档 / 回升动作。 */
        STABLE,

        /** 主动降档：连续超预算达阈值，本轮降了一级。 */
        DEGRADED_OVER_BUDGET,

        /** 迟滞回升：连续健康帧达阈值，本轮回升一级。 */
        RECOVERED,

        /** 迟滞保持：已在非基线档，本轮既未降也未回升，停在当前档。 */
        HELD,

        /** 低端机交叉封顶：三层强制关闭、magLimit 封顶 6.5（规格:212）。 */
        LOW_END,
    }

    // ── 入参 / 出参 DTO（自定义，不 import 在飞的 sky 演出件） ──

    /**
     * 一次阶梯判定的输入快照；集合入参在件内复制后操作，调用方原集合不被改写。
     *
     * @param frameDurationsMs 最近若干帧耗时（毫秒，最新一帧在表尾）；空表落
     *   [SkyLadderVerdict.NoFrames]；0 / 负 / 非有限 / 超 [MAX_FRAME_MS] 的帧过滤留痕
     * @param frameBudgetMs 帧预算（毫秒）；≤ 0 或非有限落 [SkyLadderVerdict.InvalidBudget]
     * @param lowEndDevice 低端机标记：true 时三层强制关闭、magLimit 封顶 6.5
     * @param currentLevel 当前阶梯档位序号；越界（不在 0..4）落 [SkyLadderVerdict.InvalidLevel]
     * @param currentMagLimit 当前生效 magLimit；非有限落 [SkyLadderVerdict.InvalidMagLimit]，
     *   越界闭区间在装配阶段钳位并留痕
     */
    data class SkyLadderRequest(
        val frameDurationsMs: List<Double>,
        val frameBudgetMs: Double = FRAME_BUDGET_MS,
        val lowEndDevice: Boolean = false,
        val currentLevel: Int = 0,
        val currentMagLimit: Double = MAG_DEPTH_LIMIT,
    )

    /**
     * 本轮阶梯判定产物：档位 + 三层开关 + 生效 magLimit + 迟滞状态。只读快照，上层
     * 只取开关与上限，不回写内核可变状态。本件不输出布局字段与选中态字段。
     *
     * @param level 判定后档位（0..4）
     * @param meteorOn 流星层生效开关（已叠加低端机关闭规则）
     * @param dustOn 尘粒层生效开关（已叠加低端机关闭规则）
     * @param galaxyOn 银河层生效开关（已叠加低端机关闭规则）
     * @param magLimit 生效星等上限；阶梯裸值与低端机封顶取更严者，钳在
     *   [MAG_BRIGHT_ENTITY, MAG_DEPTH_LIMIT] 闭区间
     * @param reason 本轮触发原因；低端机标记优先覆盖保持 / 降档原因
     * @param recoveryFramesRemaining 回升一档尚需的连续健康帧数；L0 恒为 0
     * @param isMostSevere 是否已到最严档 L4；到顶后继续超预算也不再砍层
     * @param inHysteresisWindow 是否处于迟滞窗口：非基线档即视为在迟滞保持段
     * @param filteredInvalidFrames 本轮被过滤留痕的非法帧时长条数
     * @param note 留痕说明，可直接回源展示
     */
    data class SkyLadderDecision(
        val level: SkyLevel,
        val meteorOn: Boolean,
        val dustOn: Boolean,
        val galaxyOn: Boolean,
        val magLimit: Double,
        val reason: TriggerReason,
        val recoveryFramesRemaining: Int,
        val isMostSevere: Boolean,
        val inHysteresisWindow: Boolean,
        val filteredInvalidFrames: Int,
        val note: String,
    )

    /**
     * 阶梯判定封闭结论：正常判定 / 预算非法 / 无有效帧 / 档位越界 / magLimit 非法。
     * 各态互斥，禁 `null`、禁静默降级到默认动作。
     */
    sealed interface SkyLadderVerdict {

        /** 正常结论：阶梯判定已出，附完整产物快照。 */
        data class DecisionMade(val decision: SkyLadderDecision) : SkyLadderVerdict

        /** 帧预算非法：预算 ≤ 0 或非有限；本态不推进档位、不产出开关。 */
        data class InvalidBudget(val frameBudgetMs: Double, val reason: String) : SkyLadderVerdict

        /** 无有效帧：序列为空，或过滤非法帧后一条有效帧都不剩。 */
        data class NoFrames(val filteredInvalidFrames: Int, val reason: String) : SkyLadderVerdict

        /** 当前档位越界：序号不在 0..4；调用方档位状态损坏，交上层修复后重算。 */
        data class InvalidLevel(val currentLevel: Int, val reason: String) : SkyLadderVerdict

        /** 当前 magLimit 非有限：NaN / ±Infinity 无法参与钳位比较。 */
        data class InvalidMagLimit(val currentMagLimit: Double, val reason: String) : SkyLadderVerdict
    }

    /**
     * 评估一次阶梯判定：纯函数、确定性；同输入两次返回逐序一致，不就地改入参。
     *
     * 校验顺序：预算 → 档位序号 → magLimit 有限性 → 帧序列过滤 → 空表；前一条命中即
     * 返回对应 sealed 分支。校验通过后从表尾回扫连续超预算 / 连续健康帧计数，先判降档、
     * 再判回升，最后叠加低端机交叉规则装配开关与 magLimit。
     */
    fun evaluate(request: SkyLadderRequest): SkyLadderVerdict {
        // ① 预算非法：不是正有限值，超支 / 健康两条比较链都无从成立。
        val budget = request.frameBudgetMs
        if (!budget.isFinite() || budget <= 0.0) {
            return SkyLadderVerdict.InvalidBudget(
                frameBudgetMs = budget,
                reason = "帧预算必须为正有限毫秒数",
            )
        }

        // ② 档位越界：0..4 之外的序号在阶梯表里没有对应剖面，不猜最近档。
        val level = request.currentLevel
        if (level < 0 || level > SkyLevel.entries.size - 1) {
            return SkyLadderVerdict.InvalidLevel(
                currentLevel = level,
                reason = "当前档位序号 $level 越界：必须在 0..${SkyLevel.entries.size - 1}",
            )
        }

        // ③ magLimit 非有限：钳位比较会被 NaN 污染，入口即拒。
        val currentMag = request.currentMagLimit
        if (!currentMag.isFinite()) {
            return SkyLadderVerdict.InvalidMagLimit(
                currentMagLimit = currentMag,
                reason = "当前 magLimit 必须为有限数值",
            )
        }

        // ④ 帧序列过滤：非法时长（0 / 负 / 非有限 / 超上限）剔出计数并留痕，不静默丢弃。
        val validFrames = request.frameDurationsMs.filter { frame ->
            frame.isFinite() && frame > 0.0 && frame <= MAX_FRAME_MS
        }
        val filtered = request.frameDurationsMs.size - validFrames.size
        if (validFrames.isEmpty()) {
            return SkyLadderVerdict.NoFrames(
                filteredInvalidFrames = filtered,
                reason = "帧序列为空，或非法帧过滤后无有效帧可判",
            )
        }

        // ⑤ 表尾连续计数：超预算帧与健康帧分别回扫；中性带两计数都不推进。
        val overStreak = tailStreak(validFrames) { it > budget }
        val healthyStreak = tailStreak(validFrames) { it <= budget * RECOVER_BUDGET_RATIO }

        // ⑥ 档位迁移：先判降档（达阈值且未到顶），再判回升（非基线且健康达阈值）。
        var nextLevel = level
        var reason: TriggerReason
        when {
            overStreak >= DEGRADE_STREAK && nextLevel < SkyLevel.entries.size - 1 -> {
                nextLevel += 1
                reason = TriggerReason.DEGRADED_OVER_BUDGET
            }
            nextLevel > 0 && healthyStreak >= RECOVER_STREAK -> {
                nextLevel -= 1
                reason = TriggerReason.RECOVERED
            }
            nextLevel == 0 -> reason = TriggerReason.STABLE
            else -> reason = TriggerReason.HELD
        }

        val profile = SkyLevel.ofLevel(nextLevel)

        // ⑦ 低端机交叉规则：三层强制关闭，magLimit 与阶梯裸值取更严（更小）者。
        var meteor = profile.meteorOn
        var dust = profile.dustOn
        var galaxy = profile.galaxyOn
        val lowEndCeiling = if (request.lowEndDevice) MAG_BRIGHT_ENTITY else MAG_DEPTH_LIMIT
        if (request.lowEndDevice) {
            meteor = false
            dust = false
            galaxy = false
            reason = TriggerReason.LOW_END
        }

        // ⑧ magLimit 钳位：下限实体星 6.5，上限深度 11.5；低端机封顶 6.5 已在 ceiling 内。
        val magLimit = profile.magLimit.coerceIn(MAG_BRIGHT_ENTITY, lowEndCeiling)
        val magNote = if (request.lowEndDevice) "；低端机 magLimit 封顶 ${MAG_BRIGHT_ENTITY}" else ""

        // ⑨ 恢复剩余帧数：基线档恒 0；非基线档为回升阈值减去当前健康计数，不为负。
        val recoveryRemaining = if (nextLevel == 0) {
            0
        } else {
            (RECOVER_STREAK - healthyStreak).coerceAtLeast(0)
        }

        val decision = SkyLadderDecision(
            level = profile,
            meteorOn = meteor,
            dustOn = dust,
            galaxyOn = galaxy,
            magLimit = magLimit,
            reason = reason,
            recoveryFramesRemaining = recoveryRemaining,
            isMostSevere = nextLevel == SkyLevel.entries.size - 1,
            inHysteresisWindow = nextLevel > 0,
            filteredInvalidFrames = filtered,
            note = "档位 ${profile.stepLabel}；连续超预算 $overStreak 帧；连续健康 $healthyStreak 帧$magNote",
        )
        return SkyLadderVerdict.DecisionMade(decision)
    }

    /**
     * 从表尾回扫满足谓词的连续帧数；表尾一帧不满足即返回 0。纯函数不改入参表。
     */
    private fun tailStreak(frames: List<Double>, predicate: (Double) -> Boolean): Int {
        var streak = 0
        for (index in frames.indices.reversed()) {
            if (predicate(frames[index])) {
                streak += 1
            } else {
                break
            }
        }
        return streak
    }
}
