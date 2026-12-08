package io.legado.app.core.host.slatbind

/**
 * 竹简编绳·束绳几何模型（纯 JVM 纯数据，全程整数；不持有平台事件类型）。
 *
 * 本包独立声明事件封闭集合、处置标记与四态面孔，不引用其他 host 包。
 * 主题：简数、简宽、绳数 → 每道绳穿行长度、总耗绳、依简高所需绳道数；
 * 数值一律 Int；时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 处置标记：初始占位 / 装配就绪 / 命中空态 / 非法入参 / 尺寸被钳制。 */
enum class SlatbindMark {
    PLAIN,
    READY,
    EMPTY,
    INVALID,
    CLAMPED,
}

/** 事件封闭集合：壳层把原始参数换算成事件，几何收口在 [SlatbindHost]。 */
sealed interface SlatbindEvent {

    /** 一次束绳装配：简数 count、简宽 width、简高 height、绳数 cords，nowMs 入参代替系统钟。 */
    data class Bind(
        val count: Int,
        val width: Int,
        val height: Int,
        val cords: Int,
        val nowMs: Long,
    ) : SlatbindEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : SlatbindEvent
}

/**
 * 束绳几何面孔（不可变，外部只读）。
 *
 * @property count 参与编绳的简数。
 * @property width 单片简宽（已钳制到合法区间）。
 * @property height 单片简高（已钳制到合法区间）。
 * @property cords 投入的绳数。
 * @property passLength 每道绳横向穿行长度 = 简数 × 简宽。
 * @property totalRope 总耗绳 = 穿行长度 × 绳数 + 每道系结余量 × 绳数。
 * @property cordsNeeded 依简高算出的需用绳道数（向上取整，至少一道）。
 * @property nowMs 入参携带的毫秒时刻，便于离线复算。
 */
data class SlatbindFace(
    val count: Int,
    val width: Int,
    val height: Int,
    val cords: Int,
    val passLength: Int,
    val totalRope: Int,
    val cordsNeeded: Int,
    val nowMs: Long,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 参数齐备，几何量已算出；
 * - [Degraded] 简宽或简高越界被钳制；
 * - [Empty] 简数为零，无可编之简；
 * - [Failed] 入参破坏状态不变量（负时刻 / 负数量 / 零宽零高 / 绳数非正）。
 */
sealed interface SlatbindStage {
    data object Ready : SlatbindStage
    data object Degraded : SlatbindStage
    data object Empty : SlatbindStage
    data object Failed : SlatbindStage
}
