package io.legado.app.core.host.midnightblank

/**
 * 空态兜底计算器（纯 JVM 可单测）：把任意一批采样归入六种边界形态之一，并给确定汇总值。
 *
 * 分类优先级写死：空 → 全 NaN → 单点 → 全天等角 → 极昼 → 极夜 → 普通。
 * 优先级靠前的形态先命中，避免同一批输入被多个标签重复认领。
 * 汇总只统计有限高度角；无有限值时均值与峰值落 NaN、峰值时刻落 -1，不抛异常。
 */
class MidnightblankHost {

    /**
     * 主入口：分类并汇总一批采样。
     * @return 确定的 BlankResult，任何输入都不返回 null、不崩溃。
     */
    fun resolve(samples: List<BlankSample>): BlankResult {
        // 第一优先级：空列表，直接回空兜底对象。
        if (samples.isEmpty()) {
            return BlankResult.empty("采样列表为空")
        }

        // 挑出有限高度角；NaN 样本仍计入总数，但不进均值与峰值。
        val finite = extractFinite(samples)

        // 第二优先级：一个有限值都没有，记全 NaN。
        if (finite.isEmpty()) {
            return BlankResult(
                case = BlankCase.ALL_NAN,
                sampleCount = samples.size,
                finiteCount = 0,
                meanAltitude = Double.NaN,
                dayLengthMinutes = 0,
                peakMinute = -1,
                peakAltitude = Double.NaN,
                note = "高度角全部为 NaN",
            )
        }

        // 第三优先级：只有一条采样，记单点；均值峰值都取这一条。
        if (samples.size == 1) {
            val only = samples.first()
            return BlankResult(
                case = BlankCase.SINGLE,
                sampleCount = 1,
                finiteCount = finite.size,
                meanAltitude = finite.first().altitude,
                dayLengthMinutes = dayLengthForSingle(only.altitude),
                peakMinute = only.minute,
                peakAltitude = only.altitude,
                note = "仅一条采样",
            )
        }

        val case = classify(finite)
        val mean = average(finite)
        val peak = pickPeak(finite)
        val dayLength = dayLengthForCase(case)

        return BlankResult(
            case = case,
            sampleCount = samples.size,
            finiteCount = finite.size,
            meanAltitude = mean,
            dayLengthMinutes = dayLength,
            peakMinute = peak.first,
            peakAltitude = peak.second,
            note = "形态 ${case.display}",
        )
    }

    /** 提取有限高度角采样：过滤 NaN 与 ±∞，保留原顺序。 */
    private fun extractFinite(samples: List<BlankSample>): List<BlankSample> =
        samples.filter { it.finite() }

    /** 有限值均值：条数为 0 回 NaN，调用方需自行判读。 */
    private fun average(finite: List<BlankSample>): Double =
        if (finite.isEmpty()) Double.NaN
        else finite.sumOf { it.altitude } / finite.size.toDouble()

    /** 按优先级在有限值集合内归类；入参保证非空。 */
    private fun classify(finite: List<BlankSample>): BlankCase {
        val firstAltitude = finite.first().altitude
        // 第四优先级：全部有限值相等，记全天等角（含全地平）。
        val allEqual = finite.all { it.altitude == firstAltitude }
        if (allEqual) return BlankCase.FLAT_ANGLE

        // 第五优先级：全部严格大于 0，记极昼。
        if (finite.all { it.altitude > 0.0 }) return BlankCase.POLAR_DAY

        // 第六优先级：全部小于等于 0，记极夜。
        if (finite.all { it.altitude <= 0.0 }) return BlankCase.POLAR_NIGHT

        // 余下为有正有负或取值分散的普通一日。
        return BlankCase.NORMAL
    }

    /** 取有限值中的最大高度角及时刻；并列保留较早分钟。 */
    private fun pickPeak(finite: List<BlankSample>): Pair<Int, Double> {
        var bestMinute = -1
        var bestAltitude = Double.NaN
        for (sample in finite) {
            if (bestMinute < 0 || sample.altitude > bestAltitude) {
                bestMinute = sample.minute
                bestAltitude = sample.altitude
            }
        }
        return bestMinute to bestAltitude
    }

    /** 单点昼长：地平以上记满一日，其余记 0；单点不推晨昏分界。 */
    private fun dayLengthForSingle(altitude: Double): Int =
        if (altitude.isFinite() && altitude > 0.0) BlankResult.DAY_MINUTES else 0

    /** 形态昼长：极昼满、极夜空，其余保守记 0，交给分段模块再算。 */
    private fun dayLengthForCase(case: BlankCase): Int = when (case) {
        BlankCase.POLAR_DAY -> BlankResult.DAY_MINUTES
        BlankCase.POLAR_NIGHT -> 0
        else -> 0
    }

    /** 地上条数：供统计与展示复用，口径与 Stats 分组一致。 */
    fun countAbove(samples: List<BlankSample>): Int =
        samples.count { it.side() == 1 }

    /** 地下条数：地平与非有限不计入地下。 */
    fun countBelow(samples: List<BlankSample>): Int =
        samples.count { it.side() == -1 }

    /** 非有限条数：总数减有限数，NaN 与 ±∞ 都计入。 */
    fun countNonFinite(samples: List<BlankSample>): Int =
        samples.size - extractFinite(samples).size

    /** 地下条数：与地上条数对照，判断采样偏向夜间。 */
    fun countBelow(samples: List<BlankSample>): Int =
        samples.count { it.side() == -1 }

    /** 有限采样时刻列表：供峰值与趋势展示，保持原顺序。 */
    fun finiteMinutes(samples: List<BlankSample>): List<Int> =
        extractFinite(samples).map { it.minute }

    /** 形态中文标签：结果之外的便捷读取，不重新分类。 */
    fun caseDisplayName(result: BlankResult): String = result.case.display

    /** 地上采样列表：保留原顺序，供趋势示意与峰值核对。 */
    fun aboveSamples(samples: List<BlankSample>): List<BlankSample> =
        samples.filter { it.side() == 1 }

    /** 有限值均值快照：与结果中均值同源，无有限值回 NaN。 */
    fun finiteMean(samples: List<BlankSample>): Double {
        val finite = extractFinite(samples)
        return if (finite.isEmpty()) Double.NaN else average(finite)
    }

    /** 结果是否极地形态：极昼极夜才按满空日处理，其余不推昼夜长度。 */
    fun isPolarResult(result: BlankResult): Boolean = result.isPolar

    /** 地下采样列表：保留原顺序，与地上列表对照。 */
    fun belowSamples(samples: List<BlankSample>): List<BlankSample> =
        samples.filter { it.side() == -1 }

    /** 地平采样条数：高度角恰为 0 的有限采样，单列不并入上下两侧。 */
    fun horizonCount(samples: List<BlankSample>): Int =
        samples.count { it.side() == 0 && it.finite() }

    /** 结果峰值时刻快照：无峰值回 -1，不另造默认分钟。 */
    fun peakMinuteOf(result: BlankResult): Int = result.peakMinute

    /** 有限采样峰值高度角快照：无有限值回 NaN，不伪造 0。 */
    fun peakAltitudeOf(result: BlankResult): Double = result.peakAltitude

    /** 采样列表是否非空：有元素才算有输入，空列表走 EMPTY 分支。 */
    fun hasSamples(samples: List<BlankSample>): Boolean = samples.isNotEmpty()

    /** 地下采样条数快照：与 belowSamples 同源计数，避免两处各写一遍过滤。 */
    fun belowCount(samples: List<BlankSample>): Int = belowSamples(samples).size
}
