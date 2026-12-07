package io.legado.app.core.host.speckmerge

/**
 * 斑纹压印·粘连合并模型（纯 JVM 纯数据，全程整数；不持有平台事件类型）。
 *
 * 本包独立声明相、面孔与事件封闭集合，不引用其他 host 包。
 * 主题：给定一批斑点的中心坐标与半径，逐对比较中心距与半径和；
 * 中心距严格小于半径和即判粘连，统计需合并对数，并按连通分量给出合并后斑数。
 * 距离比较走平方整数：dist² < (r₁+r₂)²，避免开方；坐标半径一律 Int，乘积走 Long。
 * 时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 粘连处置标记：初始占位 / 无粘连 / 有粘连降级 / 尚未入批 / 非法入参。 */
enum class SpeckmergeMark {
    PLAIN,
    READY,
    DEGRADED,
    EMPTY,
    INVALID,
}

/** 一枚待判斑点：模版内整数中心坐标与半径。 */
data class SpeckSpot(
    val x: Int,
    val y: Int,
    val radius: Int,
)

/** 事件封闭集合：壳层把原始斑点换算成事件，合并收口在 [SpeckmergeHost]。 */
sealed interface SpeckmergeEvent {

    /** 一次入批：斑点序列，nowMs 入参代替系统钟。 */
    data class Join(
        val spots: List<SpeckSpot>,
        val nowMs: Long,
    ) : SpeckmergeEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : SpeckmergeEvent
}

/** 一次入批装配出的面孔（不可变，外部只读）。 */
data class SpeckmergeFace(
    val spotCount: Int,
    val stuckPairCount: Int,
    val mergedSpotCount: Int,
    val copyKey: String,
    val prompt: String,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 批内无粘连对，斑点各自独立；
 * - [Degraded] 存在粘连对，已按连通分量合并；
 * - [Empty] 尚无一批斑点入批；
 * - [Failed] 入参破坏状态不变量（时刻为负、半径越界、坐标越界、批容量超限）。
 */
sealed interface SpeckmergeStage {
    data object Ready : SpeckmergeStage
    data object Degraded : SpeckmergeStage
    data object Empty : SpeckmergeStage
    data object Failed : SpeckmergeStage
}
