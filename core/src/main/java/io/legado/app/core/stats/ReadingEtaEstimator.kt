package io.legado.app.core.stats

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToLong

/** 阅读进度单位：字符 / 页；同一推算内总量、位置、速度样本必须同单位，内核不做单位换算。 */
enum class ReadingUnit { CHARS, PAGES }

/** 推算结论置信档：高 / 中 / 低；档位由样本量、离散度、跨度共同决定，带宽随档收放。 */
enum class EtaConfidence { HIGH, MEDIUM, LOW }

/** 一条近期阅读速度样本（不可变）；speedPerMinute 每分钟推进量，≤0/NaN/无穷判无效；dayEpochMs 样本日时刻，为负判无效。 */
data class SpeedSample(
    val speedPerMinute: Double,
    val dayEpochMs: Long,
)

/** 推算入参（不可变）；时刻由调用方注入，内核不读时钟、不引日期库。startEpochMs 为 0 合法、负值不可受理；分段 true 时 dailyActiveMinutes 必须 > 0。 */
data class EtaParams(
    val totalAmount: Long,
    val currentPosition: Long,
    val unit: ReadingUnit,
    val startEpochMs: Long,
    val zoneOffsetMinutes: Int,
    val segmentedDaily: Boolean,
    val dailyActiveMinutes: Long?,
)

/** 样本 / 边界留痕条目；无效、离群、超量完成、跨度超限都必须留痕，禁止静默丢弃。kind 类别标签，sampleIndex 入参下标（结构级留痕为 null），detail 一句话说明。 */
data class EtaTrace(
    val kind: String,
    val sampleIndex: Int?,
    val detail: String,
)

/** 推算结果（不可变）；任何分支不返回 null、不抛异常。lowMinutes ≤ highMinutes 且恒 > 0（已完成除外）；dateOnly 时 finishEpochMs 只锚完成日本地零点；validSampleCount 第一段清洗后条数，cleanedSampleCount 离群后参与估速条数。 */
data class EtaEstimate(
    val remainingAmount: Long,
    val unit: ReadingUnit,
    val confidence: EtaConfidence,
    val pointMinutes: Double,
    val lowMinutes: Double,
    val highMinutes: Double,
    val finishEpochMs: Long,
    val completionDateKey: String,
    val crossDay: Boolean,
    val dateOnly: Boolean,
    val isCompleted: Boolean,
    val validSampleCount: Int,
    val cleanedSampleCount: Int,
    val sampleDayCount: Int,
    val samplingCaliber: String,
    val traces: List<EtaTrace>,
)

/** 封闭结果四态：可估算 / 样本稀少粗估 / 数据不足 / 不可受理，互斥；sealed 而非抛异常 / 返回 null，when 穷尽检查后才允许渲染。 */
sealed interface EtaOutcome {

    /** 正常态：样本达中置信及以上门槛，速度与区间已产出。 */
    data class Estimated(val estimate: EtaEstimate) : EtaOutcome

    /** 样本不足态：有效样本 1–2 条，低置信宽区间粗估，禁止按精确估值展示。 */
    data class SparseSamples(val estimate: EtaEstimate, val reason: String) : EtaOutcome

    /** 数据不足态：无有效样本 / 总量 0；不出速度、不填默认速度，留痕随结果回传。 */
    data class InsufficientData(val reason: String, val traces: List<EtaTrace>) : EtaOutcome

    /** 不可受理态：结构级入参非法；整批中止，不做推算。 */
    data class Rejected(val reason: String) : EtaOutcome
}

