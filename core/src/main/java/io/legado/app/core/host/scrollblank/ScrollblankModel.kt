package io.legado.app.core.host.scrollblank

/**
 * 卷轴空态判定模型（纯 JVM 纯数据，不持有 View / 平台类型）。
 *
 * 口径：三种空态各配固定文案键与内置建议——总长为 0、轴径非法、已展长超过总长；
 * 三项均不命中时为正常态。文案键稳定，视觉层按键取文案，本层不拼展示文案。
 *
 * 判定优先级：轴径非法 > 总长为 0 > 已展超总长 > 正常；高优先级命中后不再向下兜底。
 */

/** 空态类型：总长为 0 / 轴径非法 / 已展超总长 / 正常。 */
enum class BlankKind {
    /** 总长为 0：卷轴没有可展开内容。 */
    ZeroTotal,

    /** 轴径非法：轴径非正，无法换算圈数。 */
    AxleInvalid,

    /** 已展超总长：展开进度越过卷轴末端。 */
    OverUnrolled,

    /** 正常：参数自洽，有可展开内容。 */
    Normal,
}

/**
 * 一次空态判定的只读快照。
 *
 * @property kind 空态类型。
 * @property totalLen 卷轴总长（入参，整数）。
 * @property unrolledLen 已展开长度（入参，整数）。
 * @property axleDiameter 轴径（入参，整数）。
 * @property copyKey 文案资源键；正常态为空串。
 * @property suggestions 空态操作建议；正常态为空列表。
 * @property reason 拦截或降级原因；正常通过为空串。
 * @property nowMs 判定时刻（外部入参，本层不读系统钟）。
 */
data class BlankSnapshot(
    val kind: BlankKind,
    val totalLen: Long,
    val unrolledLen: Long,
    val axleDiameter: Int,
    val copyKey: String,
    val suggestions: List<String>,
    val reason: String,
    val nowMs: Long,
) {

    companion object {
        /** 空基线：未判定，归入 ZeroTotal 占位，文案与建议留空。 */
        val Empty: BlankSnapshot = BlankSnapshot(
            kind = BlankKind.ZeroTotal,
            totalLen = 0L,
            unrolledLen = 0L,
            axleDiameter = 0,
            copyKey = "",
            suggestions = emptyList(),
            reason = "",
            nowMs = 0L,
        )
    }
}

/** 最近一次事件的处置标记。 */
enum class BlankMark {
    /** 常规判定路径。 */
    OK,

    /** 终端驳回或数据缺失。 */
    INVALID,
}

/** 宿主显式四态封闭集合。 */
sealed interface BlankHostState {

    /** 正常：参数自洽，有可展开内容。 */
    data class Ready(val snapshot: BlankSnapshot) : BlankHostState

    /** 已展超总长：进度越过末端，建议回退校正。 */
    data class Degraded(val snapshot: BlankSnapshot, val reason: String) : BlankHostState

    /** 总长为 0：无内容可展开。 */
    data class Empty(val snapshot: BlankSnapshot) : BlankHostState

    /** 轴径非法或数据缺失，终端语义。 */
    data class Failed(val snapshot: BlankSnapshot, val reason: String) : BlankHostState
}

/** 空态判定事件封闭集合；迁移规则收口在 [ScrollblankHost]。 */
sealed interface BlankEvent {

    /** 提交一次空态判定；nowMs 由外部携带。 */
    data class Inspect(
        val totalLen: Long,
        val unrolledLen: Long,
        val axleDiameter: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 数据缺失：直接进入 Failed 态。 */
    data class DataMissing(val reason: String) : BlankEvent

    /** 全量复位：回到未判定基线；累计统计不清零。 */
    data object Reset : BlankEvent
}
