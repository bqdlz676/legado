package io.legado.app.core.host.noonstep

/**
 * 分段 Host：把一日按高度角切成 夜 / 晨蒙 / 昼 / 暮蒙 / 夜 五带。
 * 纯数学判据，不读系统时钟；等值归属在 assign 中写死，保证多端口径一致。
 */
class SolarStepHost {

    private val dayMinutes = 1440
    private val twilightThreshold = -6.0

    /**
     * 落段判定（写死的等值归属）：
     * altitude ≥ 0 → DAY；-6 ≤ altitude < 0 → 蒙影；altitude < -6 → NIGHT。
     * altitude == 0 归昼段；altitude == -6 归蒙影段；NaN 兜底归夜段，避免空态崩溃。
     */
    fun assign(minute: Int, altitude: Double): SolarSegment {
        if (altitude.isNaN()) return SolarSegment.NIGHT
        if (altitude >= 0.0) return SolarSegment.DAY
        if (altitude >= twilightThreshold) {
            // 蒙影细分：以 720 分钟（正午）为界，前半为晨蒙，后半为暮蒙；正午归属晨蒙。
            return if (minute <= dayMinutes / 2) SolarSegment.DAWN_TWILIGHT else SolarSegment.DUSK_TWILIGHT
        }
        return SolarSegment.NIGHT
    }

    /**
     * 入参校验：分钟必须落在 0..1439；越界返回带原因的校验结果。
     * 校验只标记不抛异常，分段仍按已有样本继续，便于上层定位脏数据。
     */
    fun validate(samples: List<SolarStepSample>): StepValidation {
        if (samples.isEmpty()) return StepValidation(true, "空采样")
        for (s in samples) {
            if (s.minute < 0 || s.minute >= dayMinutes) {
                return StepValidation(false, "分钟越界: ${s.minute}")
            }
        }
        return StepValidation(true, "校验通过")
    }

    /**
     * 主入口：先按分钟排序（输入乱序不影响结果），再逐点落段并提取边界。
     * 边界取阈值穿越的首个/末个样本分钟；无样本达到阈值记 -1。
     */
    fun split(samples: List<SolarStepSample>): SolarStepPlan {
        val validation = validate(samples)
        if (samples.isEmpty()) {
            val emptyBoundary = SolarStepBoundary(-1, -1, -1, -1)
            return SolarStepPlan(emptyBoundary, emptyList(), 0, validation)
        }
        // 内部排序保证边界提取与落段顺序稳定；原列表不被修改。
        val ordered = samples.sortedBy { it.minute }
        val points = ordered.map {
            SolarStepPoint(it.minute, it.altitude, assign(it.minute, it.altitude))
        }
        val finite = ordered.filter { !it.altitude.isNaN() }
        val day = finite.filter { it.altitude >= 0.0 }
        val twilight = finite.filter { it.altitude >= twilightThreshold }
        val boundary = SolarStepBoundary(
            dawnTwilightStart = if (twilight.isEmpty()) -1 else twilight.minOf { it.minute },
            dayStart = if (day.isEmpty()) -1 else day.minOf { it.minute },
            dayEnd = if (day.isEmpty()) -1 else day.maxOf { it.minute },
            duskTwilightEnd = if (twilight.isEmpty()) -1 else twilight.maxOf { it.minute }
        )
        return SolarStepPlan(boundary, points, samples.size, validation)
    }

    /**
     * 落位查询：找到不晚于目标分钟的最近样本；无前趋样本则取最早样本。
     * 适用条件：采样稀疏时用最近邻代表该时刻光段，判定结果确定可复现。
     */
    fun locate(samples: List<SolarStepSample>, minute: Int): SolarSegment {
        if (samples.isEmpty()) return SolarSegment.NIGHT
        val ordered = samples.sortedBy { it.minute }
        val before = ordered.lastOrNull { it.minute <= minute } ?: ordered.first()
        return assign(before.minute, before.altitude)
    }

    /**
     * 由边界推导一日五带；缺失边界产生时长为 0 的空带，保证五带结构恒定。
     * 夜段被晨前、暮后拆成两条，分别落在一日两端。
     */
    fun bands(plan: SolarStepPlan): List<SolarBand> {
        val b = plan.boundary
        val nightBefore = band(SolarSegment.NIGHT, 0, b.dawnTwilightStart)
        val dawn = band(SolarSegment.DAWN_TWILIGHT, b.dawnTwilightStart, b.dayStart)
        val day = band(SolarSegment.DAY, b.dayStart, b.dayEnd)
        val dusk = band(SolarSegment.DUSK_TWILIGHT, b.dayEnd, b.duskTwilightEnd)
        val nightAfter = band(SolarSegment.NIGHT, b.duskTwilightEnd, dayMinutes)
        return listOf(nightBefore, dawn, day, dusk, nightAfter)
    }

    /** 多数落段：统计各标签样本数，取计数最高者；等值按枚举序靠前，结果确定。 */
    fun majority(plan: SolarStepPlan): SolarSegment {
        if (plan.points.isEmpty()) return SolarSegment.NIGHT
        val counts = plan.points.groupingBy { it.segment }.eachCount()
        return counts.entries.sortedWith(
            compareByDescending<Map.Entry<SolarSegment, Int>> { it.value }
                .thenBy { it.key.ordinal }
        ).first().key
    }

    /** 通用时间带构造：端点缺失或逆序时时长记 0，起止端点原样保留便于排查。 */
    private fun band(segment: SolarSegment, from: Int, to: Int): SolarBand {
        val duration = if (from < 0 || to < 0 || to < from) 0 else to - from
        return SolarBand(segment, from, to, duration)
    }
}
