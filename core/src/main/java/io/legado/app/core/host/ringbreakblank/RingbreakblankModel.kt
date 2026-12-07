package io.legado.app.core.host.ringbreakblank

// 兜底包口径：空笼屉、零笼高、负笼径、参数全 NaN、极巨、极微六种输入，
// 各返回确定对象；禁 null 逃逸、禁抛异常，非法值按默认口径夹回可用区间。

/** 兜底夹取区间与默认值；默认值取作坊常用中小笼屉口径。 */
object BlankBounds {
    // 笼径下限：夹取下界，与形制包口径对齐。
    const val MIN_DIAMETER_CM: Double = 1.0
    // 笼径上限：夹取上界，极巨值压回此值。
    const val MAX_DIAMETER_CM: Double = 120.0
    // 笼高下限：夹取下界。
    const val MIN_HEIGHT_CM: Double = 0.1
    // 笼高上限：夹取上界。
    const val MAX_HEIGHT_CM: Double = 60.0
    // 圈数下限：夹取下界。
    const val MIN_LAYERS: Int = 1
    // 圈数上限：夹取上界。
    const val MAX_LAYERS: Int = 20
    // 默认笼径：空态与非数值兜底时采用。
    const val DEFAULT_DIAMETER_CM: Double = 28.0
    // 默认笼高：零高与非数值兜底时采用。
    const val DEFAULT_HEIGHT_CM: Double = 4.0
    // 默认圈数：缺层位兜底时采用。
    const val DEFAULT_LAYERS: Int = 1
}

/** 六种兜底情形枚举：key 落统计与回显，label 为匠作口语名。 */
enum class BlankCase(val key: String, val label: String) {
    EMPTY_BASKET("B-EMPTY", "空笼屉"),
    ZERO_HEIGHT("B-ZH", "零笼高"),
    NEGATIVE_DIAMETER("B-NEG", "负笼径"),
    ALL_NAN("B-NAN", "参数全 NaN"),
    OVERSIZE("B-BIG", "极巨"),
    TINY("B-TINY", "极微"),
    ;

    /** 情形名回显：供统计与记录逐字使用。 */
    fun display(): String = label
}

/** 兜底入参：三项均可空，空值与非法值由宿主件分流到对应情形。 */
data class BlankInput(
    val diameterCm: Double?,
    val heightCm: Double?,
    val layers: Int?,
)

/**
 * 安全记录：所有字段非空，夹取后的可用口径随情形一并留档；
 * 上层只读本记录，不会拿到 null 或抛错分支。
 */
data class SafeRecord(
    val diameterCm: Double,
    val heightCm: Double,
    val layers: Int,
    val caseKey: String,
    val caseLabel: String,
    val recoverable: Boolean,
    val note: String,
)

/** 兜底结果密封类：Ready 正常，Degraded 经夹取恢复，Empty 空笼屉，Failed 留档失败。 */
sealed class BlankResult {
    /** 正常入参：口径无需夹取。 */
    data class Ready(val record: SafeRecord) : BlankResult()

    /** 降级恢复：非法值被夹回区间，记录情形与说明。 */
    data class Degraded(val record: SafeRecord) : BlankResult()

    /** 空态：三项全缺，按默认口径占位。 */
    data class Empty(val record: SafeRecord) : BlankResult()

    /** 失败留档：理论上不触发，保留三态之外的兜底出口，记录仍为确定对象。 */
    data class Failed(val record: SafeRecord) : BlankResult()
}

/** 宿主状态密封类：Idle 初始，Resolved 承载最近一条兜底记录。 */
sealed class BlankState {
    /** 初始空态：尚未收到解析请求。 */
    data object Idle : BlankState()

    /** 已解析：保存最近一条兜底结果。 */
    data class Resolved(val result: BlankResult) : BlankState()
}

/** 宿主事件密封类：解析请求带入参；Reset 回到 Idle。 */
sealed class BlankHostEvent {
    /** 请求兜底解析；nowMs 由调用方注入，宿主件不自取系统钟。 */
    data class ResolveRequested(val input: BlankInput, val nowMs: Long) : BlankHostEvent()

    /** 复位事件：清空最近记录，回到 Idle。 */
    data object Reset : BlankHostEvent()
}
