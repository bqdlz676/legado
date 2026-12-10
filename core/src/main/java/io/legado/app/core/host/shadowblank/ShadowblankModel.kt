package io.legado.app.core.host.shadowblank

/**
 * 书页阴影空态契约：收口层深非法、页宽为 0、光照方向缺失三种空态，
 * 给出文案键与处置建议；纯 JVM 整数内核，不持有 UI / 平台类型；
 * 本包与其他 host 子目录互不 import。
 */

/** 空态类别：层深非法 / 页宽为零 / 光照方向缺失。 */
enum class BlankKind {
    DepthIllegal,
    PageWidthZero,
    DirectionMissing,
}

/**
 * 单条空态记录（不可变，外部只读）。
 *
 * @property kind 空态类别。
 * @property textKey 文案键，供文案层取词。
 * @property suggestion 处置建议（占位文案，不做展示渲染）。
 * @property nowMs 上报时刻的调用方时间戳。
 */
data class BlankEntry(
    val kind: BlankKind,
    val textKey: String,
    val suggestion: String,
    val nowMs: Long,
)

/**
 * 空态快照（不可变，外部只读）。
 *
 * @property entries 当前空态记录，按上报时间升序。
 * @property active 是否存在有效空态记录。
 * @property lastMs 最近一次事件的调用方时间戳。
 */
data class BlankState(
    val entries: List<BlankEntry>,
    val active: Boolean,
    val lastMs: Long,
)

/** 事件封闭集合：上报空态、清空空态、复位；迁移规则收口在 [ShadowblankHost]。 */
sealed interface BlankEvent {
    /** 上报一种空态类别。 */
    data class Report(val kind: BlankKind, val nowMs: Long) : BlankEvent

    /** 清空当前全部空态记录。 */
    data class Clear(val nowMs: Long) : BlankEvent

    /** 复位到无记录初始态。 */
    data class Reset(val nowMs: Long) : BlankEvent
}

/** 处置标记：常规 / 同类重复上报 / 已清空 / 非法时间戳。 */
enum class BlankMark {
    PLAIN,

    /** 同一类别再次上报，仅刷新时间戳。 */
    REPEAT,

    /** 空态记录被清空。 */
    CLEARED,

    /** 条目未通过校验被拒收；计入 rejectedCount，区别于非法入参。 */
    REJECTED,

    /** 时间戳为负，状态机进 Failed。 */
    INVALID,

    /** 本次上报被拒，未计入有效记录。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded / Empty / Failed，禁止 null 兜底。 */
enum class BlankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
