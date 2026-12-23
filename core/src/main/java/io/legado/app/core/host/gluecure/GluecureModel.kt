package io.legado.app.core.host.gluecure

/**
 * 胶层固化计时模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立
 * 声明自己的输入、输出与事件，不引用其他 host 包）。时间一律由 nowMs 入参
 * 传入，本包不读系统时钟。
 */

/**
 * 固化进度判定后的只读结果：已固化毫秒、是否可翻、剩余毫秒与所用阈值。
 *
 * @property nowMs 探测时刻入参（毫秒，Long）；原样留痕，不自行取钟。
 * @property startMs 开始上胶时刻（毫秒，Long）。
 * @property kind 胶性：1 快干 / 2 标准 / 3 慢干。
 * @property elapsedMs 已固化毫秒（nowMs - startMs，Long）。
 * @property canTurn 是否达到可翻阈值。
 * @property remainingMs 距可翻阈值的剩余毫秒；已固化则为 0。
 * @property thresholdMs 当前胶性对应的可翻阈值（毫秒）。
 * @property key 文案键，观测层按键取本地化文案，本包只给固定键名。
 * @property message 面向装订工序的一句说明。
 * @property suggestion 给出的下一步建议。
 * @property reason 命中原因：ok / curing / notstarted / clock / backward / kind。
 */
data class CureOut(
    val nowMs: Long,
    val startMs: Long,
    val kind: Int,
    val elapsedMs: Long,
    val canTurn: Boolean,
    val remainingMs: Long,
    val thresholdMs: Long,
    val key: String,
    val message: String,
    val suggestion: String,
    val reason: String,
)

/**
 * 固化计时状态机输入事件封闭集合。
 *
 * 计时层只把探测时刻、开始时刻与胶性翻译成这些事件；判定口径与文案键
 * 收口在 [GluecureHost]，渲染层不得自行拼等待提示。
 */
sealed interface CureEvent {

    /** 上报一次固化探测：探测时刻、开始时刻、胶性。 */
    data class Probe(
        val nowMs: Long,
        val startMs: Long,
        val kind: Int,
    ) : CureEvent

    /** 复位：回到空闲初始态；累计统计不清零。 */
    data object Reset : CureEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class CureStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
