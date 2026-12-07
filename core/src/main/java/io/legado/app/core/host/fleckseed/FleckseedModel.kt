package io.legado.app.core.host.fleckseed

/**
 * 洒金纸面·金屑种子模型（纯 JVM 纯数据，全程整数；不持有平台事件类型）。
 *
 * 本包独立声明相、面孔与事件封闭集合，不引用其他 host 包。
 * 主题：种子与总数经线性同余推导每片金屑的 x/y 坐标；越界坐标回绕到纸面内，
 * 并统计回绕片数与去重后的不同点位片数。
 * 坐标一律 Int；种子为 Long；时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 金屑相处置标记：初始占位 / 就绪 / 需重排 / 尚无金屑 / 非法入参。 */
enum class FleckseedMark {
    PLAIN,
    READY,
    DEGRADED,
    EMPTY,
    INVALID,
}

/** 事件封闭集合：壳层把原始撒屑换算成事件，迁移收口在 [FleckseedHost]。 */
sealed interface FleckseedEvent {

    /** 一次撒屑：种子、金屑总数、纸面宽、纸面高，nowMs 入参代替系统钟。 */
    data class Seed(
        val seed: Long,
        val total: Int,
        val width: Int,
        val height: Int,
        val nowMs: Long,
    ) : FleckseedEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : FleckseedEvent
}

/** 一片金屑的落点记录（不可变，越界回绕后坐标恒在纸面内）。 */
data class Fleck(
    val x: Int,
    val y: Int,
    val wrapped: Boolean,
)

/** 一张撒屑装配面孔（不可变，外部只读）。 */
data class FleckseedFace(
    val seed: Long,
    val total: Int,
    val width: Int,
    val height: Int,
    val placedCount: Int,
    val wrapCount: Int,
    val dedupCount: Int,
    val copyKey: String,
    val prompt: String,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 金屑分布收敛，回绕与碰撞均未越线；
 * - [Degraded] 回绕片逾四分之一，或重复点位逾四分之三，需要重排；
 * - [Empty] 尚未撒下任何金屑，或总数为零；
 * - [Failed] 入参破坏状态不变量（总数为负、宽高越界、时刻为负）。
 */
sealed interface FleckseedStage {
    data object Ready : FleckseedStage
    data object Degraded : FleckseedStage
    data object Empty : FleckseedStage
    data object Failed : FleckseedStage
}
