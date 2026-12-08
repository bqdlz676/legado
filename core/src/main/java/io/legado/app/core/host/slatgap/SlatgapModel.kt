package io.legado.app.core.host.slatgap

/**
 * 竹简编绳·简缝张力模型（纯 JVM 纯数据，全程整数；不持有平台事件类型）。
 *
 * 本包独立声明事件封闭集合、处置标记与四态面孔，不引用其他 host 包。
 * 主题：简间缝与编绳张力 0–1000 → 实际缝宽、是否卷曲、建议张力；
 * 数值一律 Int；时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 张力合法下限。 */
const val TENSION_MIN = 0

/** 张力合法上限。 */
const val TENSION_MAX = 1000

/** 处置标记：初始占位 / 装配就绪 / 无间隙 / 非法入参 / 张力被钳制 / 已判定卷曲。 */
enum class SlatgapMark {
    PLAIN,
    READY,
    EMPTY,
    INVALID,
    CLAMPED,
    CURLED,
}

/** 事件封闭集合：壳层把原始测量换算成事件，收口在 [SlatgapHost]。 */
sealed interface SlatgapEvent {

    /** 一次缝宽测量：缝宽 gap、简宽 width、张力 tension，nowMs 入参代替系统钟。 */
    data class Measure(
        val gap: Int,
        val width: Int,
        val tension: Int,
        val nowMs: Long,
    ) : SlatgapEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : SlatgapEvent
}

/**
 * 简缝面孔（不可变，外部只读）。
 *
 * @property gap 原始缝宽。
 * @property width 简宽。
 * @property tension 钳制后的有效张力，落在 [TENSION_MIN, TENSION_MAX]。
 * @property actualGap 张力收缝后的实际缝宽。
 * @property curled 缝宽是否超过简宽五分之一（卷曲判据）。
 * @property suggestedTension 建议补足的张力；不卷曲时为 0。
 * @property nowMs 入参携带的毫秒时刻，便于离线复算。
 */
data class SlatgapFace(
    val gap: Int,
    val width: Int,
    val tension: Int,
    val actualGap: Int,
    val curled: Boolean,
    val suggestedTension: Int,
    val nowMs: Long,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 参数齐备且未卷曲；
 * - [Degraded] 张力越界被钳制，或简缝已判定卷曲；
 * - [Empty] 缝宽为零，无缝可测；
 * - [Failed] 负时刻 / 负缝宽 / 简宽非正等破坏不变量的入参。
 */
sealed interface SlatgapStage {
    data object Ready : SlatgapStage
    data object Degraded : SlatgapStage
    data object Empty : SlatgapStage
    data object Failed : SlatgapStage
}
