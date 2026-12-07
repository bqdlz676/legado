package io.legado.app.core.host.searchblank

/**
 * 空结果场景：无结果 / 网络断开 / 等待超时。
 *
 * 三种场景的文案键与重试建议各不相同，视觉层按场景分流，不得共用一条空态文案。
 */
enum class BlankScenario {

    NoResult,
    Offline,
    Timeout,
}

/**
 * 一条空态文案装配结果：文案键、重试建议键、是否可重试。
 *
 * @param copyKey 空态主文案键；由语言包按键取词
 * @param retryKey 重试建议文案键；不可重试时为空串
 * @param retryable 当前场景是否允许发起重试
 */
data class BlankCopy(
    val copyKey: String,
    val retryKey: String,
    val retryable: Boolean,
)

/**
 * 空态只读快照：场景码、文案键、重试键、可重试标记、已重试次数、回执时刻。
 *
 * @param scenarioCode 场景码（no_result / offline / timeout）；空闲态为空串
 * @param copyKey 主文案键
 * @param retryKey 重试建议键
 * @param retryable 是否可重试
 * @param attemptCount 已发起的重试次数
 * @param nowMs 回执时刻入参；本包不读系统钟，只原样留痕
 */
data class BlankState(
    val scenarioCode: String,
    val copyKey: String,
    val retryKey: String,
    val retryable: Boolean,
    val attemptCount: Int,
    val nowMs: Long,
)

/**
 * 空态装配状态机输入事件封闭集合。
 *
 * 视觉层只把场景回执与用户动作翻译成这些事件；文案键映射、重试计数口径
 * 全部收口在 [SearchblankHost]，渲染层不得自行拼空态文案。
 */
sealed interface BlankEvent {

    /** 上报一个已知场景，装配对应文案与重试建议。 */
    data class Report(
        val scenario: BlankScenario,
        val nowMs: Long,
    ) : BlankEvent

    /** 上报一个原始场景码；未登记的码进入 Failed。 */
    data class ReportRaw(
        val code: String,
        val nowMs: Long,
    ) : BlankEvent

    /** 发起一次重试：重试计数加一；空闲态被拦截。 */
    data object Retry : BlankEvent

    /** 关闭空态提示，回到空闲态。 */
    data object Dismiss : BlankEvent

    /** 复位：回到空闲态；累计统计不清零。 */
    data object Reset : BlankEvent
}
