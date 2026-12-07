package io.legado.app.core.host.brightblank

/**
 * 亮度空态统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件数 = Host 收到的每一条探测；非法数 = 时间基准为负；矛盾数 = 多源同时缺失；
 * 三类空态各计一次。
 */
data class BrightblankStats(
    val events: Int = 0,
    val invalid: Int = 0,
    val degraded: Int = 0,
    val ambientUnknown: Int = 0,
    val paramsInvalid: Int = 0,
    val scheduleMissing: Int = 0,
) {

    /** 冻结一帧只读上报；键名固定，测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events,
        "invalid" to invalid,
        "degraded" to degraded,
        "ambientUnknown" to ambientUnknown,
        "paramsInvalid" to paramsInvalid,
        "scheduleMissing" to scheduleMissing,
    )

    companion object {

        /** 空基线：计数归零，monoid 单位元。 */
        val Empty: BrightblankStats = BrightblankStats()
    }
}
