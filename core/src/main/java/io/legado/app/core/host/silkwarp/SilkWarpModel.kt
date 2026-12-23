package io.legado.app.core.host.silkwarp

/**
 * 绢面经线密度纯数据模型（纯 JVM 整数，东方美学·绢帛军图）。
 *
 * 本包收口经线密度（根/寸）与幅宽（寸）到经线总根数、末根余量、是否需补根；
 * 不持有 UI / 平台类型，不引用其他 host 包，时间一律由 nowMs 入参带入。
 */

/**
 * 经线规格（不可变，外部只读）。
 *
 * @property density 经线密度，单位根/寸；非负。
 * @property width 幅宽，单位寸；非负。
 */
data class WarpSpec(
    val density: Int,
    val width: Int,
)

/**
 * 经线计算快照（不可变，外部只读）。
 *
 * @property density 归一后的经线密度。
 * @property width 归一后的幅宽。
 * @property total 经线总根数 = density × width。
 * @property spacing 根距，单位分（1 寸 = 10 分），density 为正时方可计算。
 * @property tailRemainder 末根余量，单位分；排满总根数后的幅宽余数。
 * @property needSupplement 末根余量达半根距以上即需补根压边。
 */
data class WarpState(
    val density: Int,
    val width: Int,
    val total: Int,
    val spacing: Int,
    val tailRemainder: Int,
    val needSupplement: Boolean,
)

/** 事件封闭集合：经线侧发动作，计算规则收口在 [SilkWarpHost]。 */
sealed interface SilkWarpEvent {
    /** 设织机规格；nowMs 为调用方带入的毫秒时间戳，Host 不取系统时钟。 */
    data class SetLoom(val spec: WarpSpec, val nowMs: Long) : SilkWarpEvent

    /** 复位到未设规格态；nowMs 同上。 */
    data class Reset(val nowMs: Long) : SilkWarpEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 非法输入 / 空态或 Failed 下被挡回。 */
enum class SilkWarpMark {
    PLAIN,
    CLAMPED,
    INVALID,
    REJECTED,
}

/** 宿主四态：Ready / Degraded（钳制过）/ Empty（密度或幅宽为零）/ Failed（负输入）。 */
sealed interface SilkWarpStage {
    data object Ready : SilkWarpStage
    data object Degraded : SilkWarpStage
    data object Empty : SilkWarpStage
    data object Failed : SilkWarpStage
}
