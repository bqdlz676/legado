package io.legado.app.core.host.waveblank

/**
 * 水波纹压印·空态模型（纯 JVM 纯数据，全程整数几何；不持有平台事件类型）。
 *
 * 本包独立声明波相、面孔与事件封闭集合，不引用其他 host 包。
 * 主题：波长为 0 / 振幅非法 / 版心为 0 三种空态，各自收口文案键与修复建议。
 * 尺寸、振幅一律 Int；时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 波相处置标记：初始占位 / 就绪 / 平纹降级 / 空态待补 / 非法入参。 */
enum class WaveblankMark {
    PLAIN,
    READY,
    DEGRADED,
    EMPTY,
    INVALID,
}

/** 事件封闭集合：壳层把原始量测换算成事件，迁移收口在 [WaveblankHost]。 */
sealed interface WaveblankEvent {

    /** 一次空态审查：波长、振幅、版心宽，nowMs 入参代替系统钟。 */
    data class Audit(
        val wavelength: Int,
        val amplitude: Int,
        val pageWidth: Int,
        val nowMs: Long,
    ) : WaveblankEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : WaveblankEvent
}

/** 一张空态审查面孔（不可变，外部只读）。 */
data class WaveblankFace(
    val wavelength: Int,
    val amplitude: Int,
    val pageWidth: Int,
    val blankKind: String,
    val copyKey: String,
    val suggestion: String,
    val prompt: String,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 波长、振幅、版心宽齐备且可排布；
 * - [Degraded] 参数齐备但振幅为 0，平纹无起伏；
 * - [Empty] 波长为 0 或版心为 0，缺尺寸待补；
 * - [Failed] 入参破坏状态不变量（振幅为负、波长为负、版心为负、时刻为负）。
 */
sealed interface WaveblankStage {
    data object Ready : WaveblankStage
    data object Degraded : WaveblankStage
    data object Empty : WaveblankStage
    data object Failed : WaveblankStage
}
