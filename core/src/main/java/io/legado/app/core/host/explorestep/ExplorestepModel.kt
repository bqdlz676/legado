package io.legado.app.core.host.explorestep

/**
 * D21 发现页手卷步进模型：纯 JVM 纯整数，本包独立声明记录、事件、标记与四态，不引用其他 host 包。
 *
 * 口径：新偏移夹在 0..(内容总宽-可视宽)；内容宽不足三屏时按三屏铺底以支撑无限右划；
 * 全部整数商与整数位移，除零先判可视宽；结论字段非空，禁 null 兜底。
 */

/** 步进归因：READY 常规；PADDED 内容不足三屏铺底；AT_BOTTOM 已触底；VISIBLE_ZERO 可视宽为零；CONTENT_ZERO 内容宽为零；INVALID 入参非法。 */
enum class StepReason {
    READY,
    PADDED,
    AT_BOTTOM,
    VISIBLE_ZERO,
    CONTENT_ZERO,
    INVALID,
}

/**
 * 手卷步进结论（全部整数，禁 null 兜底）。
 *
 * @property reason 步进归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 偏移是否落在合法区间内。
 * @property offset 当前偏移（入参原值）。
 * @property dragDelta 拖动位移（入参原值，可负）。
 * @property contentWidth 内容总宽（入参原值）。
 * @property visibleWidth 可视宽（入参原值）。
 * @property rawOffset 拖动后未夹紧的原始偏移。
 * @property newOffset 夹紧后的新偏移。
 * @property maxOffset 可滑上限 = 内容总宽 - 可视宽；内容短于可视宽记 0。
 * @property trailing 距底部余量 = maxOffset - newOffset。
 * @property reachedBottom 是否触底（上限 >0 且新偏移等于上限）。
 * @property infiniteRight 是否可无限右划（内容宽不足三屏时铺底兜底）。
 * @property paddedContentWidth 铺底后内容宽 = max(内容宽, 三屏可视宽)。
 * @property padScreens 铺底屏数，常量 3。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val offset: Int,
    val dragDelta: Int,
    val contentWidth: Int,
    val visibleWidth: Int,
    val rawOffset: Int,
    val newOffset: Int,
    val maxOffset: Int,
    val trailing: Int,
    val reachedBottom: Boolean,
    val infiniteRight: Boolean,
    val paddedContentWidth: Int,
    val padScreens: Int,
)

/** 事件封闭集合：壳层发动作，步进规则收口在 [ExplorestepHost]。 */
sealed interface StepEvent {

    /** 按当前偏移、拖动位移、内容总宽、可视宽算新偏移；负值落 Failed，零宽落 Empty，铺底落 Degraded。 */
    data class Probe(
        val offset: Int,
        val dragDelta: Int,
        val contentWidth: Int,
        val visibleWidth: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空步进结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 处置标记：READY 常规；PADDED 三屏铺底；AT_BOTTOM 触底；VISIBLE_ZERO 可视宽为零；CONTENT_ZERO 内容宽为零；INVALID 非法。 */
enum class StepMark {
    READY,
    PADDED,
    AT_BOTTOM,
    VISIBLE_ZERO,
    CONTENT_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 常规或触底；Degraded 内容不足铺底；Empty 零宽占位；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
