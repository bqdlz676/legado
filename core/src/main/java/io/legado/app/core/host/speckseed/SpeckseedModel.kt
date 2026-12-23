package io.legado.app.core.host.speckseed

/**
 * 斑纹压印·布点种子模型（纯 JVM 纯数据，全程整数；不持有平台事件类型）。
 *
 * 本包独立声明相、面孔与事件封闭集合，不引用其他 host 包。
 * 主题：给定种子与斑点数，按模版心宽高用线性同余伪随机推导每斑 x/y 坐标；
 * 坐标重合时重抽一次，仍重合则该斑作废，最终给出有效斑数。
 * 坐标一律 Int；种子为 Long；时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 布点处置标记：初始占位 / 就绪 / 有斑被顶掉 / 尚未布点 / 非法入参。 */
enum class SpeckseedMark {
    PLAIN,
    READY,
    DEGRADED,
    EMPTY,
    INVALID,
}

/** 一枚已落位斑点：模版内整数坐标，retried 表示该斑是否经过一次重抽。 */
data class SpeckPoint(
    val x: Int,
    val y: Int,
    val retried: Boolean,
)

/** 事件封闭集合：壳层把原始布点换算成事件，布点收口在 [SpeckseedHost]。 */
sealed interface SpeckseedEvent {

    /** 一次布点：种子、请求斑数、模版宽、模版高，nowMs 入参代替系统钟。 */
    data class Scatter(
        val seed: Long,
        val count: Int,
        val width: Int,
        val height: Int,
        val nowMs: Long,
    ) : SpeckseedEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : SpeckseedEvent
}

/** 一次布点装配出的面孔（不可变，外部只读）。 */
data class SpeckseedFace(
    val seed: Long,
    val requestedCount: Int,
    val width: Int,
    val height: Int,
    val validCount: Int,
    val retryCount: Int,
    val rejectedCount: Int,
    val spots: List<SpeckPoint>,
    val copyKey: String,
    val prompt: String,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 全部斑点一次落位，无重抽作废；
 * - [Degraded] 有斑点重抽后仍重合被顶掉，有效斑数少于请求数；
 * - [Empty] 尚无一条布点样本；
 * - [Failed] 入参破坏状态不变量（时刻为负、斑数越界、模版宽高越界）。
 */
sealed interface SpeckseedStage {
    data object Ready : SpeckseedStage
    data object Degraded : SpeckseedStage
    data object Empty : SpeckseedStage
    data object Failed : SpeckseedStage
}
