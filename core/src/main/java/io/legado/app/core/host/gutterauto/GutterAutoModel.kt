package io.legado.app.core.host.gutterauto

/**
 * 自动留白输入模型：字号、行距档位、画布宽高。
 *
 * lineTier：1 紧凑 / 2 适中 / 3 宽松，仅取三档整数，档位越松天地头越宽。
 * nowMs 由外层注入，本包不读取时钟。
 */
data class GutterAutoModel(
    val fontSize: Int,
    val lineTier: Int,
    val canvasWidth: Long,
    val canvasHeight: Long,
    val nowMs: Long
)

/** 留白推荐四态：就绪 / 降级 / 空态 / 失败，禁 null 兜底。 */
sealed class GutterAutoState {

    /** 档位合法且推荐留白放得进画布。 */
    data class Ready(val stats: GutterAutoStats) : GutterAutoState()

    /** 推荐留白超出画布边界，按画布四分之一口径收缩后给出。 */
    data class Degraded(val stats: GutterAutoStats, val reason: String) : GutterAutoState()

    /** 字号为零或为负，字号基准无法成立。 */
    data class Empty(val reason: String) : GutterAutoState()

    /** 画布宽高非正，或行距档位不在 1..3。 */
    data class Failed(val reason: String) : GutterAutoState()
}
