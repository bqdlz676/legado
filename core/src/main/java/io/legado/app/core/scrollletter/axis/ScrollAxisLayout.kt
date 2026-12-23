package io.legado.app.core.scrollletter.axis

/**
 * 卷轴横轴门面 · 行程 + 时长 + 回弹量 + 注入时间 → 相位 / 行程决策（纯 JVM，零平台依赖）。
 *
 * 职责边界：本件只出「当前进度、eased 占比、横轴行程、剩余回弹、相位」决策数据；
 * 绢帛绘制、墨爆粒子、暖金辉光、翻页手势归接线层另单。
 *
 * 校验顺序：行程几何闸 → 时长闸 → 回弹量闸 → 时间注入闸 → 进度推演。任一非法维度落
 * [AxisResult.InsufficientData]，禁 `null` 兜底、禁静默降级；时间一律由 [nowMs] / [startMs]
 * 入参注入，本件不调系统钟。
 */
object ScrollAxisLayout {

    /**
     * 推演某一时刻的卷轴横轴状态。
     * @param spec 行程规格（总行程 / 时长 / 回弹量）。
     * @param preset 速率曲线预设。
     * @param nowMs 当前纪元毫秒戳，由上层注入；本件不读系统钟。
     * @param startMs 本次展开起始毫秒戳；须不晚于 [nowMs]。
     * @return 落定 / 数据不足 两态互斥结果。
     */
    fun plan(
        spec: ScrollAxisSpec,
        preset: AxisCurvePreset,
        nowMs: Long,
        startMs: Long,
    ): AxisResult {
        // 行程闸：总行程非正则横轴无从算起；不按 0 行程静默兜底。
        if (spec.totalTravelCells <= 0f) {
            return AxisResult.InsufficientData(
                "总行程 ${spec.totalTravelCells} 格（≤ 0），几何非法；须上层回传正行程",
            )
        }
        // 时长闸：时长非正则进度分母为零；不猜默认时长。
        if (spec.durationMs <= 0L) {
            return AxisResult.InsufficientData(
                "展开时长 ${spec.durationMs}ms（≤ 0），规格非法；须上层回传正时长",
            )
        }
        // 回弹闸：回弹量只允许非负；负过冲无物理意义。
        if (spec.overshootCells < 0f) {
            return AxisResult.InsufficientData(
                "回弹量 ${spec.overshootCells} 格（负），规格非法；回弹只允许非负",
            )
        }
        // 回弹比例闸：过冲压住正文则版心不可读；超出比例上限不硬钳，回数据不足。
        val maxOvershoot = spec.totalTravelCells * ScrollAxisConstants.MAX_OVERSHOOT_RATIO
        if (spec.overshootCells > maxOvershoot + ScrollAxisConstants.EPSILON) {
            return AxisResult.InsufficientData(
                "回弹量 ${spec.overshootCells} 格超过总行程 ${spec.totalTravelCells} 格的 " +
                    "${(ScrollAxisConstants.MAX_OVERSHOOT_RATIO * 100).toInt()}% 上限 $maxOvershoot 格；" +
                    "须上层收窄回弹或放大行程",
            )
        }
        // 时间注入闸：当前时刻早于起始时刻属时钟回拨；不钳成 0 静默继续。
        if (nowMs < startMs) {
            return AxisResult.InsufficientData(
                "nowMs $nowMs 早于 startMs $startMs（时钟回拨 ${startMs - nowMs}ms）；" +
                    "须上层回传单调注入时间",
            )
        }

        val elapsedMs = nowMs - startMs
        // 进度钳到 [0,1]：超时不把行程推出总行程之外，过冲另由回弹相位叠加。
        val progress = (elapsedMs.toFloat() / spec.durationMs).coerceIn(0f, 1f)
        val easedFraction = ScrollAxisCurve.eased(preset, progress)
        val afterEndMs = elapsedMs - spec.durationMs
        val stage = ScrollAxisRebound.stage(afterEndMs, ScrollAxisConstants.REBOUND_DURATION_MS)
        val reboundCells = if (stage == AxisStage.ROLLING) {
            0f
        } else {
            ScrollAxisRebound.remaining(
                afterEndMs,
                ScrollAxisConstants.REBOUND_DURATION_MS,
                spec.overshootCells,
            )
        }
        // 行程 = 曲线占比 × 总行程 + 剩余回弹；回弹相位 eased 已为 1，行程先过冲再收回。
        val travelCells = easedFraction * spec.totalTravelCells + reboundCells

        val snapshot = AxisSnapshot(
            spec = spec,
            preset = preset,
            elapsedMs = elapsedMs,
            progress = progress,
            easedFraction = easedFraction,
            travelCells = travelCells,
            reboundCells = reboundCells,
            stage = stage,
        )
        return AxisResult.Laid(snapshot)
    }
}

/**
 * 卷轴横轴推演快照（不可变）。
 * @param spec 输入规格原值回传，便于接线层核对。
 * @param preset 本次使用的速率曲线预设。
 * @param elapsedMs 已展开毫秒数（nowMs - startMs）。
 * @param progress 展开进度（0..1，超时钳 1）。
 * @param easedFraction 曲线折算后的行程占比。
 * @param travelCells 当前横轴行程（格，含剩余回弹）。
 * @param reboundCells 当前剩余回弹量（格）。
 * @param stage 卷轴相位。
 */
data class AxisSnapshot(
    val spec: ScrollAxisSpec,
    val preset: AxisCurvePreset,
    val elapsedMs: Long,
    val progress: Float,
    val easedFraction: Float,
    val travelCells: Float,
    val reboundCells: Float,
    val stage: AxisStage,
)

/** 卷轴横轴封闭结果：落定 / 数据不足 两态互斥，禁 `null`。 */
sealed class AxisResult {

    /**
     * 已落定：规格与时间合法，推演完成。
     * @param snapshot 落定的横轴决策。
     */
    data class Laid(
        val snapshot: AxisSnapshot,
    ) : AxisResult()

    /**
     * 数据不足 / 规格非法：行程非正、时长非正、回弹负或超比例、时间回拨等；
     * 上层须先补数据再推演，不得猜默认位置兜底。
     */
    data class InsufficientData(
        val reason: String,
    ) : AxisResult()
}
