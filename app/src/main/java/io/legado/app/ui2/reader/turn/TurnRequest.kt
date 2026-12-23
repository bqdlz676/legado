package io.legado.app.ui2.reader.turn

/**
 * 一次翻页请求：从 [from] 页翻到 [to] 页（均 0 基），[animated] 为 true 时按 [durationMs] 播过渡，
 * 否则瞬时跳页。请求只携带裁决结果，不持有动画控制器。
 *
 * @param from 发起时的当前页序号。
 * @param to 目标页序号；越界已由 [TurnScheduler] 夹回 [0, total-1]。
 * @param animated 是否播翻页过渡；跨页跳章一律 false。
 * @param durationMs 过渡时长（ms）；[animated] 为 false 时取 0。
 * @param direction 翻页方向（Prev / Next / None），由页号差派生，复用 [TurnDirection]。
 * @param progress 翻页进度 0f..1f：请求裁决瞬间记 0f（起手），渲染层推进后回填；取值统一经 [progressInRange] 夹取。
 */
data class TurnRequest(
    val from: Int,
    val to: Int,
    val animated: Boolean,
    val durationMs: Int,
    val direction: TurnDirection,
    val progress: Float,
) {

    /** 进度夹取到 [0f, 1f]；越界 / NaN 按边界兜底，不产生 NaN 进度。 */
    fun progressInRange(): Float =
        if (progress.isFinite()) progress.coerceIn(0f, 1f) else 0f
}
