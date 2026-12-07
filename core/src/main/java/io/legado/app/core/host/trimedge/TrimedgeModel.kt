package io.legado.app.core.host.trimedge

/**
 * 纸张裁边模型（纯 JVM 纯数据；本包独立声明输入、输出与状态，
 * 不引用其他 host 包，不持有任何 UI / 平台类型）。
 */

/**
 * 版心矩形：左上与右下整数坐标，全部来自裁边宽与页宽高的整数加减。
 *
 * @property left 版心左边距坐标。
 * @property top 版心上边距坐标。
 * @property right 版心右边距坐标。
 * @property bottom 版心下边距坐标。
 */
data class TrimEdgeRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

/**
 * 裁边探测只读结果：版心矩形、四边留白、版心宽高、是否过窄与命中原因。
 *
 * @property rect 版心矩形坐标。
 * @property marginLeft 左边留白，等于裁边宽。
 * @property marginTop 上边留白，等于裁边宽。
 * @property marginRight 右边留白，等于页宽减版心右坐标。
 * @property marginBottom 下边留白，等于页高减版心底坐标。
 * @property contentWidth 版心宽，页宽减两倍裁边宽。
 * @property contentHeight 版心高，页高减两倍裁边宽。
 * @property tooNarrow 版心宽是否小于 [TOO_NARROW_LIMIT]。
 * @property reason 命中原因：ok / narrow / overflow / zeroPage / negative。
 * @property nowMs 探测时刻入参；本包不读系统钟，只原样留痕。
 */
data class TrimEdgeOut(
    val rect: TrimEdgeRect,
    val marginLeft: Int,
    val marginTop: Int,
    val marginRight: Int,
    val marginBottom: Int,
    val contentWidth: Int,
    val contentHeight: Int,
    val tooNarrow: Boolean,
    val reason: String,
    val nowMs: Long,
)

/**
 * 裁边状态机输入事件封闭集合。
 *
 * 视觉层只把页宽、页高与裁边宽翻译成这些事件；判定口径收口在
 * [TrimedgeHost]，渲染层不得自行推算版心。
 */
sealed interface TrimEdgeEvent {

    /** 上报一次裁边探测：页宽、页高、裁边宽、时刻。 */
    data class Probe(
        val pageWidth: Int,
        val pageHeight: Int,
        val trim: Int,
        val nowMs: Long,
    ) : TrimEdgeEvent

    /** 复位：回到空闲初始态；累计统计不清零。 */
    data object Reset : TrimEdgeEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class TrimEdgeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
