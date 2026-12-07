package io.legado.app.core.host.medgeblank

/**
 * 切工艺空态模型（纯 JVM 纯数据；本包独立声明输入、输出与状态，
 * 不引用其他 host 包，不持有任何 UI / 平台类型）。
 */

/** 空态类别：无空态、页宽为零、孔数为零、封边为零。 */
enum class BlankKind {
    None,
    PageWidthZero,
    HoleCountZero,
    SealWidthZero,
}

/**
 * 空态判定只读结果。
 *
 * @property kind 命中的空态类别。
 * @property copyKey 文案键；无空态时为空串。
 * @property suggestion 针对该空态的操作建议；无空态时为空串。
 * @property zeroCount 同时为零的输入项数量。
 * @property reason ok / compound / zero / negative。
 * @property nowMs 探测时刻入参；本包不读系统钟，只原样留痕。
 */
data class MedgeblankOut(
    val kind: BlankKind,
    val copyKey: String,
    val suggestion: String,
    val zeroCount: Int,
    val reason: String,
    val nowMs: Long,
)

/** 空态判定状态机输入事件封闭集合。 */
sealed interface MedgeblankEvent {

    /** 上报一次空态分类：页宽、孔数、封边宽、时刻。 */
    data class Classify(
        val pageWidth: Int,
        val holeCount: Int,
        val sealWidth: Int,
        val nowMs: Long,
    ) : MedgeblankEvent

    /** 复位：回到空闲初始态；累计统计不清零。 */
    data object Reset : MedgeblankEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
sealed interface MedgeblankStage {
    data object Ready : MedgeblankStage
    data object Degraded : MedgeblankStage
    data object Empty : MedgeblankStage
    data object Failed : MedgeblankStage
}
