package io.legado.app.core.host.shadowblank

/**
 * 空态收口状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① Report 携带空态类别与 nowMs；类别枚举本身合法，非法情形只落到时间戳。
 * - ② 同类再次上报仅刷新时间戳，计 repeated，标记 REPEAT。
 * - ③ 记录最多保留 3 条，超出时最早一条被挤出。
 * - ④ Clear 清空全部记录，计 cleared；Reset 同时清掉降级置位。
 * - ⑤ 文案键与建议由类别固定映射，Host 不做文案渲染。
 * - ⑥ 四态 Ready / Degraded(重复上报) / Empty(无记录) / Failed(时间戳非法)。
 *
 * Host 不取系统时钟、不碰平台类型；时间一律由 nowMs 入参携带。
 */
class ShadowblankHost {

    private companion object {
        /** 记录保留条数上限（判据③）。 */
        const val MAX_ENTRIES = 3
    }

    /** 当前空态快照（不可变，外部只读）。 */
    var state: BlankState = BlankState(
        entries = emptyList(),
        active = false,
        lastMs = 0L,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShadowblankStats = ShadowblankStats.Empty
        private set

    /** 当前空态记录。 */
    private var entries: List<BlankEntry> = emptyList()

    /** 降级置位：同类重复上报出现过即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 最近一次事件时间戳。 */
    private var lastMs: Long = 0L

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: BlankEvent): BlankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Report -> onReport(event.kind, event.nowMs)
            is BlankEvent.Clear -> onClear(event.nowMs)
            is BlankEvent.Reset -> onReset(event.nowMs)
        }
    }

    private fun onReport(kind: BlankKind, nowMs: Long): BlankState {
        if (stage == BlankStage.Failed) {
            return reject()
        }
        if (nowMs < 0L) {
            fail("时间戳为负：$nowMs")
            return publish()
        }
        val existingIndex = entries.indexOfFirst { it.kind == kind }
        val entry = BlankEntry(
            kind = kind,
            textKey = textKeyOf(kind),
            suggestion = suggestionOf(kind),
            nowMs = nowMs,
        )
        if (existingIndex >= 0) {
            val rebuilt = entries.toMutableList()
            rebuilt[existingIndex] = entry
            entries = rebuilt
            degraded = true
            stats = stats.copy(repeatedCount = stats.repeatedCount + 1)
            lastMark = BlankMark.REPEAT
        } else {
            val appended = entries + entry
            entries = if (appended.size > MAX_ENTRIES) appended.drop(1) else appended
            lastMark = BlankMark.PLAIN
        }
        lastMs = nowMs
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onClear(nowMs: Long): BlankState {
        if (stage == BlankStage.Failed) {
            return reject()
        }
        if (nowMs < 0L) {
            fail("时间戳为负：$nowMs")
            return publish()
        }
        entries = emptyList()
        lastMs = nowMs
        lastMark = BlankMark.CLEARED
        stats = stats.copy(clearedCount = stats.clearedCount + 1)
        stage = BlankStage.Empty
        return publish()
    }

    private fun onReset(nowMs: Long): BlankState {
        if (nowMs < 0L) {
            fail("时间戳为负：$nowMs")
            return publish()
        }
        entries = emptyList()
        degraded = false
        stage = BlankStage.Empty
        reason = ""
        lastMark = BlankMark.PLAIN
        lastMs = nowMs
        stats = stats.copy(successCount = stats.successCount + 1)
        return publish()
    }

    private fun textKeyOf(kind: BlankKind): String = when (kind) {
        BlankKind.DepthIllegal -> "shadow.blank.depth_illegal"
        BlankKind.PageWidthZero -> "shadow.blank.page_width_zero"
        BlankKind.DirectionMissing -> "shadow.blank.direction_missing"
    }

    private fun suggestionOf(kind: BlankKind): String = when (kind) {
        BlankKind.DepthIllegal -> "请将层深调回 0–3 之间"
        BlankKind.PageWidthZero -> "页面宽度为 0，先恢复版面尺寸"
        BlankKind.DirectionMissing -> "光照方向缺失，已按中性投影兜底"
    }

    private fun refreshStage() {
        if (stage == BlankStage.Failed) {
            return
        }
        stage = when {
            entries.isEmpty() -> BlankStage.Empty
            degraded -> BlankStage.Degraded
            else -> BlankStage.Ready
        }
    }

    private fun reject(): BlankState {
        lastMark = BlankMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = BlankStage.Failed
        lastMark = BlankMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): BlankState {
        val next = BlankState(
            entries = entries,
            active = entries.isNotEmpty(),
            lastMs = lastMs,
        )
        state = next
        return next
    }
}
