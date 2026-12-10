package io.legado.app.core.host.kilnform

/**
 * 火候曲线主机：由时间-温度采样算出升温速率、恒温段数与峰值偏移。
 *
 * 排版约定：
 * 1. 校验顺序先于计算：空序列 → 非有限值 → 时间单调性 → 温度区间 → 单点降级。
 * 2. 升温速率只累计正斜率段，冷却段不抬高温控节奏均值；同时间戳配对跳过除零。
 * 3. 恒温段按相邻温差容差识别，连续持平并入同一段，段数取极大段个数。
 * 4. 纯 JVM：无平台依赖与协程，时间由入参携带，不读系统时钟。
 */
class KilnFormHost {

    /** 依据模型输入解析火候曲线，返回四态之一；非法入参以错误码收口，不抛异常。 */
    fun resolve(model: KilnFormModel): KilnFormState {
        val samples = model.samples

        // 空序列先于一切计算拦截：没有参照点，min/max 与速率都无从定义。
        if (samples.isEmpty()) {
            val stats = KilnFormStats.Empty.copy(errorCode = KilnFormStats.CODE_EMPTY)
            return KilnFormState.Empty("采样序列为空：无法建立温度参照系")
        }

        // 非有限值扫描：NaN 与无穷会污染均值与比较，先整段拦下并给出错误码。
        for (sample in samples) {
            if (!sample.temp.isFinite()) {
                val stats = KilnFormStats.Empty.copy(errorCode = KilnFormStats.CODE_NONFINITE)
                return KilnFormState.Failed(stats, "温度含非有限值：timeMs=${sample.timeMs}")
            }
        }

        // 时间单调性：曲线必须沿时间非降，回退段会让时间差与峰值偏移失去意义。
        for (index in 1 until samples.size) {
            if (samples[index].timeMs < samples[index - 1].timeMs) {
                val stats = KilnFormStats.Empty.copy(errorCode = KilnFormStats.CODE_NONMONOTONIC)
                return KilnFormState.Failed(stats, "时间戳非降序：index=$index")
            }
        }

        // 温度区间：越出物理可行区间直接判失败，不把越界值混入统计均值。
        for (sample in samples) {
            if (sample.temp < KilnFormStats.MIN_TEMP || sample.temp > KilnFormStats.MAX_TEMP) {
                val stats = KilnFormStats.Empty.copy(errorCode = KilnFormStats.CODE_OUTOFRANGE)
                return KilnFormState.Failed(stats, "温度越界：temp=${sample.temp}")
            }
        }

        // 单点降级：极值可取但速率、恒温段、时间偏移均无相邻配对，退化为零值对象。
        if (samples.size == 1) {
            val only = samples[0]
            val stats = KilnFormStats(
                sampleCount = 1,
                validCount = 1,
                firstTemp = only.temp,
                lastTemp = only.temp,
                minTemp = only.temp,
                maxTemp = only.temp,
                peakTemp = only.temp,
                averageTemp = only.temp,
                peakTimeOffsetMs = 0L,
                timeSpanMs = 0L,
                meanRiseRatePerSec = 0.0,
                steepestRisePerSec = 0.0,
                risingSegmentCount = 0,
                coolingSegmentCount = 0,
                plateauCount = 0,
                peakShiftSec = 0.0,
                ambientHeadroom = only.temp - model.ambientTemp,
                trend = KilnFormTrend.FLAT.name,
                peakRatio = 1.0,
                fluctuation = 0.0,
                longestPlateauMs = 0L,
                rateBand = KilnFormStats.BAND_IDLE,
                peakIsTerminal = true,
                errorCode = KilnFormStats.CODE_SINGLE
            )
            return KilnFormState.Degraded(stats, "仅单点：速率与分段指标不可展开")
        }

        val stats = compute(samples, model.ambientTemp)
        return KilnFormState.Ready(stats)
    }

