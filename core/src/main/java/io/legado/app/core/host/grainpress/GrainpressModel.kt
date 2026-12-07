package io.legado.app.core.host.grainpress

/**
 * 纸面压纹·压深模型（纯 JVM 纯数据，全程整数；不持有平台事件类型）。
 *
 * 本包独立声明压相、面孔与事件封闭集合，不引用其他 host 包。
 * 主题：压纹压力 0–1000 与纸厚换算凹深，判定是否透背（凹深 > 纸厚 2/3），并给出建议加压量。
 * 压力、纸厚、凹深一律 Int；时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 压相处置标记：初始占位 / 就绪 / 逼近透背或浅压 / 零压空态 / 非法入参。 */
enum class GrainpressMark {
    PLAIN,
    READY,
    DEGRADED,
    EMPTY,
    INVALID,
}

/** 事件封闭集合：壳层把原始压参换算成事件，迁移收口在 [GrainpressHost]。 */
sealed interface GrainpressEvent {

    /** 一次压纹判定：压力 0–1000、纸厚（微米），nowMs 入参代替系统钟。 */
    data class Press(
        val pressure: Int,
        val thickness: Int,
        val nowMs: Long,
    ) : GrainpressEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : GrainpressEvent
}

/** 一张压深装配面孔（不可变，外部只读）。 */
data class GrainpressFace(
    val pressure: Int,
    val thickness: Int,
    val indentDepth: Int,
    val pierced: Boolean,
    val dangerBand: Boolean,
    val recommendedPressure: Int,
    val boost: Int,
    val copyKey: String,
    val prompt: String,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 凹深处于安全区间且压力非零；
 * - [Degraded] 逼近透背（达纸厚一半）或已经透背；
 * - [Empty] 压力为零，尚未施压；
 * - [Failed] 入参破坏状态不变量（压力越界、纸厚非正、时刻为负）。
 */
sealed interface GrainpressStage {
    data object Ready : GrainpressStage
    data object Degraded : GrainpressStage
    data object Empty : GrainpressStage
    data object Failed : GrainpressStage
}
