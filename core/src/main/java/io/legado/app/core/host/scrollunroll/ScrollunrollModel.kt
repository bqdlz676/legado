package io.legado.app.core.host.scrollunroll

/**
 * 卷轴收展进度模型（纯 JVM 纯数据，不持有 View / 平台类型）。
 *
 * 口径：以总长、已展长、轴径三个整数输入，推出剩余圈数、露出比例（千分比）、是否展尽。
 * 全部运算只走整数；除法前先判零，不引入浮点、不读系统钟。
 *
 * 判定优先级：参数非法 > 已展尽 > 临近展尽 > 正常；高优先级命中后不再向下兜底。
 */

/** 收展状态类型：正常 / 临近展尽 / 已展尽 / 参数非法。 */
enum class UnrollKind {
    /** 正常：尚有余量且露出比例未到临近线。 */
    Ready,

    /** 临近展尽：露出比例达到临近线，剩余余量不多。 */
    NearEnd,

    /** 已展尽：剩余长度为零。 */
    Exhausted,

    /** 参数非法：无法计算收展边界。 */
    Invalid,
}

/**
 * 一次收展判定的只读快照。
 *
 * @property kind 状态类型。
 * @property totalLen 卷轴总长（入参，整数）。
 * @property unrolledLen 已展开长度（入参，整数）。
 * @property axleDiameter 轴径（入参，整数）。
 * @property remainingLen 剩余长度 = 总长 - 已展长。
 * @property remainingTurns 剩余圈数 = 剩余长度 / 单圈周长（整数除法）。
 * @property exposedPermille 露出比例，千分比 0–1000。
 * @property fullyUnrolled 是否展尽。
 * @property copyKey 文案资源键；正常态为空串。
 * @property suggestions 操作建议；正常态为空列表。
 * @property reason 拦截或降级原因；正常通过为空串。
 * @property nowMs 判定时刻（外部入参，本层不读系统钟）。
 */
data class UnrollSnapshot(
    val kind: UnrollKind,
    val totalLen: Long,
    val unrolledLen: Long,
    val axleDiameter: Int,
    val remainingLen: Long,
    val remainingTurns: Long,
    val exposedPermille: Int,
    val fullyUnrolled: Boolean,
    val copyKey: String,
    val suggestions: List<String>,
    val reason: String,
    val nowMs: Long,
) {

    companion object {
        /** 空基线：未判定，归入 Exhausted 占位，数值与文案留空。 */
        val Empty: UnrollSnapshot = UnrollSnapshot(
            kind = UnrollKind.Exhausted,
            totalLen = 0L,
            unrolledLen = 0L,
            axleDiameter = 0,
            remainingLen = 0L,
            remainingTurns = 0L,
            exposedPermille = 0,
            fullyUnrolled = true,
            copyKey = "",
            suggestions = emptyList(),
            reason = "",
            nowMs = 0L,
        )
    }
}

/** 最近一次事件的处置标记。 */
enum class UnrollMark {
    /** 常规判定路径。 */
    OK,

    /** 终端驳回或数据缺失。 */
    INVALID,
}

/** 宿主显式四态封闭集合。 */
sealed interface UnrollHostState {

    /** 正常：尚有余量且未到临近线。 */
    data class Ready(val snapshot: UnrollSnapshot) : UnrollHostState

    /** 临近展尽：露出比例偏高，提示余量不多。 */
    data class Degraded(val snapshot: UnrollSnapshot, val reason: String) : UnrollHostState

    /** 已展尽：剩余长度为零。 */
    data class Empty(val snapshot: UnrollSnapshot) : UnrollHostState

    /** 参数非法或数据缺失，终端语义。 */
    data class Failed(val snapshot: UnrollSnapshot, val reason: String) : UnrollHostState
}

/** 收展判定事件封闭集合；迁移规则收口在 [ScrollunrollHost]。 */
sealed interface UnrollEvent {

    /** 提交一次收展判定；nowMs 由外部携带。 */
    data class Evaluate(
        val totalLen: Long,
        val unrolledLen: Long,
        val axleDiameter: Int,
        val nowMs: Long,
    ) : UnrollEvent

    /** 数据缺失：直接进入 Failed 态。 */
    data class DataMissing(val reason: String) : UnrollEvent

    /** 全量复位：回到未判定基线；累计统计不清零。 */
    data object Reset : UnrollEvent
}
