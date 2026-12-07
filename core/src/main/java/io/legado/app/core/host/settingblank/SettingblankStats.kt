package io.legado.app.core.host.settingblank

/**
 * 空态装配状态机只读累计统计：事件总数、被拒数、装配面板数、降级面板数、
 * 挂载建议数、提供重试入口数、点击重试次数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与状态迁移；两个口径分开，
 * 避免「为了统计好看」反过来改兜底规则。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（如时刻非正）
 * @param panelsAssembled 累计装配完成的面板数
 * @param degradedPanels 建议池为空、回退内置建议的面板数
 * @param adviceAttached 挂载到面板的建议条数
 * @param retryOffered 提供重试入口的面板数
 * @param retries 累计点击重试次数
 */
data class SettingblankStats(
    val events: Long,
    val rejected: Long,
    val panelsAssembled: Long,
    val degradedPanels: Long,
    val adviceAttached: Long,
    val retryOffered: Long,
    val retries: Long,
) {

    companion object {

        /** 空基线：七项计数全部归零。 */
        val Empty: SettingblankStats = SettingblankStats(0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "panelsAssembled" to panelsAssembled.toInt(),
        "degradedPanels" to degradedPanels.toInt(),
        "adviceAttached" to adviceAttached.toInt(),
        "retryOffered" to retryOffered.toInt(),
        "retries" to retries.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class SettingblankStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var panelsAssembled = 0L
    private var degradedPanels = 0L
    private var adviceAttached = 0L
    private var retryOffered = 0L
    private var retries = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一帧装配面板。 */
    fun recordPanelAssembled() {
        panelsAssembled++
    }

    /** 登记一帧降级面板。 */
    fun recordDegraded() {
        degradedPanels++
    }

    /** 登记一条挂载建议。 */
    fun recordAdvice() {
        adviceAttached++
    }

    /** 登记一次重试入口提供。 */
    fun recordRetryOffered() {
        retryOffered++
    }

    /** 登记一次点击重试。 */
    fun recordRetry() {
        retries++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SettingblankStats =
        SettingblankStats(
            events,
            rejected,
            panelsAssembled,
            degradedPanels,
            adviceAttached,
            retryOffered,
            retries,
        )
}
