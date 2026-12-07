package io.legado.app.core.host.wavecrest

/**
 * 水波纹压印·峰列模型（纯 JVM 纯数据，全程整数几何；不持有平台事件类型）。
 *
 * 本包独立声明波相、面孔与事件封闭集合，不引用其他 host 包。
 * 主题：波长与振幅换算峰数、峰距，以及末波残留不足半波时是否截半波。
 * 坐标、尺寸、振幅一律 Int；时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 波相处置标记：初始占位 / 就绪 / 单峰或平纹或待截半波 / 尚未量测 / 非法入参。 */
enum class WavecrestMark {
    PLAIN,
    READY,
    DEGRADED,
    EMPTY,
    INVALID,
}

/** 事件封闭集合：壳层把原始量测换算成事件，迁移收口在 [WavecrestHost]。 */
sealed interface WavecrestEvent {

    /** 一次峰列量测：波长（峰到峰像素）、振幅（峰高单位）、波列跨度（像素），nowMs 入参代替系统钟。 */
    data class Measure(
        val wavelength: Int,
        val amplitude: Int,
        val span: Int,
        val nowMs: Long,
    ) : WavecrestEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : WavecrestEvent
}

/** 一张峰列装配面孔（不可变，外部只读）。 */
data class WavecrestFace(
    val wavelength: Int,
    val amplitude: Int,
    val span: Int,
    val crestCount: Int,
    val crestSpacing: Int,
    val remainder: Int,
    val halfWave: Int,
    val needsHalfClip: Boolean,
    val copyKey: String,
    val prompt: String,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 峰列不少于两座峰且末波残留不触发截半波；
 * - [Degraded] 单峰、平纹（振幅为 0）或末波残留不足半波；
 * - [Empty] 尚无一条量测样本；
 * - [Failed] 入参破坏状态不变量（波长非正、振幅为负、跨度非正、时刻为负）。
 */
sealed interface WavecrestStage {
    data object Ready : WavecrestStage
    data object Degraded : WavecrestStage
    data object Empty : WavecrestStage
    data object Failed : WavecrestStage
}
