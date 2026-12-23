package io.legado.app.core.host.dictlayer

/**
 * 浮层定位只读累计统计：定位次数、上方次数、下方次数、翻转次数、夹边次数、非法次数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与朝向与翻转判定；两个口径分开，
 * 避免「为了统计好看」反过来改定位规则。
 *
 * @property placements 发起的定位次数（复位不计）。
 * @property above 最终朝上放置的次数。
 * @property below 最终朝下放置的次数。
 * @property flips 下方不足翻转到上方的次数。
 * @property clamped 坐标被夹回屏幕边界的次数。
 * @property invalid 输入被判定非法的次数。
 */
data class DictlayerStats(
    val placements: Long,
    val above: Long,
    val below: Long,
    val flips: Long,
    val clamped: Long,
    val invalid: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: DictlayerStats = DictlayerStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "placements" to placements,
        "above" to above,
        "below" to below,
        "flips" to flips,
        "clamped" to clamped,
        "invalid" to invalid,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class DictlayerStatsRecorder {

    private var placements = 0L
    private var above = 0L
    private var below = 0L
    private var flips = 0L
    private var clamped = 0L
    private var invalid = 0L

    /** 登记一次有效定位请求。 */
    fun recordPlacement() {
        placements++
    }

    /** 登记一次朝上放置。 */
    fun recordAbove() {
        above++
    }

    /** 登记一次朝下放置。 */
    fun recordBelow() {
        below++
    }

    /** 登记一次翻转。 */
    fun recordFlip() {
        flips++
    }

    /** 登记一次夹边。 */
    fun recordClamped() {
        clamped++
    }

    /** 登记一次非法输入。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): DictlayerStats = DictlayerStats(
        placements,
        above,
        below,
        flips,
        clamped,
        invalid,
    )
}
