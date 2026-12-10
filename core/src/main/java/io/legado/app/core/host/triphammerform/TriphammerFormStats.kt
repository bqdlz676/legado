package io.legado.app.core.host.triphammerform

/**
 * 碓身形制快照：一次求值的工艺量落盘形态，供界面层或统计层只读取用。
 * 为什么单独成件：Host 状态里带着规格与三态分支，Stats 只保留扁平数值，避免上层耦合 sealed 分支。
 */
data class TriphammerFormStats(
    val angleDeg: Double,
    val raisedHeightM: Double,
    val impactEnergyJ: Double,
    val strokesPerMinute: Double,
    val isValid: Boolean
) {

    /** 快照自身：data class 不可变，返回 this 即快照，不复制可变引用。 */
    fun snapshot(): TriphammerFormStats = this

    companion object {
        /** 空快照：全零且无效，兜底态占位，禁止以 null 代替。 */
        val Empty = TriphammerFormStats(0.0, 0.0, 0.0, 0.0, false)
    }
}
