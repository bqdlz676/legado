package io.legado.app.ui.font

/**
 * 字号缩放档位与行距联动纯函数状态机（WB320）：不读文件系统、不碰 Android、不读全局状态。
 *
 * 为什么存在：阅读字号在档位间加减时，档位先夹取到合法边界，会话字号随档位重算、行距随字号
 * 联动；越界档位、零基准字号、负行距倍数、零步长、空序列各落显式拒绝分支。同输入两次调用
 * 结论逐字段一致。
 *
 * 〔边界口径〕校验顺序固定：边界契约闸 → 当前档位闸 → 基准字号闸 → 行距倍数闸 → 事件分支；
 * 任一非法落 [FontScaleRejected]，不按 0 / 默认值静默兜底。
 *
 * 〔纯函数口径〕入参 (当前档位, 事件, 档位上下界) 配合基准字号 / 行距倍数，输出新档位与会话
 * 字号行距；不做 IO、不读偏好、不接平台类型。
 */
object FontScaleResolver {

    /**
     * 状态迁移主入口：按事件在既有状态上推进，返回新的不可变状态。
     *
     * @param state 当前状态；首次迁移传 [FontScaleState.Idle]。
     * @param event 档位事件，见 [FontScaleEvent]。
     * @param bounds 档位边界契约。
     * @return 迁移后的显式分型状态；非法输入不抛异常、不返回 `null`。
     */
    fun reduce(
        state: FontScaleState,
        event: FontScaleEvent,
        bounds: FontScaleTierBounds,
    ): FontScaleState = when (state) {
        is FontScaleState.Idle -> when (event) {
            is FontScaleEvent.ResetRequested -> resolve(
                currentTier = FontScaleLimits.TIER_LOWER_BOUND,
                baseSizeSp = event.baseSizeSp,
                lineSpacingRatio = event.lineSpacingRatio,
                event = event,
                bounds = bounds,
            )
            else -> reject(
                reason = FontScaleRejectReason.STATE_NOT_ACTIVE,
                detail = "尚无有效基准会话即要求调整档位；须先发起基准初始化",
                snapshot = snapshot(
                    currentTier = FontScaleLimits.TIER_LOWER_BOUND,
                    targetTier = FontScaleLimits.TIER_LOWER_BOUND,
                    baseSizeSp = FontScaleLimits.DEFAULT_BASE_SIZE_SP,
                    lineSpacingRatio = FontScaleLimits.DEFAULT_LINE_SPACING_RATIO,
                    maxTier = bounds.maxTier,
                ),
            )
        }
        is FontScaleState.Active -> resolve(
            currentTier = state.session.tier,
            baseSizeSp = state.baseSizeSp,
            lineSpacingRatio = state.session.lineSpacingRatio,
            event = event,
            bounds = bounds,
        )
        is FontScaleRejected -> state
    }

    /**
     * 序列入口：从基准档位 0 起按事件序折叠；空事件序列落
     * [FontScaleRejectReason.EMPTY_EVENT_SEQUENCE]。
     *
     * @param bounds 档位边界契约。
     * @param baseSizeSp 基准字号（sp）。
     * @param lineSpacingRatio 行距倍数。
     * @param events 事件序列；为空落拒绝，不返回空白成功态。
     */
    fun runSequence(
        bounds: FontScaleTierBounds,
        baseSizeSp: Float,
        lineSpacingRatio: Float,
        events: List<FontScaleEvent>,
    ): FontScaleState {
        if (events.isEmpty()) {
            return reject(
                reason = FontScaleRejectReason.EMPTY_EVENT_SEQUENCE,
                detail = "事件序列为空，无可迁移状态；须上层回传含事件的序列",
                snapshot = snapshot(
                    currentTier = FontScaleLimits.TIER_LOWER_BOUND,
                    targetTier = FontScaleLimits.TIER_LOWER_BOUND,
                    baseSizeSp = baseSizeSp,
                    lineSpacingRatio = lineSpacingRatio,
                    maxTier = bounds.maxTier,
                ),
            )
        }
        val initial = resolve(
            currentTier = FontScaleLimits.TIER_LOWER_BOUND,
            baseSizeSp = baseSizeSp,
            lineSpacingRatio = lineSpacingRatio,
            event = FontScaleEvent.ResetRequested(baseSizeSp, lineSpacingRatio),
            bounds = bounds,
        )
        if (initial is FontScaleRejected) {
            return initial
        }
        return events.fold(initial) { acc, event ->
            if (acc is FontScaleState.Active) reduce(acc, event, bounds) else acc
        }
    }

