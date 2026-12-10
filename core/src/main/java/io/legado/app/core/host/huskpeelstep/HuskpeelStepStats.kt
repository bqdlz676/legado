package io.legado.app.core.host.huskpeelstep

/**
 * 碾米分阶统计件：汇总判定总条数、失败条数，以及五道工序、四个精度档各自落了多少批。
 * 为什么按工序/档位分列计数：收口复盘时要能看出粮卡在哪一道，而不是只给一个总数。
 */
data class HuskpeelStepStats(
    val samples: Int,
    val failedSamples: Int,
    val sundryingCount: Int,
    val hullingCount: Int,
    val sievingCount: Int,
    val whiteningCount: Int,
    val gradingCount: Int,
    val tierUnhulled: Int,
    val tierBrown: Int,
    val tierWhite: Int,
    val tierPolished: Int
) {

    /** 快照方法：返回自身作为不可变读数；宿主累计变化后另取新快照。 */
    fun snapshot(): HuskpeelStepStats = this

    companion object {
        /** 空态常量：尚无判定时的确定基线，对外不出现 null。 */
        val Empty: HuskpeelStepStats = HuskpeelStepStats(
            samples = 0,
            failedSamples = 0,
            sundryingCount = 0,
            hullingCount = 0,
            sievingCount = 0,
            whiteningCount = 0,
            gradingCount = 0,
            tierUnhulled = 0,
            tierBrown = 0,
            tierWhite = 0,
            tierPolished = 0
        )
    }
}
