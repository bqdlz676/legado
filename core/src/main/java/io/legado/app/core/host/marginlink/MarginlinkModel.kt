package io.legado.app.core.host.marginlink

/**
 * 引线布线输入（纯整数几何，禁浮点）。
 * anchorX/anchorY 锚点；noteX/noteY/noteW/noteH 注框左上角与尺寸；
 * side 取 1 表示注在锚点右侧，-1 表示左侧；
 * blockedY/blockedH 被挡纵向带，blockedY 为 -1 表示无遮挡；nowMs 时刻入参。
 * 为什么遮挡带单独传：引线避让要知道横段是否压到别的注文带，不能在布线时反查视图。
 */
data class MarginlinkInput(
    val anchorX: Int,
    val anchorY: Int,
    val noteX: Int,
    val noteY: Int,
    val noteW: Int,
    val noteH: Int,
    val side: Int,
    val blockedY: Int,
    val blockedH: Int,
    val nowMs: Long
)

/**
 * 引线布线结果四态，禁 null 兜底。
 * Ready 两段折线齐备，needsDetour 表示是否被挡带逼出第三折；
 * Degraded 布线可用但长度超阈值；Empty 锚点与注框附着点重合；Failed 入参非法。
 */
sealed class MarginlinkResult {

    /** Ready：折点、附着点、曼哈顿长度、折段数与避让折点全部给出。 */
    data class Ready(
        val elbowX: Int,
        val elbowY: Int,
        val attachX: Int,
        val attachY: Int,
        val length: Int,
        val segmentCount: Int,
        val needsDetour: Boolean,
        val detourX: Int,
        val detourY: Int,
        val nowMs: Long
    ) : MarginlinkResult()

    /** Degraded：长度超长阈值，路线仍返回，reasonKey 给壳层提示可改走页边。 */
    data class Degraded(
        val elbowX: Int,
        val elbowY: Int,
        val attachX: Int,
        val attachY: Int,
        val length: Int,
        val reasonKey: String,
        val nowMs: Long
    ) : MarginlinkResult()

    /** Empty：锚点与附着点重合，引线长度为 0，无需绘制。 */
    data class Empty(
        val reasonKey: String,
        val nowMs: Long
    ) : MarginlinkResult()

    /** Failed：入参非法，code 区分类别。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val nowMs: Long
    ) : MarginlinkResult()
}

/** 文案键、方向与阈值集中处，整数常量不许在壳层另造。 */
object MarginlinkKey {
    const val SIDE_RIGHT = 1
    const val SIDE_LEFT = -1
    const val DETOUR_GAP = 16
    const val LONG_LINK = 1000
    const val CODE_NEGATIVE = 1
    const val CODE_BAD_SIDE = 2
    const val CODE_SIZE_ZERO = 3
    const val CODE_BLOCKED_INVALID = 4
    const val KEY_NEGATIVE = "marginlink.negative"
    const val KEY_BAD_SIDE = "marginlink.bad_side"
    const val KEY_SIZE_ZERO = "marginlink.size_zero"
    const val KEY_BLOCKED_INVALID = "marginlink.blocked_invalid"
    const val KEY_COINCIDENT = "marginlink.coincident"
    const val KEY_TOO_LONG = "marginlink.too_long"
}
