package io.legado.app.core.host.trimshadow

/**
 * 裁边投影模型（纯 JVM 纯数据；本包独立声明输入、输出与状态，
 * 不引用其他 host 包，不持有任何 UI / 平台类型）。
 */

/**
 * 单层阴影记录：层序号、横纵偏移与扩散宽度，全部为整数。
 *
 * @property index 层序号，从 1 起。
 * @property offsetX 横向偏移，等于裁边宽乘层序号。
 * @property offsetY 纵向偏移，等于裁边宽乘层序号。
 * @property spread 本层扩散宽度，等于裁边宽。
 */
data class ShadowLayer(
    val index: Int,
    val offsetX: Int,
    val offsetY: Int,
    val spread: Int,
)

/**
 * 投影探测只读结果：各层偏移、总投影宽、是否需要二次描边与命中原因。
 *
 * @property layers 自内向外的阴影层列表。
 * @property totalProjection 最外层偏移加扩散宽度，即总投影宽。
 * @property strokeNeeded 裁边过宽或层数过多时需要二次描边。
 * @property reason 命中原因：ok / layerOverflow / noLayer / negative。
 * @property nowMs 探测时刻入参；本包不读系统钟，只原样留痕。
 */
data class TrimShadowOut(
    val layers: List<ShadowLayer>,
    val totalProjection: Int,
    val strokeNeeded: Boolean,
    val reason: String,
    val nowMs: Long,
)

/**
 * 投影状态机输入事件封闭集合。
 *
 * 视觉层只把裁边宽与层数翻译成这些事件；层偏移口径收口在
 * [TrimshadowHost]，渲染层不得自行叠阴影。
 */
sealed interface TrimShadowEvent {

    /** 上报一次投影探测：裁边宽、阴影层数、时刻。 */
    data class Probe(
        val trim: Int,
        val layers: Int,
        val nowMs: Long,
    ) : TrimShadowEvent

    /** 复位：回到空闲初始态；累计统计不清零。 */
    data object Reset : TrimShadowEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class TrimShadowStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
