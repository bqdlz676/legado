package io.legado.app.core.host.slatblank

/**
 * 竹简编绳·空态模型（纯 JVM 纯数据，全程整数；不持有平台事件类型）。
 *
 * 本包独立声明空态分区、面孔与事件封闭集合，不引用其他 host 包。
 * 主题：简数为零 / 简宽非法 / 绳数为零三种空态，各给稳定文案键与处置建议；
 * 数值一律 Int；时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 空态分区：简数为零 / 简宽非法 / 绳数为零 / 参数齐备无空态。 */
enum class BlankCase {
    COUNT_ZERO,
    WIDTH_INVALID,
    CORD_ZERO,
    NONE,
}

/** 处置标记：初始占位 / 参数齐备 / 空态提示 / 非法入参 / 尺寸超宽降级。 */
enum class SlatblankMark {
    PLAIN,
    READY,
    EMPTY,
    INVALID,
    DEGRADED,
}

/** 事件封闭集合：壳层把原始参数换算成事件，空态收口在 [SlatblankHost]。 */
sealed interface SlatblankEvent {

    /** 一次空态排查：简数 count、简宽 width、绳数 cords，nowMs 入参代替系统钟。 */
    data class Inspect(
        val count: Int,
        val width: Int,
        val cords: Int,
        val nowMs: Long,
    ) : SlatblankEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : SlatblankEvent
}

/**
 * 空态提示面孔（不可变，外部只读）。
 *
 * @property case 命中的空态分区；[BlankCase.NONE] 表示参数齐备。
 * @property messageKey 文案键，壳层只做翻译，不自行判断。
 * @property adviceKey 处置建议键。
 * @property actionable 建议是否可直接执行。
 * @property nowMs 入参携带的毫秒时刻，便于离线复算。
 */
data class SlatblankFace(
    val case: BlankCase,
    val messageKey: String,
    val adviceKey: String,
    val actionable: Boolean,
    val nowMs: Long,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 参数齐备，未命中任何空态；
 * - [Degraded] 简宽超上限，建议拆分编绳；
 * - [Empty] 命中三种空态之一；
 * - [Failed] 负时刻或负数量等破坏不变量的入参。
 */
sealed interface SlatblankStage {
    data object Ready : SlatblankStage
    data object Degraded : SlatblankStage
    data object Empty : SlatblankStage
    data object Failed : SlatblankStage
}
