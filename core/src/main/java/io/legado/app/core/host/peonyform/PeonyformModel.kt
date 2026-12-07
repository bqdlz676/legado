package io.legado.app.core.host.peonyform

/**
 * 牡丹纹压印·瓣面排布包：瓣数与花径（整数度、整数像素）推算每瓣开角、外瓣长，判断是否需内层。
 *
 * 纯 JVM 纯整数，本包独立声明，不引用其他宿主包；时间由 nowMs 入参携带，不读系统时钟。
 */

/**
 * 瓣面排布结果（全部整数，禁 null 兜底）。
 *
 * @property petalCount 入参瓣数原值。
 * @property flowerDiameter 入参花径原值（整数像素）。
 * @property petalAngleDeg 每瓣开角 = 360 / 瓣数（整数度商）。
 * @property outerPetalLength 外瓣长 = 花径 × 3 / 10（整数像素商）。
 * @property needInnerLayer 是否需内层（每瓣角严格大于 20 度）。
 * @property advisedPetalCount 建议瓣数；需内层时钳到 [PeonyformHost.ADVISED_FLOOR] 对应的内层瓣数，否则沿用原瓣数。
 */
data class FormResult(
    val petalCount: Int,
    val flowerDiameter: Int,
    val petalAngleDeg: Int,
    val outerPetalLength: Int,
    val needInnerLayer: Boolean,
    val advisedPetalCount: Int,
)

/** 事件封闭集合：壳层发动作，瓣面规则收口在 [PeonyformHost]。 */
sealed interface FormEvent {

    /** 按瓣数与花径排布；瓣数或花径为负落 Failed，瓣数为零或花径非法落 Empty。 */
    data class Form(
        val petalCount: Int,
        val flowerDiameter: Int,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空排布结果（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记：READY 瓣面成立；INNER 需内层；PETAL_ZERO 瓣数为零；DIAMETER_INVALID 花径非法；INVALID 入参非法。 */
enum class FormMark {
    READY,
    INNER,
    PETAL_ZERO,
    DIAMETER_INVALID,
    INVALID,
}

/** 宿主显式四态：Ready 瓣面成立；Degraded 需内层；Empty 瓣数为零或花径非法；Failed 入参非法。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Degraded : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}
