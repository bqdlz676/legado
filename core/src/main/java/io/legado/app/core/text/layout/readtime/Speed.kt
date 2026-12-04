package io.legado.app.core.text.layout.readtime

/**
 * 速度样本：一段阅读时间折算的字/分；[sampledAtSeq] 为单调递增序号，越大越近。
 *
 * @property charPerMinute 实测字/分；≤0 或非有限即为坏样本，估算时剔除。
 * @property sampledAtSeq 采样序号，用于只取最近窗口。
 */
data class SpeedSample(
    val charPerMinute: Double,
    val sampledAtSeq: Long,
)

/**
 * 速度估算回执。
 *
 * @property speed 落地字/分；无可用样本时为 0。
 * @property invalid 全部样本被剔除（≤0 或非有限）：本次拿不到实测速度。
 * @property sparse 有效样本不足 [Speed.SPARSE_MIN] 条，只能按稀样估。
 * @property assumed 样本太少，速度属推定而非实测。
 * @property windowed 取最近 N 条样本算中位数（样本够数时才成立）。
 * @property outlier 存在超高速样本被钳到 [Speed.OUTLIER_CAP]（翻页器计时误差会给出荒谬速度）。
 * @property sampleCount 参与估算的有效样本条数。
 */
data class SpeedResult(
    val speed: Double,
    val invalid: Boolean,
    val sparse: Boolean,
    val assumed: Boolean,
    val windowed: Boolean,
    val outlier: Boolean,
    val sampleCount: Int,
)

/**
 * 阅读速度估算：剔除坏样本、钳离群高速、按近期窗口取中位数。
 *
 * 为什么取中位数：单条样本受停顿、跳章、误触影响大，中位数抗极值，比均值稳。
 * 为什么只取近期窗口：早期读得慢、熟练后快，全量平均会被旧慢样本拖偏。
 */
object Speed {

    /** 近期窗口条数：超出它的最旧样本不参与估算。 */
    const val DEFAULT_WINDOW: Int = 5

    /** 离群高速钳制上限（字/分）；3000 以上基本是计时误差，不是真实阅读速度。 */
    const val OUTLIER_CAP: Double = 3000.0

    /** 稀疏下限：有效样本少于此数标 sparse/assumed。 */
    const val SPARSE_MIN: Int = 3

    /**
     * @return 估算回执；样本全坏时 [SpeedResult.invalid] 为真、speed 为 0。
     */
    fun estimate(samples: List<SpeedSample>, window: Int = DEFAULT_WINDOW): SpeedResult {
        val safeWindow = if (window > 0) window else DEFAULT_WINDOW

        val valid = mutableListOf<Pair<Long, Double>>()
        var outlier = false
        for (sample in samples) {
            val raw = sample.charPerMinute
            if (raw <= 0.0 || !raw.isFinite()) continue
            val capped = if (raw > OUTLIER_CAP) {
                outlier = true
                OUTLIER_CAP
            } else {
                raw
            }
            valid += sample.sampledAtSeq to capped
        }

        if (valid.isEmpty()) {
            return SpeedResult(
                speed = 0.0,
                invalid = true,
                sparse = false,
                assumed = false,
                windowed = false,
                outlier = outlier,
                sampleCount = 0,
            )
        }

        val sparse = valid.size < SPARSE_MIN
        val pool = if (sparse) {
            valid.map { it.second }.sorted()
        } else {
            valid.sortedByDescending { it.first }
                .take(safeWindow)
                .map { it.second }
                .sorted()
        }
        val median = median(pool)

        return SpeedResult(
            speed = median,
            invalid = false,
            sparse = sparse,
            assumed = sparse,
            windowed = !sparse,
            outlier = outlier,
            sampleCount = valid.size,
        )
    }

    /** 有序双样本取中位均值，单样本取自身；空表兜底 0。 */
    private fun median(values: List<Double>): Double {
        val n = values.size
        if (n == 0) return 0.0
        return if (n % 2 == 1) values[n / 2]
        else (values[n / 2 - 1] + values[n / 2]) / 2.0
    }
}
