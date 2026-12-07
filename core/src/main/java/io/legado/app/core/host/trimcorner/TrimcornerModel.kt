package io.legado.app.core.host.trimcorner

/**
 * 圆角裁边模型（纯 JVM 纯数据；本包独立声明输入、输出与状态，
 * 不引用其他 host 包，不持有任何 UI / 平台类型）。
 */

/**
 * 单角圆弧细分记录：半径、沿边增量与该角需要裁掉的弧段数。
 *
 * @property radius 圆角半径（越界时按半短边夹取后的值）。
 * @property increment 圆角沿两条邻边向内占用的宽度，等于半径。
 * @property segments 该角圆弧细分段数，半径为 0 时为 0。
 */
data class CornerArc(
    val radius: Int,
    val increment: Int,
    val segments: Int,
)

/**
 * 圆角探测只读结果：圆角增量、全页弧段总数、是否退化为直角与命中原因。
 *
 * @property radius 实际采用的圆角半径。
 * @property increment 圆角沿边内缩增量。
 * @property arcSegments 四个角合计需要裁掉的弧段数。
 * @property degenerates 半径为 0 时退化为直角。
 * @property reason 命中原因：ok / rightAngle / overflow / zeroPage / negative。
 * @property nowMs 探测时刻入参；本包不读系统钟，只原样留痕。
 */
data class TrimCornerOut(
    val radius: Int,
    val increment: Int,
    val arcSegments: Int,
    val degenerates: Boolean,
    val reason: String,
    val nowMs: Long,
)

/**
 * 圆角状态机输入事件封闭集合。
 *
 * 视觉层只把页宽、页高与圆角半径翻译成这些事件；弧段数口径收口在
 * [TrimcornerHost]，渲染层不得自行细分圆弧。
 */
sealed interface TrimCornerEvent {

    /** 上报一次圆角探测：页宽、页高、圆角半径、时刻。 */
    data class Probe(
        val pageWidth: Int,
        val pageHeight: Int,
        val radius: Int,
        val nowMs: Long,
    ) : TrimCornerEvent

    /** 复位：回到空闲初始态；累计统计不清零。 */
    data object Reset : TrimCornerEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class TrimCornerStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
