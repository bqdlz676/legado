package io.legado.app.core.host.grainblank

/**
 * 纸面压纹·空态模型（纯 JVM 纯数据，全程整数；不持有平台事件类型）。
 *
 * 本包独立声明空态分区、面孔与事件封闭集合，不引用其他 host 包。
 * 主题：波长为零 / 压力为零 / 纸厚非法三种空态，各给稳定文案键与处置建议；
 * 数值一律 Int；时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 空态分区：波长为零 / 压力为零 / 纸厚非法 / 参数齐备无空态。 */
enum class BlankCase {
    WAVELENGTH_ZERO,
    PRESSURE_ZERO,
    THICKNESS_ILLEGAL,
    NONE,
}

/** 空态处置标记：初始占位 / 参数齐备 / 空态提示 / 非法入参。 */
enum class GrainblankMark {
    PLAIN,
    READY,
    EMPTY,
    INVALID,
}

/** 事件封闭集合：壳层把原始参数换算成事件，迁移收口在 [GrainblankHost]。 */
sealed interface GrainblankEvent {

    /** 一次空态排查：波长、压力、纸厚，nowMs 入参代替系统钟。 */
    data class Inspect(
        val wavelength: Int,
        val pressure: Int,
        val thickness: Int,
        val nowMs: Long,
    ) : GrainblankEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : GrainblankEvent
}

/** 一张空态提示面孔（不可变，外部只读）。 */
data class GrainblankFace(
    val case: BlankCase,
    val copyKey: String,
    val suggestion: String,
    val actionable: Boolean,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 参数齐备，未命中任何空态；
 * - [Degraded] 预留位：本包当前不产生降级面孔；
 * - [Empty] 命中三种空态之一；
 * - [Failed] 入参破坏状态不变量（负波长 / 负压力 / 负时刻）。
 */
sealed interface GrainblankStage {
    data object Ready : GrainblankStage
    data object Degraded : GrainblankStage
    data object Empty : GrainblankStage
    data object Failed : GrainblankStage
}
