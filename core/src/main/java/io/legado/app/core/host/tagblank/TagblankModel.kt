package io.legado.app.core.host.tagblank

/**
 * 便签空态 · 纯整数模型（为什么这样做：把条长为零、字高非法、粘力为零三种空态分别收口到
 * 文案键与建议键，壳层只翻译不判分支；适用条件：纯 JVM 调度层，不持有画布与平台类型，
 * 本包与其他 host 子包互不 import）。
 *
 * 口径：诊断入参三个整数加时间戳；空态按条长 → 字高 → 粘力的优先级判定，
 * 同一空态连续复现达到阈值转 Degraded，提示反复出现需人工介入。
 */

/** 空态类别：条长为零 / 字高非法 / 粘力为零 / 无空态。 */
enum class BlankKind {
    StripZero,
    HeightInvalid,
    AdhesionZero,
    None,
}

/**
 * 空态快照（不可变，外部只读）。
 *
 * @property kind 空态类别；@property copyKey 文案键。
 * @property suggestion 建议键；@property reportCount 该类空态连续上报次数。
 * @property nowMs 接线侧时间戳，宿主不取系统钟。
 */
data class BlankSnapshot(
    val kind: BlankKind,
    val copyKey: String,
    val suggestion: String,
    val reportCount: Int,
    val nowMs: Long,
)

/** 事件封闭集合：携入三项规格做诊断 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface BlankEvent {

    /** 携入条长 stripLength、字高 charHeight、粘力 adhesion；nowMs 仅打点不参与判定。 */
    data class Diagnose(
        val stripLength: Int,
        val charHeight: Int,
        val adhesion: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位到无空态；累计统计不清零。 */
    data object Reset : BlankEvent
}

/** 本包内收口标记：正常 / 空态上报 / 反复出现 / 空态拒入 / 幂等 / 非法输入 / 复位。 */
enum class BlankMark {

    /** 三项规格齐全，无空态。 */
    OK,

    /** 首次或再次上报某类空态。 */
    REPORT,

    /** 同一空态连续复现达阈值，转降级关注。 */
    RECURRING,

    /** 尚无诊断信息，动作落空态。 */
    EMPTY,

    /** Failed 或空态下被挡回的动作。 */
    REJECTED,

    /** 连续相同输入，状态未改。 */
    IDEMPOTENT,

    /** 非法整数输入进 Failed。 */
    INVALID,

    /** 复位事件。 */
    RESET,
}

/** 宿主四态：Ready（无空态）/ Degraded（空态反复出现）/ Empty（已上报空态）/ Failed（非法输入）。 */
enum class BlankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
