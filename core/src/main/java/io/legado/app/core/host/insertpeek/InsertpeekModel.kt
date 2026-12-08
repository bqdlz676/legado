package io.legado.app.core.host.insertpeek

/**
 * 露出角热区模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立
 * 声明自己的输入、输出与事件，不引用其他 host 包）。
 *
 * 命中判定全部为整数区间比较：可点区域为从露出角原点起的矩形，横边取
 * 夹页伸出量，竖边取角高；热区放大只对照最小可点宽高。
 */

/**
 * 露出角探测只读结果：可点区域宽高、是否命中、是否需要放大热区。
 *
 * @property regionW 可点区域横宽（取夹页伸出量）。
 * @property regionH 可点区域竖高（取角高）。
 * @property hit 触点是否落在可点区域内（左闭右开）。
 * @property needEnlarge 区域宽或高低于最小可点尺寸时为真。
 * @property nowMs 回执时刻入参；本包不读系统钟，只原样留痕。
 */
data class PeekOut(
    val regionW: Int,
    val regionH: Int,
    val hit: Boolean,
    val needEnlarge: Boolean,
    val nowMs: Long,
)

/**
 * 露出角探测状态机输入事件封闭集合。
 *
 * 视觉层只把伸出量、角高、触点坐标与最小可点尺寸翻译成这些事件；命中口径
 * 与热区放大判定收口在 [InsertpeekHost]，渲染层不得自行扩热区。
 */
sealed interface PeekEvent {

    /** 上报一次露出角探测：伸出量、角高、触点坐标、最小可点宽高。 */
    data class Probe(
        val protrude: Int,
        val cornerHeight: Int,
        val tapX: Int,
        val tapY: Int,
        val minTapW: Int,
        val minTapH: Int,
        val nowMs: Long,
    ) : PeekEvent

    /** 复位：回到空闲初始态；累计统计不清零。 */
    data object Reset : PeekEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class PeekStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