/**
 * 剩余时长推算与预计读完时刻纯函数内核：消费总量 + 位置 + 速度样本 + 起点时刻 + 偏移，产出剩余量、
 * 点估计与快慢区间、读完时刻 / 日期、跨天标记、置信档与采样口径。不读时钟 / 网络 / 文件。
 * 与 `compute/ReadingPaceEstimator` 分工：那件吃原始翻页事件算本段字 / 分与剩余分钟区间；本件吃
 * 已摘平的每分钟速度样本，做跨日加权、MAD 离群剔除、绝对时刻投影与分段日程推算。
 * 口径冻结：时刻 epoch 毫秒、偏移分钟；速度 ≤0 / 非有限 / 样本日为负判无效；离群按中位数 ±3·MAD；
 * 样本 <3 条降置信放宽区间，绝不出「0 分钟」假确定；分段阅读完成结论只落到日期。
 */
object ReadingEtaEstimator {

    // 阈值常量集中一处，禁散落魔法数。
    const val DAY_MS: Long = 86_400_000L // 一日毫秒数：24×60×60×1000
    const val MIN_OFFSET_MINUTES: Int = -720 // 偏移下限 UTC-12:00；与周累计件同一套偏移协议
    const val MAX_OFFSET_MINUTES: Int = 840 // 偏移上限 UTC+14:00
    const val HIGH_CONFIDENCE_SAMPLES: Int = 5 // 高置信清洗后样本条数门槛（含）
    const val MEDIUM_CONFIDENCE_SAMPLES: Int = 3 // 中置信门槛（含）；1–2 条落样本不足态
    const val MAD_MULTIPLIER: Double = 3.0 // 离群倍数：中位数 ± 倍数×MAD；3·MAD 与 3σ 同量级
    const val BAND_HIGH: Double = 0.20 // 高置信区间带宽（相对名义速度 ± 比例）
    const val BAND_MEDIUM: Double = 0.35 // 中置信区间带宽
    const val BAND_LOW: Double = 0.60 // 低置信带宽，最宽以避免假精确
    const val MIN_PACE_FLOOR: Double = 1.0 // 慢端速度下限（单位/分），防慢端压到 0 除零
    const val MAX_SPAN_DAYS: Long = 30 // 样本跨度上限（天），超限置信降一档
    const val MIN_ESTIMATE_MINUTES: Double = 1.0 / 60.0 // 剩余时长最小分钟数：1 秒，禁 0 分钟假确定
    private const val MS_PER_MINUTE: Double = 60_000.0 // 毫秒折算分钟除数
    private const val DISPERSION_HIGH_MAX: Double = 0.5 // 高置信离散度上限：MAD 占中位数比例

    private const val TRACE_INVALID_SPEED = "invalid-speed"
    private const val TRACE_INVALID_DAY = "invalid-day"
    private const val TRACE_NOT_FINITE = "not-finite"
    private const val TRACE_OUTLIER = "outlier"
    private const val TRACE_MAD_DEGENERATE = "mad-degenerate"
    private const val TRACE_CLEANED_FALLBACK = "cleaned-fallback"
    private const val TRACE_OVERSHOOT = "overshoot"
    private const val TRACE_SPAN_WIDE = "span-wide"

    private const val REASON_TOTAL_NEGATIVE = "总量为负"
    private const val REASON_POSITION_NEGATIVE = "当前位置为负"
    private const val REASON_START_NEGATIVE = "起点时刻为负"
    private const val REASON_OFFSET_OUT_OF_RANGE = "时区偏移超出 [$MIN_OFFSET_MINUTES, $MAX_OFFSET_MINUTES]"
    private const val REASON_SEGMENTED_DAILY_MISSING = "按天分段阅读缺少每天可读分钟数"
    private const val REASON_SEGMENTED_DAILY_NON_POSITIVE = "每天可读分钟数必须大于 0"
    private const val REASON_TOTAL_ZERO = "总量为 0，无阅读内容可推算"
    private const val REASON_NO_VALID_SAMPLE = "无有效速度样本，无法推算剩余时长"

