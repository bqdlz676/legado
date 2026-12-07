package io.legado.app.core.host.begoniablank

/**
 * 海棠纹压印·空态模型：瓣数为 0、花径非法、花数为 0 三种空态的文案键与建议。
 * 纯 JVM、纯整数；本包独立声明状态，不引用其他 host 包。
 */

/**
 * 空态文案快照。
 *
 * @property code 空态场景号：1 瓣数为 0，2 花径非法，3 花数为 0。
 * @property key 文案键，供外层文案表查表。
 * @property suggestion 兜底建议文案。
 * @property nowMs 调用方注入的时间戳，本包不读系统时钟。
 */
data class BlankModel(
    val code: Int,
    val key: String,
    val suggestion: String,
    val nowMs: Long,
)

/**
 * 空态四态：就绪（预览）/ 降级（时间戳注入异常）/ 空态（正式空态文案）/ 失败（场景号未知）。
 * 禁 null 兜底：每个分支都落在一个具体子型上。
 */
sealed class BlankState {

    /** 预览态：文案已备好，尚未挂到空态框上。 */
    data class Ready(val model: BlankModel) : BlankState()

    /** 文案可用，但时间戳注入为负，需提示调用方时钟异常。 */
    data class Degraded(val model: BlankModel, val reason: String) : BlankState()

    /** 正式空态：挂出文案键与建议。 */
    data class Empty(val model: BlankModel, val reason: String) : BlankState()

    /** 场景号不在三种空态之内，拒收。 */
    data class Failed(val reason: String, val nowMs: Long) : BlankState()
}
