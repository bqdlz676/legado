package io.legado.app.core.host.gluegrip

/**
 * 拉力承力模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的输入、输出与事件，不引用其他 host 包）。
 */

/**
 * 拉力判定后的只读结果：每页承力、是否脱页、建议拉力。
 *
 * @property pullForce 装订拉力（0..1000，整数）。
 * @property pageCount 页数（整数）。
 * @property forcePerPage 每页承力（拉力 / 页数，整数 Long）。
 * @property detached 每页承力是否低于脱页下限（< 150）。
 * @property suggestedPull 建议拉力（整数，上限 1000）。
 * @property key 文案键，观测层按键取本地化文案，本包只给固定键名。
 * @property message 面向装订工序的一句说明。
 * @property suggestion 给出的下一步建议。
 * @property reason 命中原因：ok / loose / pages / force / pagesneg。
 */
data class GripOut(
    val pullForce: Int,
    val pageCount: Int,
    val forcePerPage: Long,
    val detached: Boolean,
    val suggestedPull: Int,
    val key: String,
    val message: String,
    val suggestion: String,
    val reason: String,
)

/**
 * 拉力承力状态机输入事件封闭集合。
 *
 * 装订层只把拉力与页数翻译成这些事件；判定口径与文案键收口在
 * [GluegripHost]，渲染层不得自行拼承力提示。
 */
sealed interface GripEvent {

    /** 上报一次拉力探测：拉力、页数。 */
    data class Probe(
        val pullForce: Int,
        val pageCount: Int,
    ) : GripEvent

    /** 复位：回到空闲初始态；累计统计不清零。 */
    data object Reset : GripEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class GripStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