    /** 多点曲线的全部统计量：极值、均值、正斜率均值与最陡段、升冷却段数、峰值偏移。 */
    private fun compute(samples: List<KilnFormSample>, ambientTemp: Double): KilnFormStats {
        // 首轮扫极值与温度和：峰值取首个达到最高温的采样点，保证同峰时刻归属确定。
        var minTemp = samples[0].temp
        var maxTemp = samples[0].temp
        var peakTimeMs = samples[0].timeMs
        var tempSum = 0.0
        val firstTime = samples.first().timeMs
        val lastTime = samples.last().timeMs
        for (sample in samples) {
            tempSum += sample.temp
            if (sample.temp < minTemp) minTemp = sample.temp
            if (sample.temp > maxTemp) {
                maxTemp = sample.temp
                peakTimeMs = sample.timeMs
            }
        }
        val averageTemp = tempSum / samples.size

        // 相邻配对分类：正斜率计入升温与最陡段，负斜率计入冷却，持平两头不计。
        var riseSum = 0.0
        var riseCount = 0
        var coolingCount = 0
        var steepestRise = 0.0
        var plateauCount = 0
        var previousFlat = false
        var flatStartMs = 0L
        var longestPlateauMs = 0L
        for (index in 1 until samples.size) {
            val before = samples[index - 1]
            val after = samples[index]
            val deltaTemp = after.temp - before.temp
            val deltaMs = after.timeMs - before.timeMs
            if (deltaMs > 0L) {
                val slope = deltaTemp / (deltaMs / 1000.0)
                if (slope > 0.0) {
                    riseSum += slope
                    riseCount += 1
                    if (slope > steepestRise) steepestRise = slope
                } else if (slope < 0.0) {
                    coolingCount += 1
                }
            }
            // 恒温判定：温差绝对值在容差内即持平；新起一段才计数，连续持平不重复计。
            val isFlat = kotlin.math.abs(deltaTemp) <= KilnFormStats.PLATEAU_TOLERANCE
            if (isFlat) {
                if (!previousFlat) {
                    plateauCount += 1
                    flatStartMs = before.timeMs
                }
                val runMs = after.timeMs - flatStartMs
                if (runMs > longestPlateauMs) longestPlateauMs = runMs
            }
            previousFlat = isFlat
        }
        val meanRise = if (riseCount > 0) riseSum / riseCount else 0.0

        // 走向归类：升降互见为 MIXED；只有一侧为 RISING/FALLING；配对全持平为 FLAT。
        val trend = when {
            riseCount > 0 && coolingCount > 0 -> KilnFormTrend.MIXED
            riseCount > 0 -> KilnFormTrend.RISING
            coolingCount > 0 -> KilnFormTrend.FALLING
            else -> KilnFormTrend.FLAT
        }

        // 峰位比：峰值在全幅波动中的相对位置；无波动时记 1.0，避免除零后得 NaN。
        val fluctuation = maxTemp - minTemp
        val peakRatio = if (fluctuation > 0.0) (maxTemp - minTemp) / fluctuation else 1.0

        // 速率档：无升温记 IDLE，均值低于阈值记 GENTLE，达到及以上记 FAST；分界归快升。
        val rateBand = when {
            riseCount == 0 -> KilnFormStats.BAND_IDLE
            meanRise < KilnFormStats.GENTLE_LIMIT -> KilnFormStats.BAND_GENTLE
            else -> KilnFormStats.BAND_FAST
        }

        // 峰值是否落在末端：末点即峰说明曲线一路冲到顶，保温与冷却段无从衔接。
        val firstTime = samples.first().timeMs
        val lastTime = samples.last().timeMs
        val peakIsTerminal = peakTimeMs == lastTime

        // 峰值偏移：峰值时刻减时间轴中点，折成秒；右偏为正，左偏为负。
        val midpointMs = (firstTime + lastTime) / 2.0
        val peakShiftSec = (peakTimeMs - midpointMs) / 1000.0

        // 环境余量：峰值高出基准温多少，为后续保温段设定留参照；基准温非法时 Host 不兜底。
        val ambientHeadroom = maxTemp - ambientTemp

        return KilnFormStats(
            sampleCount = samples.size,
            validCount = samples.size,
            firstTemp = samples.first().temp,
            lastTemp = samples.last().temp,
            minTemp = minTemp,
            maxTemp = maxTemp,
            peakTemp = maxTemp,
            averageTemp = averageTemp,
            peakTimeOffsetMs = peakTimeMs - firstTime,
            timeSpanMs = lastTime - firstTime,
            meanRiseRatePerSec = meanRise,
            steepestRisePerSec = steepestRise,
            risingSegmentCount = riseCount,
            coolingSegmentCount = coolingCount,
            plateauCount = plateauCount,
            peakShiftSec = peakShiftSec,
            ambientHeadroom = ambientHeadroom,
            trend = trend.name,
            peakRatio = peakRatio,
            fluctuation = fluctuation,
            longestPlateauMs = longestPlateauMs,
            rateBand = rateBand,
            peakIsTerminal = peakIsTerminal,
            errorCode = 0
        )
    }
}
