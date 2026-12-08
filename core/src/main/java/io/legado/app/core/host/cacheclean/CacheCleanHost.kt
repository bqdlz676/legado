package io.legado.app.core.host.cacheclean

import io.legado.app.core.host.cacheclean.CacheCleanEvent
import io.legado.app.core.host.cacheclean.CacheCleanStats
import io.legado.app.core.host.cacheclean.CacheItem
import io.legado.app.core.host.cacheclean.CleanMark
import io.legado.app.core.host.cacheclean.CleanPhase
import io.legado.app.core.host.cacheclean.CleanStage
import io.legado.app.core.host.cacheclean.CleanState

/**
 * 缓存清理状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：保护类目即使被点选也不清，计 skippedProtected；
 * - 判据②：freedBytes 累加且不超过可清总和，超出计 clamped；
 * - 判据③：progress = freedBytes / 可清总和；可清总和为 0 直接 DONE 且 progress=1.0，计 emptyClean；
 * - 判据④：非 SCANNING 态 [CacheCleanEvent.StartClean] 被拒计 rejected；
 * - 判据⑤：[CacheCleanEvent.Fail] 保留已 freedBytes 进 FAILED；[CacheCleanEvent.Reset] 清零；
 * - 判据⑥：五态 phase 如上；Degraded = 有跳过或钳制。
 */
class CacheCleanHost {

    /** 当前清理快照（不可变，外部只读）。 */
    var state: CleanState = CleanState(
        phase = CleanPhase.IDLE,
        items = emptyList(),
        freedBytes = 0L,
        progress = 0f,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: CleanStage = CleanStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CleanMark = CleanMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CacheCleanStats = CacheCleanStats.Empty
        private set

    /** 本轮可清总和（非保护、被点选、体积为正的条目字节和）。 */
    private var cleanableTarget: Long = 0L

    /** 是否出现过保护跳过（Degraded 口径，落定后不被常规事件覆盖）。 */
    private var hasSkipped: Boolean = false

    /** 是否出现过字节钳制（Degraded 口径）。 */
    private var hasClamped: Boolean = false

    /** 事件入口：每条事件先计入总数，再按封闭集合分发；统一收口分派，外部不直接改内部清单与进度，保护与钳制口径只此一处。 */
    fun dispatch(event: CacheCleanEvent): CleanState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is CacheCleanEvent.ScanResult -> onScanResult(event.items)
            is CacheCleanEvent.StartClean -> onStartClean(event.categories)
            is CacheCleanEvent.ItemCleaned -> onItemCleaned(event.bytes)
            is CacheCleanEvent.Fail -> onFail(event.reason)
            CacheCleanEvent.Reset -> onReset()
        }
    }

    /** 扫描结果落位；件内复制清单，不就地改调用方原表。 */
    private fun onScanResult(items: List<CacheItem>): CleanState {
        state = state.copy(
            phase = CleanPhase.SCANNING,
            items = items.toList(),
            freedBytes = 0L,
            progress = 0f,
        )
        cleanableTarget = 0L
        lastMark = CleanMark.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    /** 判据①③④：点选集分类目；保护项跳过；无可清条目直接完成。 */
    private fun onStartClean(categories: Set<String>): CleanState {
        if (state.phase != CleanPhase.SCANNING) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = CleanMark.REJECTED
            lastHint = "not-scanning"
            return state
        }
        var skipped = 0
        var target = 0L
        for (item in state.items) {
            if (item.category !in categories) continue
            if (item.`protected`) {
                skipped += 1
                continue
            }
            if (item.sizeBytes > 0L) {
                target += item.sizeBytes
            }
        }
        if (skipped > 0) {
            stats = stats.copy(skippedProtectedCount = stats.skippedProtectedCount + skipped)
            hasSkipped = true
        }
        if (target == 0L) {
            // 判据③：可清总和为 0，直接 DONE，progress 记 1.0。
            cleanableTarget = 0L
            state = state.copy(phase = CleanPhase.DONE, freedBytes = 0L, progress = 1f)
            stats = stats.copy(emptyCleanCount = stats.emptyCleanCount + 1)
            lastMark = CleanMark.EMPTY_CLEAN
            lastHint = "empty-clean"
        } else {
            cleanableTarget = target
            state = state.copy(phase = CleanPhase.CLEANING, freedBytes = 0L, progress = 0f)
            lastMark = CleanMark.PLAIN
            lastHint = null
        }
        refreshStage()
        return state
    }

    /** 判据②：累加回收字节，超出可清总和钳到上限。 */
    private fun onItemCleaned(bytes: Long): CleanState {
        if (state.phase != CleanPhase.CLEANING) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = CleanMark.REJECTED
            lastHint = "not-cleaning"
            return state
        }
        if (bytes < 0L) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = CleanMark.INVALID
            lastHint = "negative-bytes"
            return state
        }
        val raw = state.freedBytes + bytes
        if (raw > cleanableTarget) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            hasClamped = true
            state = state.copy(freedBytes = cleanableTarget)
            lastMark = CleanMark.CLAMPED
            lastHint = "freed-clamped"
        } else {
            state = state.copy(freedBytes = raw)
            lastMark = CleanMark.PLAIN
            lastHint = null
        }
        val progress = if (cleanableTarget > 0L) {
            state.freedBytes.toFloat() / cleanableTarget.toFloat()
        } else {
            1f
        }
        state = state.copy(progress = progress)
        if (state.freedBytes >= cleanableTarget) {
            state = state.copy(phase = CleanPhase.DONE)
        }
        refreshStage()
        return state
    }

    /** 判据⑤：失败保留已回收字节，不回滚不清零。 */
    private fun onFail(reason: String): CleanState {
        state = state.copy(phase = CleanPhase.FAILED)
        this.reason = reason
        lastMark = CleanMark.FAILED
        lastHint = "clean-failed"
        refreshStage()
        return state
    }

    /** 判据⑤：复位清零；累计统计不清零。 */
    private fun onReset(): CleanState {
        state = CleanState(
            phase = CleanPhase.IDLE,
            items = emptyList(),
            freedBytes = 0L,
            progress = 0f,
        )
        cleanableTarget = 0L
        hasSkipped = false
        hasClamped = false
        reason = null
        lastMark = CleanMark.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (state.phase == CleanPhase.FAILED) {
            stage = CleanStage.Failed
            return
        }
        stage = when {
            hasSkipped || hasClamped -> CleanStage.Degraded
            state.items.isEmpty() -> CleanStage.Empty
            else -> CleanStage.Ready
        }
    }
}
