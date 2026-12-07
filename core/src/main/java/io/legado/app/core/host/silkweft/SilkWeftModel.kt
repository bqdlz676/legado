package io.legado.app.core.host.silkweft

/**
 * 绢面纬线密度纯数据模型（纯 JVM 整数，东方美学·绢帛军图）。
 *
 * 本包收口纬线密度（根/尺）与幅长（尺）到纬线总根数、每厘根数、是否需加边；
 * 不持有 UI / 平台类型，不引用其他 host 包，时间一律由 nowMs 入参带入。
 */

/**
 * 纬线规格（不可变，外部只读）。
 *
 * @property density 纬线密度，单位根/尺；非负。
 * @property length 幅长，单位尺；非负。
 */
data class WeftSpec(
    val density: Int,
    val length: Int,
)

/**
 * 纬线计算快照（不可变，外部只读）。
 *
 * @property density 归一后的纬线密度。
 * @property length 归一后的幅长。
 * @property total 纬线总根数 = density × length。
 * @property perLi 每厘根数；1 尺 = 100 厘，perLi = density / 100。
 * @property perLiRemainder 每厘取整余数，= density % 100。
 * @property needSelvage 总根数过少或每厘无纬线即需加边。
 */
data class WeftState(
    val density: Int,
    val length: Int,
    val total: Int,
    val perLi: Int,
    val perLiRemainder: Int,
    val needSelvage: Boolean,
)

/** 事件封闭集合：纬线侧发动作，计算规则收口在 [SilkWeftHost]。 */
sealed interface SilkWeftEvent {
    /** 设织机规格；nowMs 为调用方带入的毫秒时间戳，Host 不取系统时钟。 */
    data class SetLoom(val spec: WeftSpec, val nowMs: Long) : SilkWeftEvent

    /** 复位到未设规格态；nowMs 同上。 */
    data class Reset(val nowMs: Long) : SilkWeftEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 非法输入 / 空态或 Failed 下被挡回。 */
enum class SilkWeftMark {
    PLAIN,
    CLAMPED,
    INVALID,
    REJECTED,
}

/** 宿主四态：Ready / Degraded（钳制过）/ Empty（密度或幅长为零）/ Failed（负输入）。 */
sealed interface SilkWeftStage {
    data object Ready : SilkWeftStage
    data object Degraded : SilkWeftStage
    data object Empty : SilkWeftStage
    data object Failed : SilkWeftStage
}
