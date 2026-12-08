package io.legado.app.core.host.medgepierce

/**
 * 装订孔位排布模型（纯 JVM 纯数据；本包独立声明输入、输出与状态，
 * 不引用其他 host 包，不持有任何 UI / 平台类型）。
 */

/**
 * 孔位排布只读结果。
 *
 * @property positions 每孔纵向坐标（自上而下，整数像素，含顶边距与底边距）。
 * @property spacing 相邻两孔纵向间距；单孔时为 0。
 * @property needExtraHole 依总宽判定是否需加孔。
 * @property perHoleWidth 单孔承担的总宽（总宽除以孔数，整数向下取整）。
 * @property reason ok / overflow / zero / negative。
 * @property nowMs 探测时刻入参；本包不读系统钟，只原样留痕。
 */
data class MedgepierceOut(
    val positions: List<Int>,
    val spacing: Int,
    val needExtraHole: Boolean,
    val perHoleWidth: Int,
    val reason: String,
    val nowMs: Long,
)

/** 孔位排布状态机输入事件封闭集合。 */
sealed interface MedgepierceEvent {

    /** 上报一次孔位排布：孔数、页高、总宽、时刻。 */
    data class Probe(
        val holeCount: Int,
        val pageHeight: Int,
        val totalWidth: Int,
        val nowMs: Long,
    ) : MedgepierceEvent

    /** 复位：回到空闲初始态；累计统计不清零。 */
    data object Reset : MedgepierceEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
sealed interface MedgepierceStage {
    data object Ready : MedgepierceStage
    data object Degraded : MedgepierceStage
    data object Empty : MedgepierceStage
    data object Failed : MedgepierceStage
}
