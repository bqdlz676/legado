package io.legado.app.ui.card

import kotlin.math.ceil

/**
 * 呼吸步进结果：下一相位（线性三角波）、方向与是否被钳回。
 *
 * @param phase 下一相位 0f…1f（线性值，缓动由 [CardSkeletonPlanner.easeInOut] 另取）。
 * @param direction 触顶 / 触底翻转后的呼吸方向。
 * @param clamped 相位是否因越界被钳回 `[0,1]`；未越界为 `false`。
 */
data class BreathStep(
    val phase: Float,
    val direction: BreathDirection,
    val clamped: Boolean,
)

/**
 * 卡片骨架屏占位纯规划器：按可视区高与卡高推骨架条数、按时间步进呼吸相位、归约五态迁移。
 *
 * 为什么归纯 JVM 数据面：条数折算、三角波相位缓动、状态迁移都是给定数值后的纯决策；
 * 不触碰平台 View / Compose、不读皮肤色板，渲染由接线层贴 [SkeletonLayout]。
 * 〔单位口径〕高度 dp，时长 ms；相位无量纲 0f…1f。
 */
object CardSkeletonPlanner {

    /** 相位合法区间下界。 */
    private const val PHASE_MIN: Float = 0f

    /** 相位合法区间上界。 */
    private const val PHASE_MAX: Float = 1f

    /**
     * 推骨架条数：可视区高 ÷ 卡高向上取整，钳在 [SkeletonTokens.MIN_BLOCKS]…[SkeletonTokens.MAX_BLOCKS]。
     * 可视区高 ≤ 0 降级铺 1 条（不塌缩）；卡高 ≤ 0 几何非法，由 [reduce] 落拒绝。
     *
     * @param viewportHeightDp 可视区高（dp）。
     * @param cardHeightDp 单卡高（dp）。
     * @return 骨架块条数，闭区间 [MIN_BLOCKS, MAX_BLOCKS]。
     */
    fun planBlockCount(viewportHeightDp: Float, cardHeightDp: Float): Int {
        if (cardHeightDp <= 0f) return SkeletonTokens.MIN_BLOCKS
        val raw = if (viewportHeightDp <= 0f) {
            SkeletonTokens.MIN_BLOCKS.toFloat()
        } else {
            ceil(viewportHeightDp / cardHeightDp)
        }
        return raw.toInt().coerceIn(SkeletonTokens.MIN_BLOCKS, SkeletonTokens.MAX_BLOCKS)
    }

    /**
     * 推骨架总行数：块数 × 单块行数；单块行数取绑定表三槽行数上限之和，和 ≤ 0 走兜底两行。
     *
     * @param kind 卡片类型，按 [CardKindTokens.bindingOf] 取行数口径。
     * @param blockCount 骨架块条数。
     * @return 骨架总行数（≥ 块数 × 兜底行数）。
     */
    fun planRowCount(kind: CardKind, blockCount: Int): Int {
        val binding = CardKindTokens.bindingOf(kind)
        val perBlock = binding.titleMaxLines + binding.descMaxLines + binding.sourceMaxLines
        val rowsPerBlock = if (perBlock > 0) perBlock else SkeletonTokens.FALLBACK_ROWS_PER_BLOCK
        return blockCount * rowsPerBlock
    }

    /**
     * 呼吸相位步进：0→1→0 三角波，触顶翻转回落、触底翻转上升，禁跳变；越界钳回并标 [BreathStep.clamped]。
     *
     * @param phase 当前相位 0f…1f（线性值）。
     * @param direction 当前呼吸方向。
     * @param elapsedMs 距上一帧毫秒数；< 0 由调用方先拒，本函数按 0 处理不推进。
     * @return 下一相位、翻转后方向与钳回标记。
     */
    fun advanceBreath(phase: Float, direction: BreathDirection, elapsedMs: Float): BreathStep {
        val rawStep = if (elapsedMs < 0f) 0f else elapsedMs / SkeletonTokens.HALF_PERIOD_MS
        var next = phase + if (direction == BreathDirection.RISING) rawStep else -rawStep
        var rising = direction == BreathDirection.RISING
        var clamped = false
        if (next > PHASE_MAX) {
            next = PHASE_MAX
            clamped = true
        }
        if (next < PHASE_MIN) {
            next = PHASE_MIN
            clamped = true
        }
        // 钳回点即翻转点：触顶转回落，触底转上升，相位不回跳、方向连续。
        if (next == PHASE_MAX) rising = false
        if (next == PHASE_MIN) rising = true
        return BreathStep(
            phase = next,
            direction = if (rising) BreathDirection.RISING else BreathDirection.FALLING,
            clamped = clamped,
        )
    }

    /**
     * 缓入缓出曲线（smoothstep）：把线性相位映射成两端慢、中段快的呼吸亮度；单调不减。
     * 曲线口径取规格遮罩淡入淡出 `cubic-bezier(0.4,0,0.6,1)` 的对称缓动族；
     * 锚规格：docs/落文-规格切片/切片-15-全局动效铁律.md:7。
     *
     * @param phase 线性相位 0f…1f；越界先钳回再算。
     * @return 缓动后相位 0f…1f。
     */
    fun easeInOut(phase: Float): Float {
        val x = phase.coerceIn(PHASE_MIN, PHASE_MAX)
        return x * x * (3f - 2f * x)
    }

