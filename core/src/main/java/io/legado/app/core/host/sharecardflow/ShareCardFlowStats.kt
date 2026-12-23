package io.legado.app.core.host.sharecardflow

/**
 * 分享卡流程统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐派单 §5 统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 导出中重复 Start / 零摘录 Start 被拒；
 * 非法数 = 阶段跳步、非允许阶段 Fail / Retry；钳制数 = 摘录条数被钳为 0；
 * 重试数 = 从 FAILED 成功回退上一阶段。
 * 本包无去重 / 换位 / 截断支路，对应字段不设。
 */
data class ShareCardFlowStats(
    val events: Int = 0,
    val rejected: Int = 0,
    val illegal: Int = 0,
    val clamped: Int = 0,
    val retried: Int = 0,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: ShareCardFlowStats = ShareCardFlowStats()
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events,
        "rejected" to rejected,
        "illegal" to illegal,
        "clamped" to clamped,
        "retried" to retried,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class ShareCardFlowStatsRecorder {

    private var events = 0
    private var rejected = 0
    private var illegal = 0
    private var clamped = 0
    private var retried = 0

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截（导出中重复 Start / 零摘录 Start）。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一次非法阶段迁移。 */
    fun recordIllegal() {
        illegal++
    }

    /** 登记一次摘录条数钳制。 */
    fun recordClamped() {
        clamped++
    }

    /** 登记一次成功重试回退。 */
    fun recordRetried() {
        retried++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ShareCardFlowStats =
        ShareCardFlowStats(events, rejected, illegal, clamped, retried)
}
