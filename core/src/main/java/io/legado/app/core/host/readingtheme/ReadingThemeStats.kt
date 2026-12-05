package io.legado.app.core.host.readingtheme

/**
 * 阅读主题统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 拒数 = 被拒收的事件（本包预留位，常规事件不产生拒收）；
 * - 非法数 = 未知种类回落、非法光感、非数值对比度；
 * - 切换数 = 真正落位的主题种类切换；
 * - 幂等数 = 同种类重复下发 [ReadingThemeEvent.SetKind]；
 * - 低对比数 = 覆盖调色板对比度低于 4.5；
 * - 忽略数 = 自动夜间关闭后被忽略的光感事件；
 * - 滞回数 = 光感落在中间区间未切换的次数。
 * 本包无跳过 / 钳制 / 去重支路，对应语义不设字段。
 */
data class ReadingThemeStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val switchCount: Int = 0,
    val idempotentCount: Int = 0,
    val lowContrastCount: Int = 0,
    val ignoredCount: Int = 0,
    val hysteresisCount: Int = 0,
) {

    /** 累计计数回拷；只读快照之外的唯一变更入口。 */
    fun copy(
        eventTotal: Int = this.eventTotal,
        rejectedCount: Int = this.rejectedCount,
        invalidCount: Int = this.invalidCount,
        switchCount: Int = this.switchCount,
        idempotentCount: Int = this.idempotentCount,
        lowContrastCount: Int = this.lowContrastCount,
        ignoredCount: Int = this.ignoredCount,
        hysteresisCount: Int = this.hysteresisCount,
    ): ReadingThemeStats = ReadingThemeStats(
        eventTotal = eventTotal,
        rejectedCount = rejectedCount,
        invalidCount = invalidCount,
        switchCount = switchCount,
        idempotentCount = idempotentCount,
        lowContrastCount = lowContrastCount,
        ignoredCount = ignoredCount,
        hysteresisCount = hysteresisCount,
    )

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "switchCount" to switchCount,
        "idempotentCount" to idempotentCount,
        "lowContrastCount" to lowContrastCount,
        "ignoredCount" to ignoredCount,
        "hysteresisCount" to hysteresisCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadingThemeStats = ReadingThemeStats()
    }
}