    /**
     * 五态归约：态 × 事件 → 下一态；非法输入落 [CardSkeletonState.Rejected]，不抛异常、不就地改写。
     *
     * 迁移表：
     * - 任意态 --RequestSkeleton--> 骨架中（卡高非法落拒绝）；
     * - 骨架中 / 未请求 / 空态 --DataArrived(>0)--> 已填充；已填充再到达幂等保留原条目数；
     * - 任意非拒绝态 --DataEmpty(键非空)--> 空态占位；键空白落拒绝；
     * - 骨架中 --AdvanceBreath(≥0)--> 骨架中（推进相位）；时长为负落拒绝；
     * - 拒绝态吸收后续事件，保持原拒绝分支。
     *
     * @param state 当前骨架状态。
     * @param event 骨架事件。
     * @return 迁移后的封闭状态。
     */
    fun reduce(state: CardSkeletonState, event: CardSkeletonEvent): CardSkeletonState = when (event) {
        is CardSkeletonEvent.RequestSkeleton -> onRequest(event)
        is CardSkeletonEvent.DataArrived -> onArrived(state, event)
        is CardSkeletonEvent.DataEmpty -> onEmpty(state, event)
        is CardSkeletonEvent.AdvanceBreath -> onAdvance(state, event)
    }

    // ---- 内部迁移实现 ----

    /** 请求骨架：先闸卡高，再按可视区折算条数与行数，相位从 0 起上升。 */
    private fun onRequest(event: CardSkeletonEvent.RequestSkeleton): CardSkeletonState {
        if (event.cardHeightDp <= 0f) {
            return CardSkeletonState.Rejected(
                code = SkeletonRejectCode.InvalidCardHeight,
                reason = "单卡高 ${event.cardHeightDp}dp（≤ 0），几何非法；须上层回传有效卡高后再铺骨架",
            )
        }
        val blocks = planBlockCount(event.viewportHeightDp, event.cardHeightDp)
        val rows = planRowCount(event.kind, blocks)
        val layout = SkeletonLayout(
            kind = event.kind,
            blockCount = blocks,
            rowCount = rows,
            phase = PHASE_MIN,
            phaseClamped = false,
        )
        return CardSkeletonState.Skeleton(layout, BreathDirection.RISING)
    }

    /** 数据到达：负数条目拒绝；已填充幂等；> 0 转已填充；0 条须走空态事件带文案键。 */
    private fun onArrived(
        state: CardSkeletonState,
        event: CardSkeletonEvent.DataArrived,
    ): CardSkeletonState {
        if (event.itemCount < 0) {
            return CardSkeletonState.Rejected(
                code = SkeletonRejectCode.NegativeItemCount,
                reason = "条目数 ${event.itemCount}（< 0）非法；须上层回传非负条目数，不兜底成 0",
            )
        }
        if (state is CardSkeletonState.Filled) {
            // 多次到达幂等：保留首次落定的条目数，不回退骨架、不重复刷新。
            return state
        }
        if (state is CardSkeletonState.Rejected) return state
        if (event.itemCount == 0) {
            return CardSkeletonState.Rejected(
                code = SkeletonRejectCode.BlankEmptyTextKey,
                reason = "条目数为 0 须另发 DataEmpty 携带空态文案键；禁留白、禁假数据占位",
            )
        }
        return CardSkeletonState.Filled(event.itemCount)
    }

    /** 数据为空：文案键空白拒绝；非空转空态占位；拒绝态保持原分支。 */
    private fun onEmpty(
        state: CardSkeletonState,
        event: CardSkeletonEvent.DataEmpty,
    ): CardSkeletonState {
        if (state is CardSkeletonState.Rejected) return state
        if (event.emptyTextKey.isBlank()) {
            return CardSkeletonState.Rejected(
                code = SkeletonRejectCode.BlankEmptyTextKey,
                reason = "空态文案键为空白；空态必须携带可解析文案键，禁留白",
            )
        }
        return CardSkeletonState.Empty(event.emptyTextKey)
    }

    /** 呼吸步进：仅骨架中推进；时长为负拒绝；其余态吸收事件保持原样。 */
    private fun onAdvance(
        state: CardSkeletonState,
        event: CardSkeletonEvent.AdvanceBreath,
    ): CardSkeletonState {
        if (event.elapsedMs < 0f) {
            return CardSkeletonState.Rejected(
                code = SkeletonRejectCode.NegativeStep,
                reason = "呼吸步进 ${event.elapsedMs}ms（< 0）非法；时间不可回退，须上层回传非负时长",
            )
        }
        if (state !is CardSkeletonState.Skeleton) return state
        val step = advanceBreath(state.layout.phase, state.direction, event.elapsedMs)
        val layout = state.layout.copy(
            phase = step.phase,
            phaseClamped = step.clamped,
        )
        return CardSkeletonState.Skeleton(layout, step.direction)
    }
}
