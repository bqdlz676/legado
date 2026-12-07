package io.legado.app.core.host.flingblank

/**
 * 滚动空态判定模型（纯 JVM 纯数据，不持有 View / 平台类型）。
 *
 * 口径：三种空态各配固定文案键与内置建议——内容不足一屏、速度为 0、参数非法；
 * 有可滚动内容且速度非 0 时为正常态。文案键稳定，视觉层按键取文案，本层不拼展示文案。
 *
 * 判定优先级：参数非法 > 内容不足一屏 > 速度为 0 > 正常；高优先级命中后不再向下兜底。
 */

/** 空态类型：内容不足一屏 / 速度为 0 / 参数非法 / 正常。 */
enum class BlankKind {
    /** 内容高度不超过视口高度，无滚动余量。 */
    TooShort,

    /** 内容可滚动，但当前速度为 0，惯性未起。 */
    ZeroVelocity,

    /** 尺寸参数非法，无法判定边界。 */
    Invalid,

    /** 正常：可滚动且速度非 0。 */
    Normal,
}

/**
 * 一次空态判定的只读快照。
 *
 * @property kind 空态类型。
 * @property copyKey 文案资源键；正常态为空串。
 * @property suggestions 空态操作建议；正常态为空列表。
 * @property reason 拦截或降级原因；正常通过为空串。
 * @property nowMs 判定时刻（外部入参，本层不读系统钟）。
 */
data class BlankSnapshot(
    val kind: BlankKind,
    val copyKey: String,
    val suggestions: List<String>,
    val reason: String,
    val nowMs: Long,
) {

    companion object {
        /** 空基线：未判定，归入 TooShort 占位，文案与建议留空。 */
        val Empty: BlankSnapshot = BlankSnapshot(
            kind = BlankKind.TooShort,
            copyKey = "",
            suggestions = emptyList(),
            reason = "",
            nowMs = 0L,
        )
    }
}

/** 最近一次事件的处置标记。 */
enum class FlingBlankMark {
    /** 常规判定路径。 */
    OK,

    /** 终端驳回或数据缺失。 */
    INVALID,
}

/** 宿主显式四态封闭集合。 */
sealed interface BlankHostState {

    /** 正常：可滚动且速度非 0。 */
    data class Ready(val snapshot: BlankSnapshot) : BlankHostState

    /** 速度为 0：列表可展示，但惯性未起。 */
    data class Degraded(val snapshot: BlankSnapshot, val reason: String) : BlankHostState

    /** 内容不足一屏：无滚动余量。 */
    data class Empty(val snapshot: BlankSnapshot) : BlankHostState

    /** 参数非法或数据缺失，终端语义。 */
    data class Failed(val snapshot: BlankSnapshot, val reason: String) : BlankHostState
}

/** 空态判定事件封闭集合；迁移规则收口在 [FlingblankHost]。 */
sealed interface BlankEvent {

    /** 提交一次空态判定；nowMs 由外部携带。 */
    data class Evaluate(
        val contentHeight: Long,
        val viewportHeight: Long,
        val velocityPxS: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 数据缺失：直接进入 Failed 态。 */
    data class DataMissing(val reason: String) : BlankEvent

    /** 全量复位：回到未判定基线；累计统计不清零。 */
    data object Reset : BlankEvent
}
