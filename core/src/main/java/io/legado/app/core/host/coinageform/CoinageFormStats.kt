package io.legado.app.core.host.coinageform

/**
 * 统计快照：累计调用/成功/失败/最近错误码/最近重量/材料与廓型分项。
 * 纯 data class，不手写 copy/equals/hashCode；快照不可变，上层只读。
 */
data class CoinageFormStats(
    val totalCalls: Int,
    val okCalls: Int,
    val failCalls: Int,
    val lastErrorCode: String,
    val lastWeightG: Double,
    val bronzeCount: Int,
    val ironCount: Int,
    val leadCount: Int,
    val silverCount: Int,
    val thickCount: Int,
    val regularCount: Int,
    val thinCount: Int,
) {
    /** 收成不可变快照：上层展示读快照，不读累加器内部可变字段。 */
    fun snapshot(): CoinageFormStats = this

    companion object {
        val Empty = CoinageFormStats(0, 0, 0, "F00", 0.0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/** 统计累加器：Host 每次结算后喂一条结果；本层不承诺线程安全，调用方串行喂入。 */
class CoinageFormStatsAccumulator {
    private var total = 0
    private var ok = 0
    private var fail = 0
    private var lastError = "F00"
    private var lastWeight = 0.0
    private var bronze = 0
    private var iron = 0
    private var lead = 0
    private var silver = 0
    private var thick = 0
    private var regular = 0
    private var thin = 0

    /** 成功结果入账：按材料与廓型累加分项，重量取最近一次成功值。 */
    fun record(result: CoinageFormResult) {
        total += 1
        if (result.error == CoinageFormError.OK) {
            ok += 1
            lastWeight = result.weightG
            when (result.material) {
                CoinageMaterial.BRONZE -> bronze += 1
                CoinageMaterial.IRON -> iron += 1
                CoinageMaterial.LEAD -> lead += 1
                CoinageMaterial.SILVER -> silver += 1
            }
            when (result.profile) {
                CoinageFormProfile.THICK -> thick += 1
                CoinageFormProfile.REGULAR -> regular += 1
                CoinageFormProfile.THIN -> thin += 1
            }
        } else {
            fail += 1
            lastError = result.error.code
        }
    }

    /** 失败入账：无结果对象时由 Host 直接喂错误码，避免构造空结果凑字段。 */
    fun recordFail(error: CoinageFormError) {
        total += 1
        fail += 1
        lastError = error.code
    }

    /** 汇总当前计数为不可变快照；分项与合计同源，避免两处口径漂移。 */
    fun snapshot(): CoinageFormStats = CoinageFormStats(
        totalCalls = total,
        okCalls = ok,
        failCalls = fail,
        lastErrorCode = lastError,
        lastWeightG = lastWeight,
        bronzeCount = bronze,
        ironCount = iron,
        leadCount = lead,
        silverCount = silver,
        thickCount = thick,
        regularCount = regular,
        thinCount = thin,
    )

    /** 清空全部计数，回落到与 Empty 等价的零态。 */
    fun reset() {
        total = 0
        ok = 0
        fail = 0
        lastError = "F00"
        lastWeight = 0.0
        bronze = 0
        iron = 0
        lead = 0
        silver = 0
        thick = 0
        regular = 0
        thin = 0
    }
}
