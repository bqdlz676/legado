package io.legado.app.core.text.layout.metal

/**
 * 反射链路运行统计：四类标记次数、平均反射率、最大高光、平均色相偏移、各材质阶采样数。
 *
 * 〔记账口径〕clamped / grazing / capped / excess 分别累加，与各结果的状态位一一对应；
 * 标记跨 Fresnel / Specular / HueShift 三件汇入同一组计数，对外只暴露只读快照，
 * 调试回执不得就地改计数。
 * 〔均值口径〕平均反射率、平均色偏按已记录调用求算术均值；最大高光取历次峰值；
 * 无记录时对应均值 / 峰值为 null，不补 0 掩盖空链路。
 */
class MetalStats {

    private var _clampedCount = 0
    private var _grazingCount = 0
    private var _cappedCount = 0
    private var _excessCount = 0

    private var _reflectivitySum = 0.0
    private var _reflectivityCount = 0

    private var _maxSpecular: Double? = null

    private var _hueSum = 0.0
    private var _hueCount = 0

    private val _gradeSamples = mutableMapOf<String, Int>()

    /** 记录一次菲涅尔：累计 clamped / grazing，累加反射率供均值。 */
    fun recordFresnel(result: FresnelResult) {
        if (result.clamped) _clampedCount += 1
        if (result.grazing) _grazingCount += 1
        _reflectivitySum += result.reflectivity
        _reflectivityCount += 1
    }

    /** 记录一次高光：累计 clamped / capped，刷新最大高光。 */
    fun recordSpecular(result: SpecResult) {
        if (result.clamped) _clampedCount += 1
        if (result.capped) _cappedCount += 1
        val current = _maxSpecular
        _maxSpecular = if (current == null) result.intensity else maxOf(current, result.intensity)
    }

    /** 记录一次色偏：累计 clamped / excess，累加带符号偏移供均值。 */
    fun recordHue(result: HueShiftResult) {
        if (result.clamped) _clampedCount += 1
        if (result.excess) _excessCount += 1
        _hueSum += result.shiftDeg
        _hueCount += 1
    }

    /** 记录一次材质阶采样：按阶名累加采样数。 */
    fun recordGrade(grade: MetalGrade) {
        _gradeSamples[grade.name] = (_gradeSamples[grade.name] ?: 0) + 1
    }

    /** 只读快照，各口径逐项对齐本类计数。 */
    fun snapshot(): MetalStatsSnapshot =
        MetalStatsSnapshot(
            clampedCount = _clampedCount,
            grazingCount = _grazingCount,
            cappedCount = _cappedCount,
            excessCount = _excessCount,
            avgReflectivity = if (_reflectivityCount == 0) null else _reflectivitySum / _reflectivityCount,
            maxSpecular = _maxSpecular,
            avgHueShift = if (_hueCount == 0) null else _hueSum / _hueCount,
            gradeSamples = _gradeSamples.toMap(),
        )

    companion object {
        /** 空统计：四类标记归零，均值 / 峰值为空，采样表为空。 */
        val Empty: MetalStatsSnapshot =
            MetalStatsSnapshot(
                clampedCount = 0,
                grazingCount = 0,
                cappedCount = 0,
                excessCount = 0,
                avgReflectivity = null,
                maxSpecular = null,
                avgHueShift = null,
                gradeSamples = emptyMap(),
            )
    }
}

/**
 * 只读统计快照：口径与 [MetalStats] 一一对应。
 *
 * @property clampedCount 各件输入越界被钳制次数。
 * @property grazingCount 掠射保护抬到极小正值次数。
 * @property cappedCount 高光越出上限被截断次数。
 * @property excessCount 色偏越过限角被截断次数。
 * @property avgReflectivity 已记录反射率的算术均值；无记录为 null。
 * @property maxSpecular 历次高光强度峰值；无记录为 null。
 * @property avgHueShift 已记录带符号色偏的算术均值；无记录为 null。
 * @property gradeSamples 各材质阶采样数，按阶名索引。
 */
data class MetalStatsSnapshot(
    val clampedCount: Int,
    val grazingCount: Int,
    val cappedCount: Int,
    val excessCount: Int,
    val avgReflectivity: Double?,
    val maxSpecular: Double?,
    val avgHueShift: Double?,
    val gradeSamples: Map<String, Int>,
)
