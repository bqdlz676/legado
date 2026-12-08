package io.legado.app.core.host.gluebed

/**
 * 书脊胶装上胶量模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立
 * 声明自己的输入、输出与事件，不引用其他 host 包）。
 */

/**
 * 上胶量判定后的只读结果：胶量（立方厘整数近似）、是否够浸、建议上胶厚。
 *
 * @property spineHeight 书脊高（毫米，整数）。
 * @property glueThickness 上胶厚（毫米，整数）。
 * @property pageCount 页数（整数）。
 * @property glueAmountCubicCm 胶量近似值（立方厘，整数，Long 防乘法溢出）。
 * @property enoughSoaked 厚度是否达到够浸下限（厚 ≥ 页数/2，奇数向上取整）。
 * @property suggestedThickness 建议上胶厚（毫米，整数）。
 * @property key 文案键，观测层按键取本地化文案，本包只给固定键名。
 * @property message 面向装订工序的一句说明。
 * @property suggestion 给出的下一步修复建议。
 * @property reason 命中原因：ok / thin / pages / illegal。
 */
data class BedOut(
    val spineHeight: Int,
    val glueThickness: Int,
    val pageCount: Int,
    val glueAmountCubicCm: Long,
    val enoughSoaked: Boolean,
    val suggestedThickness: Int,
    val key: String,
    val message: String,
    val suggestion: String,
    val reason: String,
)

/**
 * 上胶量判定状态机输入事件封闭集合。
 *
 * 装订层只把书脊高、上胶厚与页数翻译成这些事件；判定口径与文案键收口在
 * [GluebedHost]，渲染层不得自行拼工序提示。
 */
sealed interface BedEvent {

    /** 上报一次上胶探测：书脊高、上胶厚、页数。 */
    data class Probe(
        val spineHeight: Int,
        val glueThickness: Int,
        val pageCount: Int,
    ) : BedEvent

    /** 复位：回到空闲初始态；累计统计不清零。 */
    data object Reset : BedEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class BedStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
