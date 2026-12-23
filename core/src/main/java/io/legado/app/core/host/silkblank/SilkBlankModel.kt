package io.legado.app.core.host.silkblank

/**
 * 绢面空态收口纯数据模型（纯 JVM 整数，东方美学·绢帛军图）。
 *
 * 本包收口幅宽为 0 / 密度为 0 / 幅长非法三种空态到文案键与建议；
 * 不持有 UI / 平台类型，不引用其他 host 包，时间一律由 nowMs 入参带入。
 */

/** 空态类别：无空态 / 幅宽为零 / 密度为零 / 幅长非法。 */
enum class BlankKind {
    NONE,
    ZERO_WIDTH,
    ZERO_DENSITY,
    ILLEGAL_LENGTH,
}

/**
 * 待查坯料参数（不可变，外部只读）。
 *
 * @property width 幅宽，单位寸；非负，0 命中幅宽空态。
 * @property density 密度，单位根/寸；非负，0 命中密度空态。
 * @property length 幅长，单位尺；≤0 命中幅长非法空态。
 */
data class BlankQuery(
    val width: Int,
    val density: Int,
    val length: Int,
)

/**
 * 空态判定快照（不可变，外部只读）。
 *
 * @property kind 命中的空态类别；无空态为 [BlankKind.NONE]。
 * @property copyKey 文案键；无空态为空串。
 * @property advice 建议键；无空态为空串。
 * @property width 回显幅宽。
 * @property density 回显密度。
 * @property length 回显幅长。
 */
data class BlankState(
    val kind: BlankKind,
    val copyKey: String,
    val advice: String,
    val width: Int,
    val density: Int,
    val length: Int,
)

/** 事件封闭集合：空态侧发动作，判定规则收口在 [SilkBlankHost]。 */
sealed interface SilkBlankEvent {
    /** 稽查坯料参数；nowMs 为调用方带入的毫秒时间戳，Host 不取系统时钟。 */
    data class Inspect(val query: BlankQuery, val nowMs: Long) : SilkBlankEvent

    /** 清空判定回到未稽查态；nowMs 同上。 */
    data class Clear(val nowMs: Long) : SilkBlankEvent
}

/** 本包内收口标记：常规接受 / 非法输入 / 空态或 Failed 下被挡回。 */
enum class SilkBlankMark {
    PLAIN,
    INVALID,
    REJECTED,
}

/** 宿主四态：Ready（参数齐备）/ Degraded（预留）/ Empty（命中空态）/ Failed（负输入）。 */
sealed interface SilkBlankStage {
    data object Ready : SilkBlankStage
    data object Degraded : SilkBlankStage
    data object Empty : SilkBlankStage
    data object Failed : SilkBlankStage
}
