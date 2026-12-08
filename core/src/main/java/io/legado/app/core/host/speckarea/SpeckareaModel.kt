package io.legado.app.core.host.speckarea

/**
 * 斑纹压印·面积度量模型（纯 JVM 纯数据，全程整数；不持有平台事件类型）。
 *
 * 本包独立声明相、面孔与事件封闭集合，不引用其他 host 包。
 * 主题：给定斑径与斑点数，推导单斑整数面积、总面积，以及相对模版画布的覆盖率（千分比）。
 * 面积按 π≈22/7 取整：单斑 = 22·r² 整除 7；总面积用 Long 防溢出；
 * 覆盖率 = 总面积·1000 整除 画布面积，画布为零已由调用方先判。
 * 半径、斑数、宽高一律 Int；时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 面积度量处置标记：初始占位 / 就绪 / 过密降级 / 零面积空态 / 非法入参。 */
enum class SpeckareaMark {
    PLAIN,
    READY,
    DEGRADED,
    EMPTY,
    INVALID,
}

/** 事件封闭集合：壳层把原始度量换算成事件，收口在 [SpeckareaHost]。 */
sealed interface SpeckareaEvent {

    /** 一次度量：斑径、斑数、模版宽、模版高，nowMs 入参代替系统钟。 */
    data class Measure(
        val radius: Int,
        val count: Int,
        val width: Int,
        val height: Int,
        val nowMs: Long,
    ) : SpeckareaEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : SpeckareaEvent
}

/** 一次度量装配出的面孔（不可变，外部只读）。 */
data class SpeckareaFace(
    val radius: Int,
    val count: Int,
    val width: Int,
    val height: Int,
    val singleArea: Int,
    val totalArea: Long,
    val coveragePerMille: Int,
    val copyKey: String,
    val prompt: String,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 覆盖率在千分之九百以内，斑纹铺排均衡；
 * - [Degraded] 覆盖率过密，需要减斑或缩小斑径；
 * - [Empty] 斑径为零，压不出印痕，面积与覆盖率均为零；
 * - [Failed] 入参破坏状态不变量（时刻为负、斑径为负、斑数越界、画布越界）。
 */
sealed interface SpeckareaStage {
    data object Ready : SpeckareaStage
    data object Degraded : SpeckareaStage
    data object Empty : SpeckareaStage
    data object Failed : SpeckareaStage
}
