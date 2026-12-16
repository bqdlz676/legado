package io.legado.app.core.text.layout.terrain

/**
 * 地形隆起一趟的统计口径快照（不可变）。
 *
 * @property gridPoints 采样格点总数（合法场为 cols×rows）。
 * @property invalidCount 非法场 / 非法阈值次数。
 * @property missingCount 缺失格点与全缺失法线次数。
 * @property clampedCount 单元格制（cellPx / ambient / 坡度截顶）次数。
 * @property maxHeight 有效高程最大值；无有效格点为 null。
 * @property minHeight 有效高程最小值；无有效格点为 null。
 * @property bandCounts 四档各自格数，空档记 0。
 * @property avgBrightness 已记录亮度平均值；无样本为 null。
 */
data class TerrainStatsSnapshot(
    val gridPoints: Int,
    val invalidCount: Int,
    val missingCount: Int,
    val clampedCount: Int,
    val maxHeight: Int?,
    val minHeight: Int?,
    val bandCounts: Map<SlopeBand, Int>,
    val avgBrightness: Double?,
)

/**
 * 地形统计计数器：逐次喂入场 / 法线 / 明暗 / 分档，出与输入逐项对账的快照。
 *
 * 〔记账口径〕三类标记分开记账；快照与内部计数脱钩，后续累加不改已出快照。
 * 〔高程口径〕MISSING 格点不进最高 / 最低统计，只计入 missing。
 */
class TerrainStats {

    private var _gridPoints = 0
    private var _invalidCount = 0
    private var _missingCount = 0
    private var _clampedCount = 0
    private var _maxHeight: Int? = null
    private var _minHeight: Int? = null
    private val _bandCounts = mutableMapOf<SlopeBand, Int>()
    private var _brightnessSum = 0.0
    private var _brightnessSamples = 0

    /** 记录一个高程场：格点总数、非法次数、缺失格数、最高最低有效高程。 */
    fun recordField(field: HeightField) {
        if (field.invalid) {
            _invalidCount += 1
            return
        }
        _gridPoints += field.cols * field.rows
        for (h in field.heights) {
            if (h == HeightField.MISSING) {
                _missingCount += 1
                continue
            }
            _maxHeight = _maxHeight?.coerceAtLeast(h) ?: h
            _minHeight = _minHeight?.coerceAtMost(h) ?: h
        }
    }

    /** 记录一条法线：全缺失计入 missing，cellPx 钳制计入 clamped。 */
    fun recordNormal(normal: NormalResult) {
        if (normal.missing) _missingCount += 1
        if (normal.clamped) _clampedCount += 1
    }

    /** 记录一次明暗：入平均样本；ambient 钳制计入 clamped。 */
    fun recordShade(shade: ShadeResult) {
        _brightnessSum += shade.brightness
        _brightnessSamples += 1
        if (shade.clamped) _clampedCount += 1
    }

    /** 记录一次分档：入档位计数；非法阈值计入 invalid，坡度截顶计入 clamped。 */
    fun recordBand(result: BandResult) {
        _bandCounts[result.band] = (_bandCounts[result.band] ?: 0) + 1
        if (result.invalid) _invalidCount += 1
        if (result.clamped) _clampedCount += 1
    }

    /** 只读快照；四档补齐零计数，平均亮度无样本记 null。 */
    fun snapshot(): TerrainStatsSnapshot {
        val counts = SlopeBand.entries.associateWith { _bandCounts[it] ?: 0 }
        return TerrainStatsSnapshot(
            gridPoints = _gridPoints,
            invalidCount = _invalidCount,
            missingCount = _missingCount,
            clampedCount = _clampedCount,
            maxHeight = _maxHeight,
            minHeight = _minHeight,
            bandCounts = counts,
            avgBrightness = if (_brightnessSamples > 0) _brightnessSum / _brightnessSamples else null,
        )
    }
}
