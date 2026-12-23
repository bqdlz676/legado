package io.legado.app.core.host.rulestep

/**
 * 竖栏压印·栏宽步距输入模型：版心宽、栏距、线宽、字高。
 *
 * gutter：栏距；lineWidth：压印分割线宽；charHeight：字高，作为栏宽是否过窄的基准；
 * 固定按两栏测算。nowMs 由外层注入，本包不读取时钟。
 */
data class RuleStepModel(
    val pageWidth: Long,
    val gutter: Long,
    val lineWidth: Long,
    val charHeight: Int,
    val nowMs: Long
)

/** 栏宽步距四态：就绪 / 降级 / 空态 / 失败，禁 null 兜底。 */
sealed class RuleStepState {

    /** 两栏几何放得下，净宽与建议栏距成立。 */
    data class Ready(val stats: RuleStepStats) : RuleStepState()

    /** 几何余量为负，两栏放不下，净宽按零兜底。 */
    data class Degraded(val stats: RuleStepStats, val reason: String) : RuleStepState()

    /** 版心宽为零或字高为零，栏宽基准无法成立。 */
    data class Empty(val reason: String) : RuleStepState()

    /** 几何参数为负：版心宽、栏距、线宽或字高越界。 */
    data class Failed(val reason: String) : RuleStepState()
}
