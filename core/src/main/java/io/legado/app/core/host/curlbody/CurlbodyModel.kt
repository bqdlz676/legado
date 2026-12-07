package io.legado.app.core.host.curlbody

/**
 * 螭龙卷身压印卷身配比模型：身长与卷数推每卷周长、总卷绕与是否需加卷，纯 JVM 纯整数。
 *
 * 为什么周长取整数商：卷身沿身长均分，周长 = 身长 / 卷数；余数即末段余量，
 * 末段不足半卷判需加卷，全程不引入小数与浮点。
 */

/** 卷身归因：READY 配比正常；BODY_ZERO 身长为零；COIL_ZERO 卷数为零；NEED_EXTRA 末段不足半卷；TOO_MANY_COILS 卷数多于身长；INVALID 入参非法。 */
enum class BodyReason {
    READY,
    BODY_ZERO,
    COIL_ZERO,
    NEED_EXTRA,
    TOO_MANY_COILS,
    INVALID,
}

/**
 * 卷身配比结论（全部整数，禁 null 兜底）。
 *
 * @property reason 卷身归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出螭龙卷身。
 * @property bodyLength 身长（入参原值）。
 * @property coilCount 卷数（入参原值）。
 * @property perimeter 每卷周长（身长 / 卷数的整数商）。
 * @property remainder 末段余量（身长 - 周长 * 卷数）。
 * @property halfCoil 半卷长（周长 / 2 的整数商）。
 * @property totalWound 已卷绕长度（周长 * 卷数）。
 * @property needExtra 是否需加卷（末段有余量且不足半卷）。
 */
data class BodyResolution(
    val reason: BodyReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val bodyLength: Int,
    val coilCount: Int,
    val perimeter: Int,
    val remainder: Int,
    val halfCoil: Int,
    val totalWound: Int,
    val needExtra: Boolean,
)

/** 事件封闭集合：壳层发动作，卷身规则收口在 [CurlbodyHost]。 */
sealed interface BodyEvent {

    /** 按身长、卷数配比；负值落 Failed，身长或卷数为零落对应 Empty，末段不足半卷落 Degraded。 */
    data class Inspect(
        val bodyLength: Int,
        val coilCount: Int,
        val nowMs: Long,
    ) : BodyEvent

    /** 复位：清空配比结论（累计统计不清零）。 */
    data object Reset : BodyEvent
}

/** 收口标记：READY 正常；BODY_ZERO 身长为零；COIL_ZERO 卷数为零；NEED_EXTRA 需加卷；TOO_MANY_COILS 卷数过多；INVALID 入参非法。 */
enum class BodyMark {
    READY,
    BODY_ZERO,
    COIL_ZERO,
    NEED_EXTRA,
    TOO_MANY_COILS,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 需加卷或卷数过多；Empty 命中零值；Failed 入参非法。 */
sealed interface BodyStage {

    data object Ready : BodyStage

    data object Degraded : BodyStage

    data object Empty : BodyStage

    data object Failed : BodyStage
}