    // 推算入口：结构校验 → 清洗无效样本 → MAD 离群剔除 → 日均衡名义速度 → 置信档与带宽 → 时刻投影。纯函数。
    fun estimate(params: EtaParams, samples: List<SpeedSample>): EtaOutcome {
        validateParams(params)?.let { return EtaOutcome.Rejected(it) }
        if (params.totalAmount == 0L) {
            return EtaOutcome.InsufficientData(REASON_TOTAL_ZERO, emptyList())
        }
        val remaining = params.totalAmount - params.currentPosition
        val traces = mutableListOf<EtaTrace>()
        if (remaining < 0L) {
            traces += EtaTrace(
                TRACE_OVERSHOOT, null,
                "当前位置 ${params.currentPosition} 超过总量 ${params.totalAmount}，按已完成处理",
            )
        }
        if (remaining <= 0L) {
            val completed = EtaEstimate(
                remainingAmount = 0L,
                unit = params.unit,
                confidence = EtaConfidence.HIGH,
                pointMinutes = 0.0,
                lowMinutes = 0.0,
                highMinutes = 0.0,
                finishEpochMs = params.startEpochMs,
                completionDateKey = dateKeyFor(params.startEpochMs, params.zoneOffsetMinutes),
                crossDay = false,
                dateOnly = false,
                isCompleted = true,
                validSampleCount = 0,
                cleanedSampleCount = 0,
                sampleDayCount = 0,
                samplingCaliber = "已完成：剩余量为 0，未参与速度样本推算",
                traces = traces.toList(),
            )
            return EtaOutcome.Estimated(completed)
        }

        val cleaned = cleanSamples(samples, traces)
        val valid = cleaned.kept
        if (valid.isEmpty()) { // 无有效样本落数据不足，不填默认速度
            return EtaOutcome.InsufficientData(REASON_NO_VALID_SAMPLE, traces.toList())
        }

        val pace = paceByDayBalanced(valid, params.zoneOffsetMinutes)
        val spanDays = sampleSpanDays(valid)
        var confidence = confidenceOf(valid.size, dispersionOf(valid))
        if (spanDays > MAX_SPAN_DAYS) {
            traces += EtaTrace(
                TRACE_SPAN_WIDE, null,
                "样本跨度 $spanDays 天 > 上限 $MAX_SPAN_DAYS 天，置信降一档",
            )
            confidence = downgrade(confidence)
        }

        val band = bandOf(confidence)
        val pointMinutes = remaining / pace
        val fastPace = (pace * (1.0 + band)).coerceAtLeast(MIN_PACE_FLOOR)
        val slowPace = (pace * (1.0 - band)).coerceAtLeast(MIN_PACE_FLOOR)
        val lowMinutes = (remaining / fastPace).coerceAtLeast(MIN_ESTIMATE_MINUTES)
        val highMinutes = (remaining / slowPace).coerceAtLeast(lowMinutes)
        val sampleDayCount = valid.distinctBy { dateKeyFor(it.dayEpochMs, params.zoneOffsetMinutes) }.size

        val projection = projectFinish(
            startEpochMs = params.startEpochMs,
            zoneOffsetMinutes = params.zoneOffsetMinutes,
            pointMinutes = pointMinutes,
            segmentedDaily = params.segmentedDaily,
            dailyActiveMinutes = params.dailyActiveMinutes ?: 0L,
        )

        val estimate = EtaEstimate(
            remainingAmount = remaining,
            unit = params.unit,
            confidence = confidence,
            pointMinutes = pointMinutes,
            lowMinutes = lowMinutes,
            highMinutes = highMinutes,
            finishEpochMs = projection.finishEpochMs,
            completionDateKey = projection.dateKey,
            crossDay = projection.crossDay,
            dateOnly = params.segmentedDaily,
            isCompleted = false,
            validSampleCount = cleaned.firstStage.size,
            cleanedSampleCount = valid.size,
            sampleDayCount = sampleDayCount,
            samplingCaliber = buildCaliber(valid.size, sampleDayCount, band, confidence, params.segmentedDaily),
            traces = traces.toList(),
        )

        return if (valid.size < MEDIUM_CONFIDENCE_SAMPLES) {
            EtaOutcome.SparseSamples(
                estimate,
                "有效样本 ${valid.size} 条 < 下限 $MEDIUM_CONFIDENCE_SAMPLES 条，低置信粗估",
            )
        } else {
            EtaOutcome.Estimated(estimate)
        }
    }

