package io.legado.app.core.text.layout.waterprint

/**
 * 暗纹链路运行统计：格数、各类标记次数、平均 alpha、被压暗格数、有效可见格数。
 *
 * 〔记账口径〕invalid / tooDense / clamped / overCap / rounded / noText / leaked /
 * hidden / invisible 分别累加，与各裁决结果状态一一对应；对外只暴露只读快照，
 * 调试回执不得就地改计数。
 * 〔均值口径〕平均 alpha 按已记录避让格点求算术均值；无记录为 null，不补 0 掩盖空链路。
 * 〔可见口径〕有效可见格：压后 alpha > 0 且未被正文完全覆盖；被隐藏格不计入可见。
 */
class WaterprintStats {

    private var _slotCount = 0
    private var _invalidCount = 0
    private var _tooDenseCount = 0
    private var _clampedCount = 0
    private var _overCapCount = 0
    private var _roundedCount = 0
    private var _noTextCount = 0
    private var _leakedCount = 0
    private var _hiddenCount = 0
    private var _invisibleCount = 0
    private var _alphaSum = 0.0
    private var _alphaSampleCount = 0
    private var _suppressedSlotCount = 0
    private var _visibleSlotCount = 0

    /** 记录一次纹样构造：累计 invalid / tooDense / clamped 标记。 */
    fun recordTile(tile: Tile) {
        if (tile.invalid) _invalidCount += 1
        if (tile.tooDense) _tooDenseCount += 1
        if (tile.clamped) _clampedCount += 1
    }

    /** 记录一页平铺：累计格数与 overCap 标记。 */
    fun recordGrid(grid: TileGrid) {
        _slotCount += grid.origins.size
        if (grid.overCap) _overCapCount += 1
    }

    /** 记录一次接缝相位：累计 rounded 与 clamped（页序钳 0）标记。 */
    fun recordSeam(phase: SeamPhase) {
        if (phase.rounded) _roundedCount += 1
        if (phase.clamped) _clampedCount += 1
    }

    /** 记录一次避让：累计 noText / leaked / hidden / suppressed，并逐格记 alpha 与可见性。 */
    fun recordGuard(result: GuardResult) {
        if (result.noText) _noTextCount += 1
        _leakedCount += result.leakedCount
        _hiddenCount += result.hiddenCount
        _suppressedSlotCount += result.suppressedCount
        for (slot in result.slots) {
            _alphaSum += slot.alpha
            _alphaSampleCount += 1
            if (slot.alpha > 0f && !slot.hidden) _visibleSlotCount += 1
        }
    }

    /** 记录一次定调：累计 invisible 标记。 */
    fun recordInked(inked: InkedTile) {
        if (inked.invisible) _invisibleCount += 1
    }

    /** 只读快照，各口径逐项对齐本类计数。 */
    fun snapshot(): WaterprintStatsSnapshot =
        WaterprintStatsSnapshot(
            slotCount = _slotCount,
            invalidCount = _invalidCount,
            tooDenseCount = _tooDenseCount,
            clampedCount = _clampedCount,
            overCapCount = _overCapCount,
            roundedCount = _roundedCount,
            noTextCount = _noTextCount,
            leakedCount = _leakedCount,
            hiddenCount = _hiddenCount,
            invisibleCount = _invisibleCount,
            averageAlpha = if (_alphaSampleCount == 0) null else _alphaSum / _alphaSampleCount,
            suppressedSlotCount = _suppressedSlotCount,
            visibleSlotCount = _visibleSlotCount,
        )

    companion object {

        /** 空统计：全部标记归零、格数与可见格为 0、均值为空。 */
        val Empty: WaterprintStatsSnapshot =
            WaterprintStatsSnapshot(
                slotCount = 0,
                invalidCount = 0,
                tooDenseCount = 0,
                clampedCount = 0,
                overCapCount = 0,
                roundedCount = 0,
                noTextCount = 0,
                leakedCount = 0,
                hiddenCount = 0,
                invisibleCount = 0,
                averageAlpha = null,
                suppressedSlotCount = 0,
                visibleSlotCount = 0,
            )
    }
}

/**
 * 只读统计快照：口径与 [WaterprintStats] 一一对应。
 *
 * @property slotCount 已记录格点总数。
 * @property invalidCount 纹样宽高非法回落次数。
 * @property tooDenseCount 间距低于下限被钳次数。
 * @property clampedCount alpha / 角度 / 页序被钳制次数。
 * @property overCapCount 平铺超上限被截断页数。
 * @property roundedCount 宽高取整对齐次数。
 * @property noTextCount 正文矩形为空、原样返回次数。
 * @property leakedCount 压不住的格数。
 * @property hiddenCount 被正文完全覆盖的格数。
 * @property invisibleCount alpha 为 0 的定调次数。
 * @property averageAlpha 已记录格点平均 alpha；无记录为 null。
 * @property suppressedSlotCount 被压暗格数（不含完全覆盖格）。
 * @property visibleSlotCount 有效可见格数。
 */
data class WaterprintStatsSnapshot(
    val slotCount: Int,
    val invalidCount: Int,
    val tooDenseCount: Int,
    val clampedCount: Int,
    val overCapCount: Int,
    val roundedCount: Int,
    val noTextCount: Int,
    val leakedCount: Int,
    val hiddenCount: Int,
    val invisibleCount: Int,
    val averageAlpha: Double?,
    val suppressedSlotCount: Int,
    val visibleSlotCount: Int,
)
