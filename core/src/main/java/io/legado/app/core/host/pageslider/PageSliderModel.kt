package io.legado.app.core.host.pageslider

/**
 * 页码滑条状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 事件、标记与四态枚举，不引用同批另外两包（readingfontwizard / dictwordcard）。
 */

/**
 * 滑条快照（不可变，外部只读）。
 *
 * @property value 当前对齐后的取值，恒 ∈ [min, max]。
 * @property min 取值下界；未设范围时回落为 [DEFAULT_MIN]。
 * @property max 取值上界；未设范围时回落为 [DEFAULT_MAX]。
 * @property step 步长，恒 ≥ [DEFAULT_STEP]。
 * @property dragging 是否正在拖拽。
 */
data class SliderState(
    val value: Int,
    val min: Int,
    val max: Int,
    val step: Int,
    val dragging: Boolean,
)

/** 事件封闭集合：视觉侧发动作，迁移规则收口在 [PageSliderHost]。 */
sealed interface PageSliderEvent {

    /** 设定取值区间与步长；min / max / step 任一非法时由宿主回落默认值并计 invalid。 */
    data class SetRange(val min: Int, val max: Int, val step: Int) : PageSliderEvent

    /** 直接取值：先钳到 [min, max]，再向下对齐到 step 倍数。 */
    data class Seek(val value: Int) : PageSliderEvent

    /** 按方向步进；dir 正数向上、负数向下，0 视为无方向。 */
    data class Nudge(val dir: Int) : PageSliderEvent

    /** 开始拖拽。 */
    data object BeginDrag : PageSliderEvent

    /** 结束拖拽。 */
    data object EndDrag : PageSliderEvent

    /** 回到初始空范围快照；累计统计不清零。 */
    data object Reset : PageSliderEvent
}

/**
 * 本包内收口标记。[PLAIN] 常规；[INVALID] 区间或步长非法被回落；[CLAMPED] 取值越界被钳；
 * [SNAPPED] 取值被对齐到步长倍数；[REJECTED] 事件在当前态被拒（边界步进 / 拖拽中步进）。
 */
enum class PageSliderMark {
    PLAIN,
    INVALID,
    CLAMPED,
    SNAPPED,
    REJECTED,
}

/** 宿主四态：Ready / Degraded（存在 invalid / snapped / clamped）/ Empty（未设范围）/ Failed（预留）。 */
enum class PageSliderStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
