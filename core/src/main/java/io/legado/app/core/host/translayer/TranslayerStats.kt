package io.legado.app.core.host.translayer

/**
 * 浮层布局只读累计统计：布局次数、就绪次数、降级次数、缺译段数、溢出段数、非法次数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与行映射与高度判定；两个口径分开，
 * 避免「为了统计好看」反过来改布局规则。
 *
 * @property layouts 发起的布局次数（复位不计）。
 * @property ready 段数对齐、无缺译无溢出的次数。
 * @property degraded 存在缺译段或溢出段的次数。
 * @property missing 累计登记的缺译段数量。
 * @property extra 累计登记的译文溢出段数量。
 * @property invalid 输入被判定非法的次数。
 */
data class TranslayerStats(
    val layouts: Long,
    val ready: Long,
    val degraded: Long,
    val missing: Long,
    val extra: Long,
    val invalid: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: TranslayerStats = TranslayerStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "layouts" to layouts,
        "ready" to ready,
        "degraded" to degraded,
        "missing" to missing,
        "extra" to extra,
        "invalid" to invalid,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class TranslayerStatsRecorder {

    private var layouts = 0L
    private var ready = 0L
    private var degraded = 0L
    private var missing = 0L
    private var extra = 0L
    private var invalid = 0L

    /** 登记一次布局请求。 */
    fun recordLayout() {
        layouts++
    }

    /** 登记一次就绪布局。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次降级布局。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一个缺译段。 */
    fun recordMissing() {
        missing++
    }

    /** 登记一个译文溢出段。 */
    fun recordExtra() {
        extra++
    }

    /** 登记一次非法输入。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): TranslayerStats = TranslayerStats(
        layouts,
        ready,
        degraded,
        missing,
        extra,
        invalid,
    )
}
