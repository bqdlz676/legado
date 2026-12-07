package io.legado.app.core.host.scrollsway

/**
 * 卷轴摆动阻尼模型（纯 JVM 纯数据，不持有 View / 平台类型）。
 *
 * 口径：以展开速度与阻尼（均 0–1000）两个整数输入，推出当前速度、是否过冲（阈速 800）、
 * 回弹帧数。阻尼按保留系数折算：当前速度 = 速度 × (1000 - 阻尼) / 1000。
 * 全部运算只走整数，除法前先判零。
 *
 * 判定优先级：参数非法 > 静止 > 过冲 > 平稳；高优先级命中后不再向下兜底。
 */

/** 摆动状态类型：平稳 / 过冲 / 静止 / 参数非法。 */
enum class SwayKind {
    /** 平稳：当前速度未过阈。 */
    Ready,

    /** 过冲：当前速度越过阈速，需要回弹校正。 */
    Overshoot,

    /** 静止：当前速度为零，惯性未起。 */
    Still,

    /** 参数非法：速度或阻尼超出 0–1000 量程。 */
    Invalid,
}

/**
 * 一次摆动判定的只读快照。
 *
 * @property kind 状态类型。
 * @property speed 展开速度（入参，0–1000）。
 * @property damping 阻尼（入参，0–1000）。
 * @property retained 阻尼保留系数 = 1000 - 阻尼。
 * @property currentSpeed 折算后的当前速度（0–1000 整数）。
 * @property overshoot 是否越过阈速。
 * @property reboundFrames 回弹帧数；未过冲为 0。
 * @property copyKey 文案资源键；平稳态为空串。
 * @property suggestions 操作建议；平稳态为空列表。
 * @property reason 拦截或降级原因；平稳通过为空串。
 * @property nowMs 判定时刻（外部入参，本层不读系统钟）。
 */
data class SwaySnapshot(
    val kind: SwayKind,
    val speed: Int,
    val damping: Int,
    val retained: Int,
    val currentSpeed: Int,
    val overshoot: Boolean,
    val reboundFrames: Int,
    val copyKey: String,
    val suggestions: List<String>,
    val reason: String,
    val nowMs: Long,
) {

    companion object {
        /** 空基线：未判定，归入 Still 占位，数值与文案留空。 */
        val Empty: SwaySnapshot = SwaySnapshot(
            kind = SwayKind.Still,
            speed = 0,
            damping = 0,
            retained = 0,
            currentSpeed = 0,
            overshoot = false,
            reboundFrames = 0,
            copyKey = "",
            suggestions = emptyList(),
            reason = "",
            nowMs = 0L,
        )
    }
}

/** 最近一次事件的处置标记。 */
enum class SwayMark {
    /** 常规判定路径。 */
    OK,

    /** 终端驳回或数据缺失。 */
    INVALID,
}

/** 宿主显式四态封闭集合。 */
sealed interface SwayHostState {

    /** 平稳：当前速度未过阈。 */
    data class Ready(val snapshot: SwaySnapshot) : SwayHostState

    /** 过冲：越过阈速，携带回弹帧数校正。 */
    data class Degraded(val snapshot: SwaySnapshot, val reason: String) : SwayHostState

    /** 静止：当前速度为零。 */
    data class Empty(val snapshot: SwaySnapshot) : SwayHostState

    /** 参数非法或数据缺失，终端语义。 */
    data class Failed(val snapshot: SwaySnapshot, val reason: String) : SwayHostState
}

/** 摆动判定事件封闭集合；迁移规则收口在 [ScrollswayHost]。 */
sealed interface SwayEvent {

    /** 提交一次摆动判定；nowMs 由外部携带。 */
    data class Evaluate(
        val speed: Int,
        val damping: Int,
        val nowMs: Long,
    ) : SwayEvent

    /** 数据缺失：直接进入 Failed 态。 */
    data class DataMissing(val reason: String) : SwayEvent

    /** 全量复位：回到未判定基线；累计统计不清零。 */
    data object Reset : SwayEvent
}