    // ---- 内部实现 ----

    // 结构入参校验；合法返回 null，非法返回中文原因短句。
    private fun validateParams(params: EtaParams): String? {
        if (params.totalAmount < 0L) return REASON_TOTAL_NEGATIVE
        if (params.currentPosition < 0L) return REASON_POSITION_NEGATIVE
        if (params.startEpochMs < 0L) return REASON_START_NEGATIVE
        if (params.zoneOffsetMinutes < MIN_OFFSET_MINUTES || params.zoneOffsetMinutes > MAX_OFFSET_MINUTES) {
            return REASON_OFFSET_OUT_OF_RANGE
        }
        if (params.segmentedDaily) {
            val daily = params.dailyActiveMinutes ?: return REASON_SEGMENTED_DAILY_MISSING
            if (daily <= 0L) return REASON_SEGMENTED_DAILY_NON_POSITIVE
        }
        return null
    }

    // 清洗结果：第一段有效样本与离群剔除后参与估速的样本，两个条数分别回传。
    private data class Cleaned(
        val firstStage: List<SpeedSample>,
        val kept: List<SpeedSample>,
    )

    // 两段清洗：先剔非正 / 非有限 / 负日期；再按中位数 ±3·MAD 剔离群；离群后为空回退第一段并留痕。
    private fun cleanSamples(samples: List<SpeedSample>, traces: MutableList<EtaTrace>): Cleaned {
        val valid = mutableListOf<SpeedSample>()
        samples.forEachIndexed { index, sample ->
            when {
                !sample.speedPerMinute.isFinite() -> traces += EtaTrace(
                    TRACE_NOT_FINITE, index, "速度值 ${sample.speedPerMinute} 非有限（NaN / 无穷），判无效",
                )

                sample.speedPerMinute <= 0.0 -> traces += EtaTrace(
                    TRACE_INVALID_SPEED, index, "速度 ${sample.speedPerMinute} ≤ 0，判无效样本",
                )

                sample.dayEpochMs < 0L -> traces += EtaTrace(
                    TRACE_INVALID_DAY, index, "样本日时刻 ${sample.dayEpochMs} 为负，判无效样本",
                )

                else -> valid += sample
            }
        }

        if (valid.size <= 1) return Cleaned(valid.toList(), valid.toList())

        val center = median(valid.map { it.speedPerMinute })
        val mad = medianAbsDev(valid.map { it.speedPerMinute }, center)
        if (mad == 0.0) {
            traces += EtaTrace(TRACE_MAD_DEGENERATE, null, "MAD 为 0（样本速度集中），不做离群剔除")
            return Cleaned(valid.toList(), valid.toList())
        }

        val lower = center - MAD_MULTIPLIER * mad
        val upper = center + MAD_MULTIPLIER * mad
        val kept = mutableListOf<SpeedSample>()
        valid.forEachIndexed { index, sample ->
            if (sample.speedPerMinute < lower || sample.speedPerMinute > upper) {
                traces += EtaTrace(
                    TRACE_OUTLIER, index,
                    "速度 ${sample.speedPerMinute} 落在中位数 $center ± ${MAD_MULTIPLIER}·MAD（[$lower, $upper]）之外，判离群",
                )
            } else {
                kept += sample
            }
        }
        if (kept.isEmpty()) {
            traces += EtaTrace(TRACE_CLEANED_FALLBACK, null, "离群剔除后样本为空，回退第一段有效样本继续粗估")
            return Cleaned(valid.toList(), valid.toList())
        }
        return Cleaned(valid.toList(), kept.toList())
    }

