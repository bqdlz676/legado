package io.legado.app.core.host.slakepitstep

// 统计件：按五阶、四热工分区与两类非法读数分别落账；data class 自带相等性，
// 不手写 copy/equals/hashCode。Empty 兜底保证快照永不为 null。

/** 累计计数：成功落阶按阶位与热工分区双账记录，失败按非法类型分账。 */
data class SlakepitStepStats(
    val readyCount: Int,
    val failedCount: Int,
    val quarryCount: Int,
    val loadingCount: Int,
    val ignitionCount: Int,
    val calcinationCount: Int,
    val dischargeCount: Int,
    val ambientCount: Int,
    val risingCount: Int,
    val soakingCount: Int,
    val coolingCount: Int,
    val invalidTemperatureCount: Int,
    val outOfRangeCount: Int
) {
    /** 快照即自身：统计不可变。 */
    fun snapshot(): SlakepitStepStats = this

    companion object {
        /** 空态兜底：全零计数。 */
        val Empty: SlakepitStepStats = SlakepitStepStats(
            readyCount = 0,
            failedCount = 0,
            quarryCount = 0,
            loadingCount = 0,
            ignitionCount = 0,
            calcinationCount = 0,
            dischargeCount = 0,
            ambientCount = 0,
            risingCount = 0,
            soakingCount = 0,
            coolingCount = 0,
            invalidTemperatureCount = 0,
            outOfRangeCount = 0
        )
    }
}
