package io.legado.app.core.host.exploreform

/**
 * D21 发现页手卷六卡槽位模型：纯 JVM 纯整数，本包独立声明记录、事件、标记与四态，不引用其他 host 包。
 *
 * 口径：每卡 x 起点按 (卡宽 + 卡间距) 整格排；末卡右边缘、可视内卡数、是否需补骨架卡全部整数商推算，
 * 除法前先判卡宽与可视宽为零；结论字段非空，禁 null 兜底。
 */

/** 槽位归因：READY 排满；COUNT_ZERO 卡数为零；WIDTH_ZERO 卡宽为零；VISIBLE_ZERO 可视宽为零；NEED_FILLER 右侧余宽需补位；INVALID 入参非法。 */
enum class FormReason {
    READY,
    COUNT_ZERO,
    WIDTH_ZERO,
    VISIBLE_ZERO,
    NEED_FILLER,
    INVALID,
}

/**
 * 槽位排布结论（全部整数，禁 null 兜底）。
 *
 * @property reason 排布归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 槽位是否排满且无需补位。
 * @property cardCount 卡数（入参原值）。
 * @property cardWidth 卡宽（入参原值）。
 * @property cardGap 卡间距（入参原值）。
 * @property visibleWidth 可视宽（入参原值）。
 * @property step 单卡步进 = 卡宽 + 卡间距。
 * @property firstX 首卡 x 起点，恒为 0。
 * @property lastRightEdge 末卡右边缘 = (卡数-1) * 步进 + 卡宽。
 * @property trailingWidth 末卡右侧余宽 = 可视宽 - 末卡右边缘；≤0 记 0。
 * @property visibleCount 可视内卡数（左边缘落入可视宽内的卡）。
 * @property needFiller 末卡右侧余宽 > 0 时补骨架卡。
 * @property advisedFiller 建议补位骨架卡数；无需补位记 0。
 */
data class FormResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val cardCount: Int,
    val cardWidth: Int,
    val cardGap: Int,
    val visibleWidth: Int,
    val step: Int,
    val firstX: Int,
    val lastRightEdge: Int,
    val trailingWidth: Int,
    val visibleCount: Int,
    val needFiller: Boolean,
    val advisedFiller: Int,
)

/** 事件封闭集合：壳层发动作，槽位规则收口在 [ExploreformHost]。 */
sealed interface FormEvent {

    /** 按卡数、卡宽、卡间距、可视宽排槽；负值落 Failed，零值落 Empty，右侧余宽 >0 落 Degraded。 */
    data class Inspect(
        val cardCount: Int,
        val cardWidth: Int,
        val cardGap: Int,
        val visibleWidth: Int,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空排布结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 处置标记：READY 排满；COUNT_ZERO 卡数为零；WIDTH_ZERO 卡宽为零；VISIBLE_ZERO 可视宽为零；NEED_FILLER 需补位；INVALID 非法。 */
enum class FormMark {
    READY,
    COUNT_ZERO,
    WIDTH_ZERO,
    VISIBLE_ZERO,
    NEED_FILLER,
    INVALID,
}

/** 宿主显式四态：Ready 排满；Degraded 需补骨架卡；Empty 零值占位；Failed 入参非法。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Degraded : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}