    // 中位数；偶数条取中间两值平均。
    private fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    // 中位绝对偏差：各值与中位数之差绝对值的中位数。
    private fun medianAbsDev(values: List<Double>, center: Double): Double =
        median(values.map { abs(it - center) })

    // 跨日加权：先按本地日分组取日均，再对日均值取平均，避免采样密集的一天主导名义速度。
    private fun paceByDayBalanced(samples: List<SpeedSample>, zoneOffsetMinutes: Int): Double {
        val byDay = LinkedHashMap<String, MutableList<Double>>()
        for (sample in samples) {
            val key = dateKeyFor(sample.dayEpochMs, zoneOffsetMinutes)
            byDay.getOrPut(key) { mutableListOf() } += sample.speedPerMinute
        }
        val dayMeans = byDay.values.map { day -> day.sum() / day.size }
        return dayMeans.sum() / dayMeans.size
    }

    // 样本跨度（天）：首日与末日时刻差按整日向上取整；单条为 0。
    private fun sampleSpanDays(samples: List<SpeedSample>): Long {
        if (samples.isEmpty()) return 0L
        val diffMs = samples.maxOf { it.dayEpochMs } - samples.minOf { it.dayEpochMs }
        return if (diffMs <= 0L) 0L else ceil(diffMs.toDouble() / DAY_MS).toLong()
    }

    // 离散度：MAD 占中位数比例；中位数 ≤0 由上游清洗兜底，此处保守取 1。
    private fun dispersionOf(samples: List<SpeedSample>): Double {
        val values = samples.map { it.speedPerMinute }
        val center = median(values)
        if (center <= 0.0) return 1.0
        return medianAbsDev(values, center) / center
    }

    // 置信档门槛：≥5 且离散度 ≤0.5 为高；3–4 为中；1–2 为低。跨度降级由调用方单走一次。
    private fun confidenceOf(cleanedCount: Int, dispersion: Double): EtaConfidence = when {
        cleanedCount >= HIGH_CONFIDENCE_SAMPLES && dispersion <= DISPERSION_HIGH_MAX -> EtaConfidence.HIGH
        cleanedCount >= MEDIUM_CONFIDENCE_SAMPLES -> EtaConfidence.MEDIUM
        else -> EtaConfidence.LOW
    }

    // 置信降一档：高→中、中→低、低保持低。
    private fun downgrade(confidence: EtaConfidence): EtaConfidence = when (confidence) {
        EtaConfidence.HIGH -> EtaConfidence.MEDIUM
        EtaConfidence.MEDIUM -> EtaConfidence.LOW
        EtaConfidence.LOW -> EtaConfidence.LOW
    }

    // 区间带宽按置信档取常量；低置信最宽。
    private fun bandOf(confidence: EtaConfidence): Double = when (confidence) {
        EtaConfidence.HIGH -> BAND_HIGH
        EtaConfidence.MEDIUM -> BAND_MEDIUM
        EtaConfidence.LOW -> BAND_LOW
    }

    // 完成时刻 / 日期投影。非分段：起点 + 点估计时长，饱和加法防溢出；分段：按会话数排到完成日，只给日期。
    private fun projectFinish(
        startEpochMs: Long,
        zoneOffsetMinutes: Int,
        pointMinutes: Double,
        segmentedDaily: Boolean,
        dailyActiveMinutes: Long,
    ): FinishProjection {
        val startDayIndex = localDayIndex(startEpochMs, zoneOffsetMinutes)

        if (!segmentedDaily) {
            val finishMs = saturatedAdd(startEpochMs, (pointMinutes * MS_PER_MINUTE).roundToLong())
            return FinishProjection(
                finishEpochMs = finishMs,
                dateKey = dateKeyFor(finishMs, zoneOffsetMinutes),
                crossDay = localDayIndex(finishMs, zoneOffsetMinutes) != startDayIndex,
            )
        }

        val sessions = ceil(pointMinutes / dailyActiveMinutes.toDouble()).toLong().coerceAtLeast(1L)
        val completionDayIndex = startDayIndex + (sessions - 1L)
        val finishMs = completionDayIndex * DAY_MS - zoneOffsetMinutes * 60_000L
        return FinishProjection(
            finishEpochMs = finishMs,
            dateKey = dateKeyFor(completionDayIndex * DAY_MS - zoneOffsetMinutes * 60_000L, zoneOffsetMinutes),
            crossDay = completionDayIndex != startDayIndex,
        )
    }

