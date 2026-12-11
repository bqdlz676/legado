package io.legado.app.core.a2.relativity2

/**
 * 相对论量画像只读快照。
 *
 * 为什么用不可变快照：计数在换算链路里持续累加，直接暴露可变字段会让上层读到半更新状态；
 * 取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param calls 换算上报总次数（洛伦兹 / 时间 / 长度 / 红移 / 双生子合计）
 * @param invalid 输入不可信次数
 * @param clamped 负速度截到 0 的次数
 * @param redshiftCount 引力红移上报次数
 * @param averageGamma 有效洛伦兹因子平均；无有效换算为 0，不除零
 */
data class Relativity2Stats(
    val calls: Long,
    val invalid: Long,
    val clamped: Long,
    val redshiftCount: Long,
    val averageGamma: Double,
) {

    companion object {
        /** 空基线：计数归零、平均 γ 0，避免下游拆 null。 */
        val Empty: Relativity2Stats = Relativity2Stats(0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：各换算结果就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数与求均值，因子判定归 Lorentz、收缩归 TimeDilation / LengthContraction。
 */
class Relativity2StatsRecorder {

    private var calls = 0L
    private var invalid = 0L
    private var clamped = 0L
    private var redshiftCount = 0L
    private var gammaSum = 0.0
    private var gammaCount = 0L

    /** 上报一次洛伦兹因子换算。 */
    fun recordLorentz(r: LorentzResult) {
        calls++
        invalid += r.invalid.toLong()
        clamped += r.clamped.toLong()
        if (!r.invalid) {
            gammaSum += r.gamma
            gammaCount++
        }
    }

    /** 上报一次时间膨胀；有效 γ 进平均值。 */
    fun recordTime(r: TimeDilationResult) {
        calls++
        invalid += r.invalid.toLong()
        if (!r.invalid) {
            gammaSum += r.gamma
            gammaCount++
        }
    }

    /** 上报一次长度收缩；有效 γ 进平均值。 */
    fun recordLength(r: LengthResult) {
        calls++
        invalid += r.invalid.toLong()
        if (!r.invalid) {
            gammaSum += r.gamma
            gammaCount++
        }
    }

    /** 上报一次引力红移。 */
    fun recordRedshift(r: RedshiftResult) {
        calls++
        invalid += r.invalid.toLong()
        if (!r.invalid) redshiftCount++
    }

    /** 上报一次双生子往返。 */
    fun recordTwin(r: TwinTripResult) {
        calls++
        invalid += r.invalid.toLong()
    }

    /** 取当前画像快照；平均 γ 按有效换算摊，无换算返 0 不除零。 */
    fun snapshot(): Relativity2Stats {
        val avg = if (gammaCount == 0L) 0.0 else gammaSum / gammaCount
        return Relativity2Stats(
            calls = calls,
            invalid = invalid,
            clamped = clamped,
            redshiftCount = redshiftCount,
            averageGamma = avg,
        )
    }
}

/** 布尔痕迹转计数：true 记 1，false 记 0，保持累加口径统一。 */
private fun Boolean.toLong(): Long = if (this) 1L else 0L
