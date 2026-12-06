package io.legado.app.ui2.reader.turn

/**
 * 一次翻页请求：从 [from] 页翻到 [to] 页（均 0 基），[animated] 为 true 时按 [durationMs] 播过渡，
 * 否则瞬时跳页。请求只携带裁决结果，不持有动画控制器。
 *
 * @param from 发起时的当前页序号。
 * @param to 目标页序号；越界已由 [TurnScheduler] 夹回 [0, total-1]。
 * @param animated 是否播翻页过渡；跨页跳章一律 false。
 * @param durationMs 过渡时长（ms）；[animated] 为 false 时取 0。
 */
data class TurnRequest(
    val from: Int,
    val to: Int,
    val animated: Boolean,
    val durationMs: Int,
)