    // 完成时刻投影载体。
    private data class FinishProjection(
        val finishEpochMs: Long,
        val dateKey: String,
        val crossDay: Boolean,
    )

    // 饱和加法：溢出钳到 Long 边界，不抛溢出异常。
    private fun saturatedAdd(a: Long, b: Long): Long {
        val sum = a + b
        return when {
            b > 0L && sum < a -> Long.MAX_VALUE
            b < 0L && sum > a -> Long.MIN_VALUE
            else -> sum
        }
    }

    // 本地日历日序号：epoch 毫秒平移偏移后整日向下取整；负纪元由 floorDiv 兜住。
    private fun localDayIndex(epochMs: Long, zoneOffsetMinutes: Int): Long =
        (epochMs + zoneOffsetMinutes * 60_000L).floorDiv(DAY_MS)

    // 由 epoch 毫秒与偏移取本地日期键 `yyyy-MM-dd`。
    private fun dateKeyFor(epochMs: Long, zoneOffsetMinutes: Int): String {
        val (year, month, day) = dayIndexToYmd(localDayIndex(epochMs, zoneOffsetMinutes))
        return "%04d-%02d-%02d".format(year, month, day)
    }

    // 日序号 → 公历年 / 月 / 日：400 年周期（146097 天）回推，纯算术，支持负日序号。
    private fun dayIndexToYmd(dayIndex: Long): Triple<Long, Int, Int> {
        val cycle = 146097L
        var year = 1970L
        var d = dayIndex
        val c = if (d >= 0L) d / cycle else -((-d + cycle - 1L) / cycle)
        year += c * 400L
        d -= c * cycle
        var y = year
        while (true) {
            val yearLen = if (isLeapYear(y)) 366L else 365L
            if (d < yearLen) break
            d -= yearLen
            y += 1L
        }
        val monthDays = intArrayOf(31, if (isLeapYear(y)) 29 else 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
        var acc = 0L
        var month = 1
        var day = 1
        for (i in monthDays.indices) {
            if (d < acc + monthDays[i]) {
                month = i + 1
                day = (d - acc + 1).toInt()
                break
            }
            acc += monthDays[i]
        }
        return Triple(y.toLong(), month.toInt(), day.toInt())
    }

    // 闰年判定：四年一闰、百年不闰、四百年再闰。
    private fun isLeapYear(year: Long): Boolean =
        year % 4L == 0L && (year % 100L != 0L || year % 400L == 0L)

    // 组装本次采样口径说明，随结果回传供回源展示。
    private fun buildCaliber(
        validCount: Int,
        dayCount: Int,
        band: Double,
        confidence: EtaConfidence,
        segmentedDaily: Boolean,
    ): String {
        val bandPercent = (band * 100).toInt()
        val schedule = if (segmentedDaily) "分段阅读：完成结论只给日期" else "连续阅读：给预计时刻"
        return "样本窗口：有效 $validCount 条 / 跨 $dayCount 日；离群剔除：中位数 ±${MAD_MULTIPLIER}·MAD；" +
            "区间带宽：±$bandPercent%；慢端兜底速度 $MIN_PACE_FLOOR/分；置信档：$confidence；$schedule"
    }
}
