package io.legado.app.core.host.importmap

/** 最近一次事件的处置标记；收口标记封闭在本包内，不对外暴露动作。 */
enum class ImportmapMark {
    PLAIN,
    MAPPED,
    CLAMPED,
    REGRESS,
    INVALID,
    REJECTED,
}

/**
 * 进度映射迁移器（纯 JVM，可单测）。
 *
 * 换算要点（对应派单判据）：
 * - 判据①：百分比 = 偏移 × 100 / 总量，结果钳在 0–100 整数区间；
 * - 判据②：偏移 ≤ 0 钳到 0，偏移 ≥ 总量钳到 100，分别计数；
 * - 判据③：偏移小于上一条判非单调回退，落 Failed 四态；
 * - 判据④：负偏移、总量非正判非法，落 Failed 四态；
 * - 判据⑤：采样历史逐条保留，最后一条与快照字段严格对账；
 * - 判据⑥：Ready / Degraded(命中钳位) / Empty(未采样) / Failed(回退或非法)。
 */
class ImportmapHost {

    /** 宿主显式状态：Ready / Degraded / Empty / Failed；外露给接线侧判定，不在 Host 内部隐式流转。 */
    var hostState: ImportmapHostState = ImportmapHostState.Empty
        private set

    /** 当前不可变状态快照（外部只读）；快照每次现取不可变，防止内部采样历史被外部引用旁路修改。 */
    var state: ImportmapState = emptyState()
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ImportmapStats = ImportmapStats.Empty
        private set

    /** 最近一次事件处置标记；随事件留痕，便于观测映射、钳位、回退与非法走向。 */
    var lastMark: ImportmapMark = ImportmapMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串，不做 null 兜底）；空串占位避免调用方判空。 */
    var lastHint: String = ""
        private set

    private var lastOffset: Long = 0L
    private var lastPercent: Int = 0
    private var total: Long = 0L
    private var monotonic: Boolean = true
    private val samples: MutableList<ImportmapSample> = mutableListOf()

    /** 事件入口：采样事件计入采样总数；Reset 不占采样口径，再按封闭集合分发。 */
    fun dispatch(event: ImportmapEvent): ImportmapState {
        return when (event) {
            is ImportmapEvent.Observe -> {
                stats = stats.copy(observedCount = stats.observedCount + 1)
                onObserve(event.offset, event.total, event.nowMs)
            }
            ImportmapEvent.Reset -> onReset()
        }
    }

    private fun onObserve(offset: Long, size: Long, nowMs: Long): ImportmapState {
        if (offset < 0L || size <= 0L) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = ImportmapMark.INVALID
            lastHint = "invalid-input"
            refreshHostState()
            return snapshot()
        }
        if (samples.isNotEmpty() && offset < lastOffset) {
            stats = stats.copy(regressCount = stats.regressCount + 1)
            monotonic = false
            lastMark = ImportmapMark.REGRESS
            lastHint = "regress"
            refreshHostState()
            return snapshot()
        }
        val percent = clampPercent(offset, size)
        val clamped = offset <= 0L || offset >= size
        if (offset <= 0L) {
            stats = stats.copy(clampLowCount = stats.clampLowCount + 1)
        }
        if (offset >= size) {
            stats = stats.copy(clampHighCount = stats.clampHighCount + 1)
        }
        lastOffset = offset
        lastPercent = percent
        total = size
        monotonic = true
        samples.add(ImportmapSample(offset = offset, total = size, percent = percent, atMs = nowMs))
        lastMark = if (clamped) ImportmapMark.CLAMPED else ImportmapMark.MAPPED
        lastHint = if (clamped) "clamped" else "mapped"
        refreshHostState()
        return snapshot()
    }

    /** 判据①：整数换算并钳位到 0–100；Long 先乘 100L 再除，避免 Int×Long 混算。 */
    private fun clampPercent(offset: Long, size: Long): Int {
        val raw = (offset * 100L) / size
        val rounded = raw.toInt()
        return when {
            rounded <= 0 -> 0
            rounded >= 100 -> 100
            else -> rounded
        }
    }

    private fun onReset(): ImportmapState {
        lastOffset = 0L
        lastPercent = 0
        total = 0L
        monotonic = true
        samples.clear()
        lastMark = ImportmapMark.PLAIN
        lastHint = ""
        refreshHostState()
        return snapshot()
    }

    /** 判据⑥：回退 / 非法优先 Failed；有钳位为 Degraded；无采样为空；否则 Ready。 */
    private fun refreshHostState() {
        hostState = when {
            stats.regressCount > 0 || stats.invalidCount > 0 -> ImportmapHostState.Failed
            samples.isEmpty() -> ImportmapHostState.Empty
            stats.clampLowCount > 0 || stats.clampHighCount > 0 -> ImportmapHostState.Degraded
            else -> ImportmapHostState.Ready
        }
    }

    private fun snapshot(): ImportmapState {
        val next = ImportmapState(
            lastOffset = lastOffset,
            lastPercent = lastPercent,
            total = total,
            monotonic = monotonic,
            samples = samples.toList(),
        )
        state = next
        return next
    }

    private fun emptyState(): ImportmapState = ImportmapState(
        lastOffset = 0L,
        lastPercent = 0,
        total = 0L,
        monotonic = true,
        samples = emptyList(),
    )
}
