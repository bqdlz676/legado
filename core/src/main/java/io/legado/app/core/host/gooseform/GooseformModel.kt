package io.legado.app.core.host.gooseform

/**
 * 雁阵纹压印·阵形排布包：雁数与阵角（整数度）推算每雁坐标偏移、阵宽阵高，判断是否需减雁。
 *
 * 纯 JVM 纯整数，本包独立声明，不引用其他宿主包；时间由 nowMs 入参携带，不读系统时钟。
 */

/**
 * 阵形排布结果（全部整数，禁 null 兜底）。
 *
 * @property gooseCount 入参雁数原值。
 * @property angleDeg 入参阵角原值（整数度）。
 * @property stepX 相邻两雁横向步长（整数像素）。
 * @property stepY 相邻两雁纵向落差（整数像素，按阵角在 0–180 度间整数投影）。
 * @property formationWidth 阵宽 = （雁数 - 1）× stepX。
 * @property formationHeight 阵高 = （雁数 - 1）× stepY。
 * @property needTrim 是否需减雁（雁数超上限或阵宽超上限）。
 * @property advisedCount 建议雁数（需减雁时钳到上限，否则沿用原雁数）。
 */
data class FormResult(
    val gooseCount: Int,
    val angleDeg: Int,
    val stepX: Int,
    val stepY: Int,
    val formationWidth: Int,
    val formationHeight: Int,
    val needTrim: Boolean,
    val advisedCount: Int,
)

/** 事件封闭集合：壳层发动作，阵形规则收口在 [GooseformHost]。 */
sealed interface FormEvent {

    /** 按雁数与阵角排布；雁数为负落 Failed，阵角越界或雁数为零落 Empty。 */
    data class Form(
        val gooseCount: Int,
        val angleDeg: Int,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空排布结果（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记：READY 阵形成立；TRIM 需减雁；COUNT_ZERO 雁数为零；ANGLE_INVALID 阵角非法；INVALID 入参非法。 */
enum class FormMark {
    READY,
    TRIM,
    COUNT_ZERO,
    ANGLE_INVALID,
    INVALID,
}

/** 宿主显式四态：Ready 阵形成立；Degraded 需减雁；Empty 雁数为零或阵角非法；Failed 入参非法。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Degraded : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}
