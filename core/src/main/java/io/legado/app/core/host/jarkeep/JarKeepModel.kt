package io.legado.app.core.host.jarkeep

/**
 * 六种兜底模型（纯 JVM 注记，不读系统钟、不做 IO、不碰平台类型）。
 *
 * 工艺口径：对空果料、零含水率、负果径、参数全 NaN、极巨、极微六类异常输入各返确定对象，
 * 禁止 null、禁止抛异常；本包只做蜜饯腌藏环节的入参兜底注记，不引用制糖四包与饼饵四包。
 */

/** 兜底归因：OK 入参正常；GUARDED 命中某类兜底；INVALID 其余非法组合。 */
enum class GuardReason {
    OK,
    GUARDED,
    INVALID,
}

/** 六类兜底 case（外加 NORMAL 正常态）。 */
enum class BlankCase {
    /** 正常入参。 */
    NORMAL,

    /** 空果料：鲜果重为零。 */
    EMPTY_FRUIT,

    /** 零含水率：含水率为零。 */
    ZERO_MOISTURE,

    /** 负果径：果径为负。 */
    NEG_DIAMETER,

    /** 参数全 NaN：三项入参均非有限值。 */
    ALL_NAN,

    /** 极巨：任一参数超上限。 */
    OVERSIZE,

    /** 极微：正参数低于下限。 */
    UNDERSIZE,
}

/**
 * 兜底结论（字段全部非空，禁 null 逃逸；非法入参也返回确定对象）。
 *
 * @property case 命中的兜底类别。
 * @property reason 兜底归因。
 * @property messageKey 文案键。
 * @property adviceKey 建议键。
 * @property code 错误码；正常态为 0。
 * @property fallbackWeight 兜底鲜果重（克）。
 * @property fallbackMoisture 兜底含水率（0..1）。
 * @property fallbackDiameter 兜底果径（毫米）。
 * @property normalized 是否已用兜底值归一。
 * @property rawSnapshot 入参原值快照（防御性字符串，非 null）。
 * @property resolved 入参是否可直接用于后续工艺。
 */
data class GuardResolution(
    val case: BlankCase,
    val reason: GuardReason,
    val messageKey: String,
    val adviceKey: String,
    val code: Int,
    val fallbackWeight: Double,
    val fallbackMoisture: Double,
    val fallbackDiameter: Double,
    val normalized: Boolean,
    val rawSnapshot: String,
    val resolved: Boolean,
)

/** 事件封闭集合：壳层发动作，兜底规则收口在 [JarKeepHost]。 */
sealed interface GuardEvent {

    /** 按三项入参判兜底类别；命中即返归一后的确定对象。 */
    data class Guard(
        val freshWeight: Double,
        val moisture: Double,
        val diameter: Double,
        val nowMs: Long,
    ) : GuardEvent

    /** 复位：清空兜底结论（累计统计不清零）。 */
    data object Reset : GuardEvent
}

/** 收口标记：OK 正常；GUARDED 已兜底；INVALID 非法组合。 */
enum class GuardMark {
    OK,
    GUARDED,
    INVALID,
}
