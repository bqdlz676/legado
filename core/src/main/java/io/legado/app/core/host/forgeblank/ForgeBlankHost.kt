package io.legado.app.core.host.forgeblank

/**
 * 兜底曲线主机：六种输入形态各回确定对象，不返回 null、不抛异常。
 *
 * 排版约定：
 * 1. 分流顺序：空曲线 → 非法时间 → 全 NaN → 单点 → 恒温 → 极陡 → 极缓 → 混合。
 * 2. 非有限温度只跳过该点参与的配对，不整批判死；无有限点时极值与均值落 0.0。
 * 3. 同时间戳配对跳过速率计算，避免除零；斜率只在有限点之间取。
 * 4. 纯 JVM：无平台依赖与协程，时间由 nowMs 入参携带，不读系统时钟。
 */
class ForgeBlankHost {

    /** 解析兜底曲线：任何输入都回 Result 或 Invalid，stats 字段全非空。 */
    fun resolve(model: ForgeBlankModel): ForgeBlankState {
        val samples = model.samples

        // 空曲线：点数为零，直接回空形态对象，极值与速率落默认零值。
        if (samples.isEmpty()) {
            val stats = ForgeBlankStats(
                archetype = ForgeBlankStats.ARCH_EMPTY,
                sampleCount = 0,
                finiteCount = 0,
                errorCode = 0
            )
            return ForgeBlankState.Result(stats)
        }

        // 非法时间扫描：负时间戳时间轴不成立；温度侧仍按可算部分回对象，不抛异常。
        for (sample in samples) {
            if (sample.timeMs < 0L) {
                val stats = ForgeBlankStats.Empty.copy(
                    sampleCount = samples.size,
                    errorCode = ForgeBlankStats.CODE_INVALID_TIME
                )
                return ForgeBlankState.Invalid(stats, "时间戳为负：timeMs=${sample.timeMs}")
            }
        }

        val stats = classify(samples)
        return ForgeBlankState.Result(stats)
    }

    /** 是否极端速率档：极陡或极缓都算极端，普通混合与持平不算。 */
    fun isExtreme(stats: ForgeBlankStats): Boolean =
        stats.steepBand == ForgeBlankStats.BAND_STEEP || stats.steepBand == ForgeBlankStats.BAND_GRADUAL

    /** 形态中文标签：展示层直读，不把形态枚举名散到界面文案里。 */
    fun archetypeLabel(archetype: String): String = when (archetype) {
        ForgeBlankStats.ARCH_EMPTY -> "空曲线"
        ForgeBlankStats.ARCH_SINGLE -> "单点"
        ForgeBlankStats.ARCH_CONSTANT -> "恒温"
        ForgeBlankStats.ARCH_ALL_NAN -> "全 NaN"
        ForgeBlankStats.ARCH_STEEP -> "极陡"
        ForgeBlankStats.ARCH_GRADUAL -> "极缓"
        else -> "混合"
    }

    /** 速率档中文标签：展示层直读，与 steepBand 取值逐位对应。 */
    fun bandLabel(stats: ForgeBlankStats): String = when (stats.steepBand) {
        ForgeBlankStats.BAND_STEEP -> "极陡"
        ForgeBlankStats.BAND_GRADUAL -> "极缓"
        ForgeBlankStats.BAND_FLAT -> "持平"
        else -> "普通"
    }

