package io.legado.app.core.host.slatorder

/**
 * 竹简编绳·简序模型（纯 JVM 纯数据，全程整数；不持有平台事件类型）。
 *
 * 本包独立声明事件封闭集合、处置标记与四态面孔，不引用其他 host 包。
 * 主题：简序与乱序标记 → 需交换次数、是否已有序、首个错位索引；
 * 数值一律 Int；时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 处置标记：初始占位 / 序列就绪 / 空序列 / 非法入参 / 被人为标记乱序。 */
enum class SlatorderMark {
    PLAIN,
    READY,
    EMPTY,
    INVALID,
    FLAGGED,
}

/** 事件封闭集合：壳层把原始序列换算成事件，排序判定收口在 [SlatorderHost]。 */
sealed interface SlatorderEvent {

    /** 载入一批简序；nowMs 入参代替系统钟。 */
    data class Load(
        val sequence: List<Int>,
        val nowMs: Long,
    ) : SlatorderEvent

    /** 把指定索引标记为乱序疑点；越界索引落 Failed。 */
    data class Flag(
        val index: Int,
    ) : SlatorderEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : SlatorderEvent
}

/**
 * 简序面孔（不可变，外部只读）。
 *
 * @property size 简数。
 * @property sequence 载入时的原始序列快照。
 * @property isSorted 是否已按非降序排好。
 * @property firstMisplaced 首个错位索引（首个 a[i] > a[i+1] 的 i）；有序或不足两简时为 -1。
 * @property swapsNeeded 归位所需相邻交换次数（即逆序对个数）。
 * @property flagged 是否已被人为标记乱序疑点。
 */
data class SlatorderFace(
    val size: Int,
    val sequence: List<Int>,
    val isSorted: Boolean,
    val firstMisplaced: Int,
    val swapsNeeded: Int,
    val flagged: Boolean,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 序列齐备且未被标记；
 * - [Degraded] 序列被人为标记乱序疑点；
 * - [Empty] 序列为空；
 * - [Failed] 负时刻或标记索引越界等破坏不变量的入参。
 */
sealed interface SlatorderStage {
    data object Ready : SlatorderStage
    data object Degraded : SlatorderStage
    data object Empty : SlatorderStage
    data object Failed : SlatorderStage
}
