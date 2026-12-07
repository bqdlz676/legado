package io.legado.app.core.host.scrollrod

/**
 * 卷轴撑棒余量模型（纯 JVM 纯数据，不持有 View / 平台类型）。
 *
 * 口径：以幅宽、棒长、露头三个整数输入，推出棒长余量、是否需换棒、建议露头。
 * 露头按两端合计：余量 = 棒长 - 幅宽 - 2 × 露头。全部运算只走整数，除法前先判零。
 *
 * 判定优先级：参数非法 > 棒短于幅宽 > 余量偏紧 > 余量充足；高优先级命中后不再向下兜底。
 */

/** 撑棒状态类型：充足 / 偏紧 / 过短 / 参数非法。 */
enum class RodKind {
    /** 充足：余量达到安全线以上。 */
    Ready,

    /** 偏紧：余量为正但低于安全线。 */
    Tight,

    /** 过短：余量为负，撑棒盖不住幅宽。 */
    Short,

    /** 参数非法：无法计算撑棒余量。 */
    Invalid,
}

/**
 * 一次撑棒判定的只读快照。
 *
 * @property kind 状态类型。
 * @property width 幅宽（入参，整数）。
 * @property rodLen 撑棒总长（入参，整数）。
 * @property exposedEnd 单端露头（入参，整数）。
 * @property remainder 棒长余量 = 棒长 - 幅宽 - 2 × 露头。
 * @property needReplace 是否需换棒（余量为负）。
 * @property suggestedExposed 建议露头（受棒幅余量约束后的单端露头）。
 * @property copyKey 文案资源键；充足态为空串。
 * @property suggestions 操作建议；充足态为空列表。
 * @property reason 拦截或降级原因；充足通过为空串。
 * @property nowMs 判定时刻（外部入参，本层不读系统钟）。
 */
data class RodSnapshot(
    val kind: RodKind,
    val width: Int,
    val rodLen: Int,
    val exposedEnd: Int,
    val remainder: Int,
    val needReplace: Boolean,
    val suggestedExposed: Int,
    val copyKey: String,
    val suggestions: List<String>,
    val reason: String,
    val nowMs: Long,
) {

    companion object {
        /** 空基线：未判定，归入 Short 占位，数值与文案留空。 */
        val Empty: RodSnapshot = RodSnapshot(
            kind = RodKind.Short,
            width = 0,
            rodLen = 0,
            exposedEnd = 0,
            remainder = 0,
            needReplace = true,
            suggestedExposed = 0,
            copyKey = "",
            suggestions = emptyList(),
            reason = "",
            nowMs = 0L,
        )
    }
}

/** 最近一次事件的处置标记。 */
enum class RodMark {
    /** 常规判定路径。 */
    OK,

    /** 终端驳回或数据缺失。 */
    INVALID,
}

/** 宿主显式四态封闭集合。 */
sealed interface RodHostState {

    /** 充足：余量在安全线以上。 */
    data class Ready(val snapshot: RodSnapshot) : RodHostState

    /** 偏紧：余量为正但低于安全线，提示更换预备。 */
    data class Degraded(val snapshot: RodSnapshot, val reason: String) : RodHostState

    /** 过短：余量为负，撑棒盖不住幅宽。 */
    data class Empty(val snapshot: RodSnapshot) : RodHostState

    /** 参数非法或数据缺失，终端语义。 */
    data class Failed(val snapshot: RodSnapshot, val reason: String) : RodHostState
}

/** 撑棒判定事件封闭集合；迁移规则收口在 [ScrollrodHost]。 */
sealed interface RodEvent {

    /** 提交一次撑棒判定；nowMs 由外部携带。 */
    data class Evaluate(
        val width: Int,
        val rodLen: Int,
        val exposedEnd: Int,
        val nowMs: Long,
    ) : RodEvent

    /** 数据缺失：直接进入 Failed 态。 */
    data class DataMissing(val reason: String) : RodEvent

    /** 全量复位：回到未判定基线；累计统计不清零。 */
    data object Reset : RodEvent
}
