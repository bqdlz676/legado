package io.legado.app.core.host.rulefield

/**
 * 竖栏压印·栏位测算输入模型：版心宽、栏距、名义栏宽。
 *
 * pageWidth：版心横向可用宽度；gutter：栏与栏之间的栏距；colWidth：单栏名义栏宽。
 * nowMs 由外层注入，本包不读取时钟；测算只做整数比较与整除取整。
 */
data class RuleFieldModel(
    val pageWidth: Long,
    val gutter: Long,
    val colWidth: Long,
    val nowMs: Long
)

/** 栏位测算四态：就绪 / 降级 / 空态 / 失败，禁 null 兜底。 */
sealed class RuleFieldState {

    /** 输入合法，栏数与余宽测算成立。 */
    data class Ready(val stats: RuleFieldStats) : RuleFieldState()

    /** 名义栏宽超出版心，按单栏兜底给出余宽。 */
    data class Degraded(val stats: RuleFieldStats, val reason: String) : RuleFieldState()

    /** 版心宽为零或名义栏宽为零，栏位基准无法成立。 */
    data class Empty(val reason: String) : RuleFieldState()

    /** 几何参数为负：版心宽、栏距或栏宽越界。 */
    data class Failed(val reason: String) : RuleFieldState()
}
