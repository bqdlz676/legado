package io.legado.app.core.host.fleckdens

/**
 * 洒金纸面·金屑密度模型（纯 JVM 纯数据，全程整数；不持有平台事件类型）。
 *
 * 本包独立声明相、面孔与事件封闭集合，不引用其他 host 包。
 * 主题：纸面面积与金片直径推导每平方厘片数、总片数，
 * 并按「总片数 > 面积 / 直径 / 4」判定是否过密。
 * 面积、直径、片数一律 Int；时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 密度相处置标记：初始占位 / 就绪 / 过密 / 空态 / 非法入参。 */
enum class FleckdensMark {
    PLAIN,
    READY,
    DEGRADED,
    EMPTY,
    INVALID,
}

/** 事件封闭集合：壳层把原始量取换算成事件，迁移收口在 [FleckdensHost]。 */
sealed interface FleckdensEvent {

    /** 一次量取：纸面面积（平方厘）、金片直径（刻度），nowMs 入参代替系统钟。 */
    data class Density(
        val area: Int,
        val diameter: Int,
        val nowMs: Long,
    ) : FleckdensEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : FleckdensEvent
}

/** 一张密度装配面孔（不可变，外部只读）。 */
data class FleckdensFace(
    val area: Int,
    val diameter: Int,
    val flakesPerSqCm: Int,
    val totalFlakes: Int,
    val overDense: Boolean,
    val copyKey: String,
    val prompt: String,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 密度落在疏朗区间；
 * - [Degraded] 总片数越过过密阈值，需要减屑；
 * - [Empty] 面积为零或直径为零，无可排布；
 * - [Failed] 入参破坏状态不变量（面积为负、直径为负、时刻为负）。
 */
sealed interface FleckdensStage {
    data object Ready : FleckdensStage
    data object Degraded : FleckdensStage
    data object Empty : FleckdensStage
    data object Failed : FleckdensStage
}
