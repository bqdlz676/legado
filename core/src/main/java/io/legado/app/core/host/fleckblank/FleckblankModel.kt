package io.legado.app.core.host.fleckblank

/**
 * 洒金纸面·空态文案模型（纯 JVM 纯数据，全程整数；不持有平台事件类型）。
 *
 * 本包独立声明相、面孔与事件封闭集合，不引用其他 host 包。
 * 主题：三种空态——金屑总数为零、纸面面积非法、金片直径为零——
 * 各自给出文案键与补救建议。
 * 入参一律 Int；时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 空态相处置标记：初始占位 / 就绪 / 反复空态 / 空态 / 非法入参。 */
enum class FleckblankMark {
    PLAIN,
    READY,
    DEGRADED,
    EMPTY,
    INVALID,
}

/** 事件封闭集合：壳层把原始空态换算成事件，迁移收口在 [FleckblankHost]。 */
sealed interface FleckblankEvent {

    /** 总数为零：待撒屑计数，nowMs 入参代替系统钟。 */
    data class TotalZero(
        val total: Int,
        val nowMs: Long,
    ) : FleckblankEvent

    /** 面积非法：量取到的纸面面积，nowMs 入参代替系统钟。 */
    data class AreaIllegal(
        val area: Int,
        val nowMs: Long,
    ) : FleckblankEvent

    /** 直径为零：量取到的金片直径，nowMs 入参代替系统钟。 */
    data class DiameterZero(
        val diameter: Int,
        val nowMs: Long,
    ) : FleckblankEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : FleckblankEvent
}

/** 一张空态装配面孔（不可变，外部只读）。 */
data class FleckblankFace(
    val kind: String,
    val sample: Int,
    val copyKey: String,
    val suggestion: String,
    val prompt: String,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 预留：本包无正常排布输入，常规不落此态；
 * - [Degraded] 连续空态达到三次，提示引导可能失效；
 * - [Empty] 当前命中三类空态之一；
 * - [Failed] 入参破坏状态不变量（计数为负、时刻为负、事件与取值不符）。
 */
sealed interface FleckblankStage {
    data object Ready : FleckblankStage
    data object Degraded : FleckblankStage
    data object Empty : FleckblankStage
    data object Failed : FleckblankStage
}
