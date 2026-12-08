package io.legado.app.core.host.medgecut

/**
 * 画册页边缘切工艺模型（纯 JVM 纯数据；本包独立声明输入、输出与状态，
 * 不引用其他 host 包，不持有任何 UI / 平台类型）。
 */

/** 切边方式：齐切、毛边、斜切。 */
enum class CutStyle {
    Straight,
    Deckle,
    Bevel,
}

/**
 * 切边探测只读结果。
 *
 * @property style 命中的切边方式。
 * @property cutWidth 切后页宽（整数像素）。
 * @property cutHeight 切后页高（整数像素）。
 * @property cuts 需切次数。
 * @property wasteWidth 废料宽（双边合计，整数像素）。
 * @property tooThin 切后宽或高吃满为非正的标志。
 * @property reason ok / overflow / zeroPage / negative。
 * @property nowMs 探测时刻入参；本包不读系统钟，只原样留痕。
 */
data class MedgecutOut(
    val style: CutStyle,
    val cutWidth: Int,
    val cutHeight: Int,
    val cuts: Int,
    val wasteWidth: Int,
    val tooThin: Boolean,
    val reason: String,
    val nowMs: Long,
)

/** 切边状态机输入事件封闭集合。 */
sealed interface MedgecutEvent {

    /** 上报一次切边探测：页宽、页高、切边方式、时刻。 */
    data class Probe(
        val pageWidth: Int,
        val pageHeight: Int,
        val style: CutStyle,
        val nowMs: Long,
    ) : MedgecutEvent

    /** 复位：回到空闲初始态；累计统计不清零。 */
    data object Reset : MedgecutEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
sealed interface MedgecutStage {
    data object Ready : MedgecutStage
    data object Degraded : MedgecutStage
    data object Empty : MedgecutStage
    data object Failed : MedgecutStage
}
