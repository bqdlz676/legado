package io.legado.app.core.host.grainwave

/**
 * 纸面压纹·波幅模型（纯 JVM 纯数据，全程整数几何；不持有平台事件类型）。
 *
 * 本包独立声明波相、面孔与事件封闭集合，不引用其他 host 包。
 * 主题：纹理波长与振幅换算峰谷间距、整纹单元数，以及边缘残留不足半周期时是否补偿。
 * 坐标、尺寸、振幅一律 Int；时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 波相处置标记：初始占位 / 就绪 / 粗纹或待补半周期 / 尚未量测 / 非法入参。 */
enum class GrainwaveMark {
    PLAIN,
    READY,
    DEGRADED,
    EMPTY,
    INVALID,
}

/** 事件封闭集合：壳层把原始量测换算成事件，迁移收口在 [GrainwaveHost]。 */
sealed interface GrainwaveEvent {

    /** 一次波幅量测：波长（峰到峰像素）、振幅（峰高单位）、纸面跨度（像素），nowMs 入参代替系统钟。 */
    data class Measure(
        val wavelength: Int,
        val amplitude: Int,
        val span: Int,
        val nowMs: Long,
    ) : GrainwaveEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : GrainwaveEvent
}

/** 一张波幅装配面孔（不可变，外部只读）。 */
data class GrainwaveFace(
    val wavelength: Int,
    val amplitude: Int,
    val span: Int,
    val peakValleySpacing: Int,
    val unitCount: Int,
    val remainder: Int,
    val halfPeriod: Int,
    val needsHalfCompensation: Boolean,
    val copyKey: String,
    val prompt: String,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 整纹覆盖充足且边缘无需补半周期；
 * - [Degraded] 粗纹（整纹单元不足两个）或边缘残留不足半周期；
 * - [Empty] 尚无一条量测样本；
 * - [Failed] 入参破坏状态不变量（波长非正、振幅为负、跨度非正、时刻为负）。
 */
sealed interface GrainwaveStage {
    data object Ready : GrainwaveStage
    data object Degraded : GrainwaveStage
    data object Empty : GrainwaveStage
    data object Failed : GrainwaveStage
}
