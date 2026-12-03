package io.legado.app.core.text.layout.silk

/**
 * 绢帛平铺链路运行统计：平铺行列数、invalid / seam / clamped 次数、最大接缝差、平均色差。
 *
 * 〔记账口径〕三类标记分开记账：invalid 来自样本合法性，seam 来自接缝校验，
 * clamped 来自渐变钳制；对外只暴露只读快照，调试回执不得就地改计数。
 * 〔色差口径〕平均色差按每次接缝校验的最大差值取样（无缝记 0）；无样本记 null，
 * 不把空平均折成 0 冒充已统计。
 */
class SilkStats {

    private var _tileCols = 0
    private var _tileRows = 0
    private var _invalidCount = 0
    private var _seamCount = 0
    private var _clampedCount = 0
    private var _maxSeamDelta = 0
    private var _deltaSum = 0L
    private var _deltaSamples = 0

    /** 记录本屏平铺行列数；以最后一次记录为准，供回执对账视口铺砖规模。 */
    fun recordLayout(cols: Int, rows: Int) {
        _tileCols = cols
        _tileRows = rows
    }

    /** 记录一个纹理样本；invalid 样本累加 invalid 次数。 */
    fun recordPattern(pattern: TilePattern) {
        if (pattern.invalid) _invalidCount += 1
    }

    /** 记录一次接缝校验：判缝累加 seam，维护最大接缝差，并取本次差值入平均样本。 */
    fun recordSeam(result: SeamResult) {
        if (result.seam) _seamCount += 1
        if (result.maxDelta > _maxSeamDelta) _maxSeamDelta = result.maxDelta
        _deltaSum += result.maxDelta
        _deltaSamples += 1
    }

    /** 记录一次渐变着色；发生钳制累加 clamped 次数。 */
    fun recordGlow(result: GlowResult) {
        if (result.clamped) _clampedCount += 1
    }

    /** 只读快照，各口径逐项对齐本类计数。 */
    fun snapshot(): SilkStatsSnapshot =
        SilkStatsSnapshot(
            tileCols = _tileCols,
            tileRows = _tileRows,
            invalidCount = _invalidCount,
            seamCount = _seamCount,
            clampedCount = _clampedCount,
            maxSeamDelta = _maxSeamDelta,
            avgColorDelta = if (_deltaSamples > 0) _deltaSum.toDouble() / _deltaSamples else null,
        )

    companion object {
        /** 空统计：行列与三类次数归零，最大接缝差为 0，平均色差为空。 */
        val Empty: SilkStatsSnapshot =
            SilkStatsSnapshot(
                tileCols = 0,
                tileRows = 0,
                invalidCount = 0,
                seamCount = 0,
                clampedCount = 0,
                maxSeamDelta = 0,
                avgColorDelta = null,
            )
    }
}

/**
 * 只读统计快照：口径与 [SilkStats] 一一对应。
 *
 * @property tileCols 平铺列数；未记录为 0。
 * @property tileRows 平铺行数；未记录为 0。
 * @property invalidCount 非法样本次数。
 * @property seamCount 判出接缝的次数。
 * @property clampedCount 渐变发生钳制的次数。
 * @property maxSeamDelta 历次校验最大接缝差；无记录为 0。
 * @property avgColorDelta 历次校验平均色差；无样本为 null。
 */
data class SilkStatsSnapshot(
    val tileCols: Int,
    val tileRows: Int,
    val invalidCount: Int,
    val seamCount: Int,
    val clampedCount: Int,
    val maxSeamDelta: Int,
    val avgColorDelta: Double?,
)
