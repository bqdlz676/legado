package io.legado.app.core.host.pressblank

/**
 * 无命中装配模型（纯 JVM 纯数据，整数几何；不持有平台事件类型）。
 *
 * 本包独立声明分区、提示面孔与事件封闭集合，不引用其他 host 包。
 * 主题：落点落在空白 / 页边 / 纯装饰区时，给文案键与可读提示；越界单独成态。
 * 坐标、尺寸、带宽一律 Int；时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 无命中分区：正文空白间隙 / 页边留白带 / 标题装饰带 / 可视区之外。 */
enum class PressblankZone {
    BLANK_BODY,
    EDGE_BAND,
    DECOR_BAND,
    OUT_OF_BOUNDS,
}

/** 一张无命中提示面孔（不可变，外部只读）。 */
data class PressblankHint(
    val zone: PressblankZone,
    val copyKey: String,
    val prompt: String,
    val actionable: Boolean,
)

/** 事件封闭集合：壳层把原始落点换算成事件，迁移收口在 [PressblankHost]。 */
sealed interface PressblankEvent {

    /** 一次落点探测：坐标、可视区尺寸、页边带宽、上下装饰带高度，nowMs 入参代替系统钟。 */
    data class Probe(
        val x: Int,
        val y: Int,
        val width: Int,
        val height: Int,
        val edgePx: Int,
        val decorTopPx: Int,
        val decorBottomPx: Int,
        val nowMs: Long,
    ) : PressblankEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : PressblankEvent
}

/** 最近一条事件处置标记。 */
enum class PressblankMark {
    PLAIN,
    BLANK,
    EDGE,
    DECOR,
    MISS,
    INVALID,
}

/**
 * 宿主显式四态。
 *
 * - [Ready] 装配出可用的无命中提示；
 * - [Degraded] 出现过边缘 / 装饰区损耗；
 * - [Empty] 尚无探测样本；
 * - [Failed] 状态不变量被破坏（非法入参）。
 */
enum class PressblankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
