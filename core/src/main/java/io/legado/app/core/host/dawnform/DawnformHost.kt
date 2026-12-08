package io.legado.app.core.host.dawnform

import kotlin.math.roundToInt

/**
 * 一日形态计算器（纯 JVM 可单测）：把高度角采样换算成昼长、最大高度角时刻、晨昏分界。
 *
 * 计算约定：
 * 1. 入参可能乱序，内部按分钟升序复制一份再算，不改动原列表；
 * 2. 昼长由高度角穿零的相邻采样线性插值得到，不假设正余弦曲线；
 * 3. 全在地上按极昼记 1440 分钟，全在地下按极夜记 0 分钟；
 * 4. 任何非法入参都落成错误码与默认对象，不抛异常。
 */
class DawnformHost {

    /**
     * 主入口：整批采样算一日形态。
     * 空列表与非法入参在排序、取峰与穿零插值之前先拦下，缺参或越界不会进入除零与相邻段推算。
     * @return 确定的 FormResult，code 标识成败；失败时形态字段为默认值。
     */
    fun compute(samples: List<SolarSample>): FormResult {
        // 空列表先兜住：没有采样就没有形态，直接回 EMPTY 对象，避免后续除零与取空。
        if (samples.isEmpty()) {
            return FormResult.empty("采样列表为空")
        }

        // 逐条校验：分钟越界优先判 BAD_MINUTE，高度角非有限判 BAD_ALTITUDE。
        // 为什么逐条而不是汇总：错误码要能定位是哪一类入参坏了，便于上层区分提示。
        val faultCode = validate(samples)
        if (faultCode != FormCode.OK) {
            return FormResult.invalid(faultCode, samples.size, FormCode.message(faultCode))
        }

        // 按分钟升序排序副本：穿零与峰值都依赖时间先后，乱序输入必须先归位。
        val ordered = samples.sortedBy { it.minute }
        val peak = pickPeak(ordered)
        val dawn = findCrossing(ordered, upward = true)
        val dusk = findCrossing(ordered, upward = false)
        val dayLength = resolveDayLength(ordered, dawn, dusk)
        val night = SolarSample.DAY_MINUTES - dayLength

        return FormResult(
            code = FormCode.OK,
            sampleCount = ordered.size,
            dayLengthMinutes = dayLength,
            peakMinute = peak.first,
            peakAltitude = peak.second,
            dawnMinute = dawn,
            duskMinute = dusk,
            nightMinutes = night,
            note = "采样 ${ordered.size} 条，昼长 $dayLength 分钟",
        )
    }

    /**
     * 整批校验：先查分钟越界，再查高度角非有限。
     * 两类错误分开回传，便于上游判断是时间轴坏了还是观测值坏了。
     */
    private fun validate(samples: List<SolarSample>): Int {
        val minuteFault = samples.firstOrNull { !it.minuteInRange() }
        if (minuteFault != null) return FormCode.BAD_MINUTE
        val altitudeFault = samples.firstOrNull { !it.altitudeFinite() }
        if (altitudeFault != null) return FormCode.BAD_ALTITUDE
        return FormCode.OK
    }

    /**
     * 取最大高度角及其时刻。
     * 并列时保留较早时刻：扫描只在严格更大时更新，相等不覆盖，符合先到先得的确定性。
     */
    private fun pickPeak(ordered: List<SolarSample>): Pair<Int, Double> {
        var bestMinute = -1
        var bestAltitude = Double.NaN
        for (sample in ordered) {
            // 首条直接落位；之后仅在严格更高时替换，并列保前者。
            if (bestMinute < 0 || sample.altitude > bestAltitude) {
                bestMinute = sample.minute
                bestAltitude = sample.altitude
            }
        }
        return bestMinute to bestAltitude
    }

    /**
     * 找高度角穿零的分钟。upward = true 找升穿（晨），false 找降穿（昏）。
     * 只在相邻两条采样间线性插值；跨多个采样段不推算，避免把缺口当连续曲线。
     * @return 分界分钟；未找到返回 -1。
     */
    private fun findCrossing(ordered: List<SolarSample>, upward: Boolean): Int {
        var boundary = -1
        for (index in 0 until ordered.size - 1) {
            val left = ordered[index]
            val right = ordered[index + 1]
            val crossed = if (upward) {
                // 升穿：左 ≤0、右 >0；左恰为 0 也算起点，归入本段处理。
                left.altitude <= 0.0 && right.altitude > 0.0
            } else {
                // 降穿：左 ≥0、右 <0；最后一次降穿才是黄昏分界，故持续覆盖。
                left.altitude >= 0.0 && right.altitude < 0.0
            }
            if (crossed) {
                boundary = interpolateZero(left, right)
                if (upward) {
                    // 晨分界只取第一次升穿，找到即可退出。
                    return boundary
                }
            }
        }
        return boundary
    }

    /** 相邻采样间高度角为 0 的分钟线性插值，四舍五入后钳回一日区间。 */
    private fun interpolateZero(left: SolarSample, right: SolarSample): Int {
        val span = right.altitude - left.altitude
        // span 为 0 理论上不会进入穿零分支，这里再兜底一次防除零。
        if (span == 0.0) return left.minute
        val ratio = (0.0 - left.altitude) / span
        val minute = left.minute + ratio * (right.minute - left.minute)
        return minute.roundToInt().coerceIn(0, SolarSample.DAY_MINUTES - 1)
    }

    /**
     * 由穿零结果定昼长。
     * 全在地上 → 1440；全在地下 → 0；混合时优先用晨昏都在的区间，缺一侧再按端点补齐。
     */
    private fun resolveDayLength(ordered: List<SolarSample>, dawn: Int, dusk: Int): Int {
        val allAbove = ordered.all { it.altitude > 0.0 }
        val allBelow = ordered.all { it.altitude <= 0.0 }
        if (allAbove) return SolarSample.DAY_MINUTES
        if (allBelow) return 0

        return when {
            // 晨昏分界齐全：昼长即昏减晨；若采样顺序异常导致昏早于晨，钳到 0。
            dawn >= 0 && dusk >= 0 -> (dusk - dawn).coerceAtLeast(0)
            // 只见晨不见昏：认为日出后一直留在地上，昼长补到当日结束。
            dawn >= 0 -> SolarSample.DAY_MINUTES - dawn
            // 只见昏不见晨：认为日出前已在地上，昼长从当日起点补到黄昏。
            dusk >= 0 -> dusk
            // 混合却无穿零：采样粒度太粗，保守记 0，交由 Stats 标低覆盖。
            else -> 0
        }
    }

    /** 地上条数：供统计与展示复用，口径与 Stats 的分组保持一致。 */
    fun countAbove(samples: List<SolarSample>): Int =
        samples.count { it.horizonSide() == 1 }

    /** 地下条数：地平不计入地下，单列地平条数避免重复对账。 */
    fun countBelow(samples: List<SolarSample>): Int =
        samples.count { it.horizonSide() == -1 }

    /** 地平条数：高度角恰为 0 的采样。 */
    fun countHorizon(samples: List<SolarSample>): Int =
        samples.count { it.horizonSide() == 0 }

    /** 昼长占一日比例：结果非法时回 0，外部直接展示不除零。 */
    fun dayRatio(result: FormResult): Double = result.dayRatio

    /** 夜长占一日比例：与昼长互补，凑成 1。 */
    fun nightRatio(result: FormResult): Double =
        if (!result.isOk) 0.0 else 1.0 - result.dayRatio
}
