package io.legado.app.core.sourceauth.authstate

/**
 * 一次迁移尝试的留痕记录：前后态、事件与说明并列，供回源核对。
 *
 * @param from 迁移前状态
 * @param event 触发事件
 * @param to 拟落到 / 实际落到的状态；被拒绝时为 null（表内无目标态）
 * @param note 判定说明短句（中文，可回源展示）
 * @param recordedAtMs 记录时刻；由接线层以 nowMs 传入，本件不读系统钟
 */
data class AuthTrace(
    val from: AuthState,
    val event: AuthEvent,
    val to: AuthState?,
    val note: String,
    val recordedAtMs: Long,
)

/**
 * 状态机迁移封闭结果：成功迁移 / 非法跳转拒绝，两态互斥禁 `null`。
 */
sealed interface AuthMachineResult {

    /**
     * 成功：边表命中，状态已迁移。
     *
     * @param nextState 迁移后状态
     * @param trace 本次迁移留痕
     * @param recordedAtMs 裁决时刻；由接线层传入
     */
    data class Success(
        val nextState: AuthState,
        val trace: AuthTrace,
        val recordedAtMs: Long,
    ) : AuthMachineResult

    /**
     * 非法跳转：当前态 + 事件在边表内无边，拒绝迁移并留痕。
     *
     * 为什么拒绝而不是兜底跳到最近态：非法组合通常是上层流程错乱（如未登录就提交验证码），
     * 静默兜底会把错乱藏进登录态；留痕后由上层按原因修正流程。
     *
     * @param reason 拒绝原因短句（中文，可回源展示）
     * @param from 迁移前状态（原样保留，未被改动）
     * @param event 触发事件
     * @param trace 拒绝留痕，目标态为 null
     * @param recordedAtMs 裁决时刻；由接线层传入
     */
    data class Rejected(
        val reason: String,
        val from: AuthState,
        val event: AuthEvent,
        val trace: AuthTrace,
        val recordedAtMs: Long,
    ) : AuthMachineResult
}

/**
 * 序列回放封闭结果：整条走完 / 中途被非法跳转阻断，两态互斥禁 `null`。
 */
sealed interface AuthReplayResult {

    /**
     * 全部事件合法，回放走完。
     *
     * @param state 回放结束态
     * @param traces 各步留痕，按事件顺序排列
     * @param recordedAtMs 起始裁决时刻；由接线层传入
     */
    data class Complete(
        val state: AuthState,
        val traces: List<AuthTrace>,
        val recordedAtMs: Long,
    ) : AuthReplayResult

    /**
     * 中途阻断：第一条非法跳转之前的合法步已留痕，拒绝步单列回挂。
     *
     * @param state 阻断时保持的状态（拒绝步未改动它）
     * @param traces 阻断前已成功步的留痕
     * @param rejected 被拒步的回执
     * @param recordedAtMs 阻断步裁决时刻；由接线层传入
     */
    data class Blocked(
        val state: AuthState,
        val traces: List<AuthTrace>,
        val rejected: AuthMachineResult.Rejected,
        val recordedAtMs: Long,
    ) : AuthReplayResult
}