    /**
     * 纯函数裁决主入口：给定当前档位、基准口径、事件与边界，产出新档位与会话字号行距。
     *
     * @param currentTier 当前档位；< 0 落 NEGATIVE_TIER；> 上界落 TIER_ABOVE_UPPER_BOUND。
     * @param baseSizeSp 基准字号（sp）；≤ 0 落 NON_POSITIVE_BASE_SIZE。
     * @param lineSpacingRatio 行距倍数；< 0 落 NEGATIVE_SPACING_RATIO。
     * @param event 本次档位事件。
     * @param bounds 档位边界契约；上界 < 下界落 INVALID_BOUNDS。
     */
    fun resolve(
        currentTier: Int,
        baseSizeSp: Float,
        lineSpacingRatio: Float,
        event: FontScaleEvent,
        bounds: FontScaleTierBounds,
    ): FontScaleState {
        // 边界契约闸：上界必须不小于下界，档位区间才有定义。
        if (bounds.maxTier < FontScaleLimits.TIER_LOWER_BOUND) {
            return reject(
                reason = FontScaleRejectReason.INVALID_BOUNDS,
                detail = "档位上界 ${bounds.maxTier} 小于下界 ${FontScaleLimits.TIER_LOWER_BOUND}；" +
                    "须上层回传合法档位区间",
                snapshot = snapshot(currentTier, currentTier, baseSizeSp, lineSpacingRatio, bounds.maxTier),
            )
        }
        // 当前档位负号闸：负序号无对应档位。
        if (currentTier < FontScaleLimits.TIER_LOWER_BOUND) {
            return reject(
                reason = FontScaleRejectReason.NEGATIVE_TIER,
                detail = "当前档位 $currentTier < 0；负序号无对应档位，须上层回传非负档位",
                snapshot = snapshot(currentTier, currentTier, baseSizeSp, lineSpacingRatio, bounds.maxTier),
            )
        }
        // 当前档位越上界闸。
        if (currentTier > bounds.maxTier) {
            return reject(
                reason = FontScaleRejectReason.TIER_ABOVE_UPPER_BOUND,
                detail = "当前档位 $currentTier 超上界 ${bounds.maxTier}；须上层收敛到边界内",
                snapshot = snapshot(currentTier, currentTier, baseSizeSp, lineSpacingRatio, bounds.maxTier),
            )
        }
        // 基准字号闸：≤ 0 字身占格无定义。
        if (baseSizeSp <= 0f) {
            return reject(
                reason = FontScaleRejectReason.NON_POSITIVE_BASE_SIZE,
                detail = "基准字号为 $baseSizeSp（≤ 0），字身占格无定义；须上层回传有效正字号",
                snapshot = snapshot(currentTier, currentTier, baseSizeSp, lineSpacingRatio, bounds.maxTier),
            )
        }
        // 行距倍数闸：负倍数会把行框翻到字身另一侧。
        if (lineSpacingRatio < 0f) {
            return reject(
                reason = FontScaleRejectReason.NEGATIVE_SPACING_RATIO,
                detail = "行距倍数为 $lineSpacingRatio（< 0），负倍数会翻转行框；" +
                    "须上层回传非负行距倍数",
                snapshot = snapshot(currentTier, currentTier, baseSizeSp, lineSpacingRatio, bounds.maxTier),
            )
        }

        val nextTier: Int = when (event) {
            is FontScaleEvent.ResetRequested -> FontScaleLimits.TIER_LOWER_BOUND
            is FontScaleEvent.StepChanged -> {
                if (event.delta == 0) {
                    return reject(
                        reason = FontScaleRejectReason.ZERO_STEP,
                        detail = "调整步长为 0，档位与字号都不发生变化；须上层给非零步长",
                        snapshot = snapshot(currentTier, currentTier, baseSizeSp, lineSpacingRatio, bounds.maxTier),
                    )
                }
                (currentTier + event.delta).coerceIn(
                    FontScaleLimits.TIER_LOWER_BOUND,
                    bounds.maxTier,
                )
            }
            is FontScaleEvent.TierSet -> {
                if (event.target < FontScaleLimits.TIER_LOWER_BOUND) {
                    return reject(
                        reason = FontScaleRejectReason.NEGATIVE_TIER,
                        detail = "目标档位 ${event.target} < 0；负序号无对应档位",
                        snapshot = snapshot(currentTier, event.target, baseSizeSp, lineSpacingRatio, bounds.maxTier),
                    )
                }
                if (event.target > bounds.maxTier) {
                    return reject(
                        reason = FontScaleRejectReason.TIER_ABOVE_UPPER_BOUND,
                        detail = "目标档位 ${event.target} 超上界 ${bounds.maxTier}；须上层收敛到边界内",
                        snapshot = snapshot(currentTier, event.target, baseSizeSp, lineSpacingRatio, bounds.maxTier),
                    )
                }
                event.target
            }
        }

        val session = buildSession(nextTier, baseSizeSp, lineSpacingRatio)
        return FontScaleState.Active(session = session, baseSizeSp = baseSizeSp)
    }

