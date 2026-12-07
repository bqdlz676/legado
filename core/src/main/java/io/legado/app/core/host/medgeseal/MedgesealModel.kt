package io.legado.app.core.host.medgeseal

/**
 * 封边耗材核算模型（纯 JVM 纯数据；本包独立声明输入、输出与状态，
 * 不引用其他 host 包，不持有任何 UI / 平台类型）。
 */

/**
 * 封边耗材只读结果。
 *
 * @property perPageLength 每页封边耗材长（上下两条封边合计）。
 * @property totalLength 全部页数耗材总长。
 * @property enough 给定总长上限内是否够用。
 * @property deficit 超出上限的缺口长度；够用时为 0。
 * @property reason ok / short / zero / negative。
 * @property nowMs 探测时刻入参；本包不读系统钟，只原样留痕。
 */
data class MedgesealOut(
    val perPageLength: Int,
    val totalLength: Int,
    val enough: Boolean,
    val deficit: Int,
    val reason: String,
    val nowMs: Long,
)

/** 封边耗材状态机输入事件封闭集合。 */
sealed interface MedgesealEvent {

    /** 上报一次耗材核算：封边宽、页数、总长上限、时刻。 */
    data class Probe(
        val sealWidth: Int,
        val pageCount: Int,
        val totalLimit: Int,
        val nowMs: Long,
    ) : MedgesealEvent

    /** 复位：回到空闲初始态；累计统计不清零。 */
    data object Reset : MedgesealEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
sealed interface MedgesealStage {
    data object Ready : MedgesealStage
    data object Degraded : MedgesealStage
    data object Empty : MedgesealStage
    data object Failed : MedgesealStage
}
