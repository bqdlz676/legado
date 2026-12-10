package io.legado.app.core.host.rafterblank

/**
 * 椽·空态兜底模型：六种异常输入各自映射到一个确定的可见结果对象。
 *
 * 口径：本包永不返回 null、永不崩溃；即使输入非法，也给出带文案的兜底对象。
 * 本文件只声明形状，场景识别在 Host 内完成。
 */

/**
 * 兜底构件：span 为椽跨（米），width 为椽宽（米），depth 为椽厚（米）；
 * 尺寸允许 NaN，专供空态识别使用。
 */
data class BlankSample(
    val span: Double,
    val width: Double,
    val depth: Double,
)

/**
 * 空态结果快照。
 *
 * @property code 场景码：0 正常，1 无构件，2 单构件，3 跨度为 0，4 尺寸全 NaN，5 极跨，6 极窄。
 * @property key 文案键，稳定可接线。
 * @property title 兜底标题。
 * @property suggestion 给匠作的建议文案。
 * @property visible 是否应当渲染可见兜底面。
 * @property nowMs 调用方注入的时间戳。
 */
data class BlankModel(
    val code: Int,
    val key: String,
    val title: String,
    val suggestion: String,
    val visible: Boolean,
    val nowMs: Long,
)

/** 四态封闭集合：就绪（正常构件）/ 降级（兜底可渲染但需提示）/ 空态 / 失败。 */
sealed class BlankState {

    /** 构件正常，无需兜底。 */
    data class Ready(val model: BlankModel) : BlankState()

    /** 命中兜底场景，结果可渲染但带降级原因。 */
    data class Degraded(val model: BlankModel, val reason: String) : BlankState()

    /** 输入缺项，附文案建议。 */
    data class Empty(val reason: String, val suggestion: String, val nowMs: Long) : BlankState()

    /** 场景码未知，拒收。 */
    data class Failed(val reason: String, val nowMs: Long) : BlankState()
}
