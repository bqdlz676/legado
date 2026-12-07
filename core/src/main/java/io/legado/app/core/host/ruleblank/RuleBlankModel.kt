package io.legado.app.core.host.ruleblank

/**
 * 竖栏压印·空态判定输入模型：栏距、线宽、版心宽。
 *
 * 覆盖三类空态：栏距为零、线宽非法（为负）、版心为零；每类给出文案键与整数建议值。
 * nowMs 由外层注入，本包不读取时钟。
 */
data class RuleBlankModel(
    val gutter: Long,
    val lineWidth: Long,
    val pageWidth: Long,
    val nowMs: Long
)

/** 空态判定四态：就绪 / 降级 / 空态 / 失败，禁 null 兜底。 */
sealed class RuleBlankState {

    /** 输入齐备且不触发任何空态。 */
    data class Ready(val stats: RuleBlankStats) : RuleBlankState()

    /** 预留：当前判定口径下不产生降级结果，分支保留给后续边界扩展。 */
    data class Degraded(val stats: RuleBlankStats, val reason: String) : RuleBlankState()

    /** 命中三类空态之一：栏距为零、线宽非法、版心为零。 */
    data class Empty(val stats: RuleBlankStats, val reason: String) : RuleBlankState()

    /** 几何参数为负：栏距或版心宽越界。 */
    data class Failed(val reason: String) : RuleBlankState()
}
