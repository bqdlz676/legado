package io.legado.app.core.host.grainseed

/**
 * 纸面压纹·扰动种子模型（纯 JVM 纯数据，全程整数；不持有平台事件类型）。
 *
 * 本包独立声明相、面孔与事件封闭集合，不引用其他 host 包。
 * 主题：随机种子与网格推导每格扰动值、平方均值，以及扰动过散或空格过多时是否需要重排。
 * 网格列行、扰动值一律 Int；种子为 Long；时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 种子相处置标记：初始占位 / 就绪 / 需重排 / 尚未布点 / 非法入参。 */
enum class GrainseedMark {
    PLAIN,
    READY,
    DEGRADED,
    EMPTY,
    INVALID,
}

/** 事件封闭集合：壳层把原始布点换算成事件，迁移收口在 [GrainseedHost]。 */
sealed interface GrainseedEvent {

    /** 一次布点：种子、网格列数、网格行数，nowMs 入参代替系统钟。 */
    data class Seed(
        val seed: Long,
        val cols: Int,
        val rows: Int,
        val nowMs: Long,
    ) : GrainseedEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : GrainseedEvent
}

/** 一张布点装配面孔（不可变，外部只读）。 */
data class GrainseedFace(
    val seed: Long,
    val cols: Int,
    val rows: Int,
    val cellCount: Int,
    val squareMean: Int,
    val zeroCellCount: Int,
    val reorderNeeded: Boolean,
    val copyKey: String,
    val prompt: String,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 扰动分布收敛，无需重排；
 * - [Degraded] 平方均值超散或空格逾四分之一，需要重排；
 * - [Empty] 尚无一条布点样本；
 * - [Failed] 入参破坏状态不变量（列行越界、时刻为负）。
 */
sealed interface GrainseedStage {
    data object Ready : GrainseedStage
    data object Degraded : GrainseedStage
    data object Empty : GrainseedStage
    data object Failed : GrainseedStage
}
