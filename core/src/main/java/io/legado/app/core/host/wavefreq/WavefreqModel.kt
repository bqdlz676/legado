package io.legado.app.core.host.wavefreq

/**
 * 水波纹压印·波纹道数模型（纯 JVM 纯数据，全程整数几何；不持有平台事件类型）。
 *
 * 本包独立声明波相、面孔与事件封闭集合，不引用其他 host 包。
 * 主题：版心宽与波长换算波纹道数、居中偏移量（残留取半）与总占宽。
 * 版心、波长、道数一律 Int；时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 波相处置标记：初始占位 / 就绪 / 道数不足两道 / 尚未量测 / 非法入参。 */
enum class WavefreqMark {
    PLAIN,
    READY,
    DEGRADED,
    EMPTY,
    INVALID,
}

/** 事件封闭集合：壳层把原始量测换算成事件，迁移收口在 [WavefreqHost]。 */
sealed interface WavefreqEvent {

    /** 一次版心排布量测：版心宽（像素）、波长（道距像素），nowMs 入参代替系统钟。 */
    data class Compass(
        val pageWidth: Int,
        val wavelength: Int,
        val nowMs: Long,
    ) : WavefreqEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : WavefreqEvent
}

/** 一张道数排布面孔（不可变，外部只读）。 */
data class WavefreqFace(
    val pageWidth: Int,
    val wavelength: Int,
    val trackCount: Int,
    val remainder: Int,
    val centeredOffset: Int,
    val totalWidth: Int,
    val needsCentering: Boolean,
    val copyKey: String,
    val prompt: String,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 版心内排布不少于两道波纹；
 * - [Degraded] 道数不足两道，版心过宽或波长过大导致单道；
 * - [Empty] 尚无一条量测样本；
 * - [Failed] 入参破坏状态不变量（波长非正、版心宽非正、时刻为负）。
 */
sealed interface WavefreqStage {
    data object Ready : WavefreqStage
    data object Degraded : WavefreqStage
    data object Empty : WavefreqStage
    data object Failed : WavefreqStage
}
