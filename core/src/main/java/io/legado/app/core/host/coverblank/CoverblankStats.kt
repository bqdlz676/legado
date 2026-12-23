package io.legado.app.core.host.coverblank

/**
 * 封面空态只读累计统计：展示次数、自定义建议次数、回退内置次数、非法次数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与文案与建议规则；两个口径分开，
 * 避免「为了统计好看」反过来改空态判定。
 *
 * @property shown 空态展示次数。
 * @property custom 走自定义建议的次数。
 * @property fallback 自定义失效、回退内置建议的次数。
 * @property invalid 上下文被判定非法的次数。
 * @property loading 加载中空态展示次数。
 * @property corrupted 损坏空态展示次数。
 * @property plainText 纯文本无封面空态展示次数。
 */
data class CoverblankStats(
    val shown: Long,
    val custom: Long,
    val fallback: Long,
    val invalid: Long,
    val loading: Long,
    val corrupted: Long,
    val plainText: Long,
) {

    companion object {

        /** 空基线：全部计数归零。 */
        val Empty: CoverblankStats = CoverblankStats(0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "shown" to shown,
        "custom" to custom,
        "fallback" to fallback,
        "invalid" to invalid,
        "loading" to loading,
        "corrupted" to corrupted,
        "plainText" to plainText,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class CoverblankStatsRecorder {

    private var shown = 0L
    private var custom = 0L
    private var fallback = 0L
    private var invalid = 0L
    private var loading = 0L
    private var corrupted = 0L
    private var plainText = 0L

    /** 登记一次空态展示，并按类型分档累计。 */
    fun recordShown(kind: BlankKind) {
        shown++
        when (kind) {
            BlankKind.Loading -> loading++
            BlankKind.Corrupted -> corrupted++
            BlankKind.PlainText -> plainText++
        }
    }

    /** 登记一次自定义建议。 */
    fun recordCustom() {
        custom++
    }

    /** 登记一次回退内置。 */
    fun recordFallback() {
        fallback++
    }

    /** 登记一次非法上下文。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): CoverblankStats = CoverblankStats(
        shown,
        custom,
        fallback,
        invalid,
        loading,
        corrupted,
        plainText,
    )
}
