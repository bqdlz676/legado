package io.legado.app.core.host.clogform

/**
 * 屐板形制统计快照：累计评估轮次、合法/非法回执与几何量总账。
 * 比率类派生值分母一律先判零，空态返 0.0，不做除零。
 */
data class ClogFormStats(
    val evaluations: Int,
    val okCount: Int,
    val invalidCount: Int,
    val treadAreaSum: Double,
    val contactAreaSum: Double,
    val volumeSum: Double
) {
    /** 平均踏面面积：分母只取评估总轮次；零轮次返 0.0，避免空态除零。 */
    val avgTreadArea: Double
        get() = if (evaluations == 0) 0.0 else treadAreaSum / evaluations

    /** 合法回执占比：分母为评估总轮次；空态返 0.0。 */
    val okRatio: Double
        get() = if (evaluations == 0) 0.0 else okCount.toDouble() / evaluations

    /** 非法回执占比：与 okRatio 互补，分母同样先判零。 */
    val invalidRatio: Double
        get() = if (evaluations == 0) 0.0 else invalidCount.toDouble() / evaluations

    /** 平均单件耗木体积：分母只取评估轮次；零轮次返 0.0。 */
    val avgVolume: Double
        get() = if (evaluations == 0) 0.0 else volumeSum / evaluations

    /** 平均齿底接触面积：分母只取评估轮次；空态返 0.0。 */
    val avgContactArea: Double
        get() = if (evaluations == 0) 0.0 else contactAreaSum / evaluations

    /** 接触面积占踏面面积比：分母为踏面面积总账；踏面总账为 0 时返 0.0，不除零。 */
    val contactToTreadRatio: Double
        get() = if (treadAreaSum == 0.0) 0.0 else contactAreaSum / treadAreaSum

    /** 单位踏面耗木体积：分母为踏面面积总账；空态返 0.0，供比较料效。 */
    val volumePerTreadArea: Double
        get() = if (treadAreaSum == 0.0) 0.0 else volumeSum / treadAreaSum

    /** 记录仪：逐条吃回执，累加总账；线程安全不在本层承诺，接线归上层。 */
    class Recorder {
        private var evaluations = 0
        private var okCount = 0
        private var invalidCount = 0
        private var treadAreaSum = 0.0
        private var contactAreaSum = 0.0
        private var volumeSum = 0.0

        /** 记一条形制回执：合法件累加几何量，非法件只记回执码不记脏面积。 */
        fun record(result: ClogFormResult) {
            evaluations += 1
            if (result.code == FormCode.OK) {
                okCount += 1
                treadAreaSum += result.treadArea
                contactAreaSum += result.contactArea
                volumeSum += result.volume
            } else {
                invalidCount += 1
            }
        }

        /** 出只读快照：派生比率由快照字段现算，记录仪内部字段不外泄。 */
        fun snapshot(): ClogFormStats {
            return ClogFormStats(
                evaluations = evaluations,
                okCount = okCount,
                invalidCount = invalidCount,
                treadAreaSum = treadAreaSum,
                contactAreaSum = contactAreaSum,
                volumeSum = volumeSum
            )
        }
    }

    companion object {
        /** 空基线：未做任何评估时的归零快照，供上层初始态与空态对照。 */
        val Empty = ClogFormStats(0, 0, 0, 0.0, 0.0, 0.0)
    }
}