    /** 由档位与会话基准派生字号与行距；行距 = 字号 × 倍数，随字号联动。 */
    private fun buildSession(
        tier: Int,
        baseSizeSp: Float,
        lineSpacingRatio: Float,
    ): FontScaleSession {
        val fontSizeSp = baseSizeSp * (1f + tier * FontScaleLimits.SIZE_STEP_RATIO)
        val lineSpacingSp = fontSizeSp * lineSpacingRatio
        return FontScaleSession(
            tier = tier,
            fontSizeSp = fontSizeSp,
            lineSpacingSp = lineSpacingSp,
            lineSpacingRatio = lineSpacingRatio,
        )
    }

    /** 收口拒绝分支：按原因码构造对应显式分型，保证原因与快照不丢字段。 */
    private fun reject(
        reason: FontScaleRejectReason,
        detail: String,
        snapshot: FontScaleInputSnapshot,
    ): FontScaleRejected = when (reason) {
        FontScaleRejectReason.NEGATIVE_TIER ->
            FontScaleRejected.NegativeTier(reason, detail, snapshot)
        FontScaleRejectReason.TIER_ABOVE_UPPER_BOUND ->
            FontScaleRejected.TierAboveUpperBound(reason, detail, snapshot)
        FontScaleRejectReason.NON_POSITIVE_BASE_SIZE ->
            FontScaleRejected.NonPositiveBaseSize(reason, detail, snapshot)
        FontScaleRejectReason.NEGATIVE_SPACING_RATIO ->
            FontScaleRejected.NegativeSpacingRatio(reason, detail, snapshot)
        FontScaleRejectReason.ZERO_STEP ->
            FontScaleRejected.ZeroStep(reason, detail, snapshot)
        FontScaleRejectReason.EMPTY_EVENT_SEQUENCE ->
            FontScaleRejected.EmptyEventSequence(reason, detail, snapshot)
        FontScaleRejectReason.INVALID_BOUNDS ->
            FontScaleRejected.InvalidBounds(reason, detail, snapshot)
        FontScaleRejectReason.STATE_NOT_ACTIVE ->
            FontScaleRejected.StateNotActive(reason, detail, snapshot)
    }

    private fun snapshot(
        currentTier: Int,
        targetTier: Int,
        baseSizeSp: Float,
        lineSpacingRatio: Float,
        maxTier: Int,
    ): FontScaleInputSnapshot = FontScaleInputSnapshot(
        currentTier = currentTier,
        targetTier = targetTier,
        baseSizeSp = baseSizeSp,
        lineSpacingRatio = lineSpacingRatio,
        maxTier = maxTier,
    )
}