    /** 形态分流与指标计算：先数有限点，再按单点 / 恒温 / 极陡 / 极缓 / 混合归类。 */
    private fun classify(samples: List<ForgeBlankSample>): ForgeBlankStats {
        val finite = samples.filter { it.temp.isFinite() }
        val finiteCount = finite.size

        // 全 NaN：没有有限点可立参照系，极值均值落零，形态固定为 ALL_NAN。
        if (finiteCount == 0) {
            return ForgeBlankStats(
                archetype = ForgeBlankStats.ARCH_ALL_NAN,
                sampleCount = samples.size,
                finiteCount = 0,
                minTemp = 0.0,
                maxTemp = 0.0,
                avgTemp = 0.0,
                steepBand = ForgeBlankStats.BAND_NONE,
                trend = "FLAT",
                errorCode = 0
            )
        }

        // 单点：极值即该点，速率与偏移无配对可算，退化为确定零值。
        if (finiteCount == 1) {
            val only = finite[0]
            return ForgeBlankStats(
                archetype = ForgeBlankStats.ARCH_SINGLE,
                sampleCount = samples.size,
                finiteCount = finiteCount,
                minTemp = only.temp,
                maxTemp = only.temp,
                avgTemp = only.temp,
                peakOffsetMs = 0L,
                steepBand = ForgeBlankStats.BAND_NONE,
                trend = "FLAT",
                firstTemp = only.temp,
                lastTemp = only.temp,
                finiteRatio = 1.0,
                hasFinite = true,
                errorCode = 0
            )
        }

        // 有限点极值与均值：只在有限点上取和，NaN 不进均值。
        var minTemp = finite[0].temp
        var maxTemp = finite[0].temp
        var tempSum = 0.0
        var peakTimeMs = finite[0].timeMs
        for (point in finite) {
            tempSum += point.temp
            if (point.temp < minTemp) minTemp = point.temp
            if (point.temp > maxTemp) {
                maxTemp = point.temp
                peakTimeMs = point.timeMs
            }
        }
        val avgTemp = tempSum / finiteCount

        // 配对斜率：只连有限点；dt 为零跳过；分别累计正斜率与负斜率。
        var riseSum = 0.0
        var riseCount = 0
        var fallCount = 0
        var maxRise = 0.0
        var maxFall = 0.0
        var previous: ForgeBlankSample? = null
        for (point in finite) {
            val before = previous
            if (before != null) {
                val deltaTemp = point.temp - before.temp
                val deltaMs = point.timeMs - before.timeMs
                if (deltaMs > 0L) {
                    val slope = deltaTemp / (deltaMs / 1000.0)
                    if (slope > 0.0) {
                        riseSum += slope
                        riseCount += 1
                        if (slope > maxRise) maxRise = slope
                    } else if (slope < 0.0) {
                        fallCount += 1
                        val fall = -slope
                        if (fall > maxFall) maxFall = fall
                    }
                }
            }
            previous = point
        }
        val meanRate = if (riseCount > 0) riseSum / riseCount else 0.0

        // 恒温判定：有限点两两温差都在容差内才算持平；整段持平才置 plateau。
        val plateau = finite.all { kotlin.math.abs(it.temp - finite[0].temp) <= ForgeBlankStats.PLATEAU_TOLERANCE }

        // 走向归类：升降互见为 MIXED，单侧为 RISING/FALLING，全持平为 FLAT。
        val trend = when {
            riseCount > 0 && fallCount > 0 -> "MIXED"
            riseCount > 0 -> "RISING"
            fallCount > 0 -> "FALLING"
            else -> "FLAT"
        }

        // 形态归类：恒温优先于速率档；极陡看最大正斜率，其余平缓段归极缓或混合。
        val archetype = when {
            plateau -> ForgeBlankStats.ARCH_CONSTANT
            maxRise >= ForgeBlankStats.STEEP_THRESHOLD -> ForgeBlankStats.ARCH_STEEP
            maxRise <= ForgeBlankStats.GRADUAL_THRESHOLD -> ForgeBlankStats.ARCH_GRADUAL
            else -> ForgeBlankStats.ARCH_MIXED
        }
        val steepBand = when {
            plateau -> ForgeBlankStats.BAND_FLAT
            maxRise >= ForgeBlankStats.STEEP_THRESHOLD -> ForgeBlankStats.BAND_STEEP
            maxRise <= ForgeBlankStats.GRADUAL_THRESHOLD -> ForgeBlankStats.BAND_GRADUAL
            else -> ForgeBlankStats.BAND_NONE
        }

        val peakOffsetMs = peakTimeMs - finite.first().timeMs

        return ForgeBlankStats(
            archetype = archetype,
            sampleCount = samples.size,
            finiteCount = finiteCount,
            minTemp = minTemp,
            maxTemp = maxTemp,
            avgTemp = avgTemp,
            meanRatePerSec = meanRate,
            maxRisePerSec = maxRise,
            maxFallPerSec = maxFall,
            plateau = plateau,
            steepBand = steepBand,
            peakOffsetMs = peakOffsetMs,
            trend = trend,
            firstTemp = finite.first().temp,
            lastTemp = finite.last().temp,
            risingCount = riseCount,
            fallingCount = fallCount,
            finiteRatio = finiteCount.toDouble() / samples.size,
            hasFinite = true,
            peakIsTerminal = peakTimeMs == finite.last().timeMs,
            complete = true,
            errorCode = 0
        )
    }
}
