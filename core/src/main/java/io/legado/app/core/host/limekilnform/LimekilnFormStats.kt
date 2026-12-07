package io.legado.app.core.host.limekilnform

// 统计件：只做计数快照，不手写 copy/equals/hashCode（data class 自带），
// 不持有平台依赖。Empty 供首次进入与复位时兜底，保证快照永不为 null。

/** 累计计数：成功与三类非法码分账，密度三档另立账目。 */
data class LimekilnFormStats(
    val readyCount: Int,
    val failedCount: Int,
    val invalidDiameterCount: Int,
    val invalidHeightCount: Int,
    val invalidChargeCount: Int,
    val looseDensityCount: Int,
    val idealDensityCount: Int,
    val tightDensityCount: Int
) {
    /** 快照即自身：统计不可变，Host 每次累计后产出新的一份。 */
    fun snapshot(): LimekilnFormStats = this

    companion object {
        /** 空态兜底：全零计数，语义为尚未发生任何一次评估。 */
        val Empty: LimekilnFormStats = LimekilnFormStats(
            readyCount = 0,
            failedCount = 0,
            invalidDiameterCount = 0,
            invalidHeightCount = 0,
            invalidChargeCount = 0,
            looseDensityCount = 0,
            idealDensityCount = 0,
            tightDensityCount = 0
        )
    }
}
