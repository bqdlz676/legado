package io.legado.app.core.host.gestureedge2

/**
 * 边缘手势判定模型（纯 JVM 纯数据，不持有 View / 平台类型）。
 * 本包独立声明命中边、状态快照、事件封闭集合与标记，不引用其他 host 包。
 *
 * 判定口径（阈值全部由宿主入参，全程整数运算）：
 * - 起点到画布左 / 右 / 上 / 下四边的距离取最近边；
 * - 最近边距离 ≤ 边缘阈值记命中；拖拽比例沿边法线向内折算 0–1000；
 * - 画布尺寸非正、坐标越界、阈值为负一律落 Failed，不抛异常、不用 null 兜底。
 */

/** 命中的画布边；NONE 表示四边均未命中或无样本。 */
enum class Edge2Side {
    LEFT,
    RIGHT,
    TOP,
    BOTTOM,
    NONE,
}

/**
 * 一次边缘判定的不可变快照（外部只读）。
 *
 * @property side 最近 / 命中边。
 * @property hit 是否落在边缘阈值内。
 * @property insetPx 起点到命中边的内距（px，恒 ≥ 0）。
 * @property dragRatio 沿边法线向内的拖拽比例（0–1000，整数）。
 * @property reason 拒收或降级原因；正常通过为空串。
 */
data class Edge2State(
    val side: Edge2Side,
    val hit: Boolean,
    val insetPx: Int,
    val dragRatio: Int,
    val reason: String,
)

/** 事件处置标记：PLAIN 命中；NEAR_MISS 未命中；INVALID 非法入参。 */
enum class Edge2Mark {
    PLAIN,
    NEAR_MISS,
    INVALID,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class Edge2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 状态机输入事件封闭集合。视觉层只把触摸轨迹与版面尺寸翻译成这些事件；
 * 阈值与判定规则全部收口在 [Gestureedge2Host]，外部不得就地改判。
 */
sealed interface Edge2Event {

    /** 一次边缘探测：起止坐标与画布宽高（px）均由外部入参。 */
    data class Observe(
        val startX: Int,
        val startY: Int,
        val endX: Int,
        val endY: Int,
        val canvasW: Int,
        val canvasH: Int,
    ) : Edge2Event

    /** 复位：回到无样本初始态；累计统计不清零。 */
    data object Reset : Edge2Event
}
