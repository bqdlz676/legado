package io.legado.app.core.host.ribbonblank

/**
 * 书签空态状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，三种空态的文案键、建议与
 * 原因码收口在本类，接线侧只能发事件不能就地改快照；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 三案文案键：none / invalid / zero 各归其位。
 * - ② 三案建议文案键随主文案成对给出。
 * - ③ 原因码：1 无书签 / 2 失效 / 3 页高为零。
 * - ④ 无书签落 Empty。
 * - ⑤ 失效书签落 Degraded。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed；条数为负进 Failed。
 *
 * 收口取舍：三案按固定优先级（零页 > 无书签 > 失效 > 正常）兜底，同一输入只落一个文案键，避免面板同时挂两条提示；条数为负直接进 Failed 并挡回后续事件，是把脏输入隔离在状态机外而不是按 0 静默收编；归一后结果相同走幂等不改状态，避免重复评估抬高计数。
 */
class RibbonblankHost {

    /** 当前空态快照（不可变，外部只读）。 */
    var state: BlankState = BlankState(
        kind = BlankKind.None,
        copyKey = "",
        suggestion = "",
        reasonCode = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: RibbonblankStage = RibbonblankStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不使用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RibbonblankMark = RibbonblankMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: RibbonblankStats = RibbonblankStats.Empty
        private set

    /** 是否已评估过一次空态。 */
    private var assessed: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RibbonblankEvent): BlankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RibbonblankEvent.Assess -> onAssess(event.bookmarkCount, event.valid, event.pageH, event.nowMs)
            RibbonblankEvent.Reset -> onReset()
        }
    }

    private fun onAssess(count: Int, valid: Boolean, pageH: Int, nowMs: Long): BlankState {
        if (stage == RibbonblankStage.Failed) {
            return reject()
        }
        if (count < 0) {
            fail("书签条数为负：$count")
            return state
        }

        val next = classify(count, valid, pageH)
        // 判据配套：归一后结果完全相同则幂等，不改状态。
        if (assessed && next == state) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1, lastStamp = nowMs)
            lastMark = RibbonblankMark.IDEMPOTENT
            return publish()
        }

        state = next
        assessed = true
        val degradedBranch = next.kind == BlankKind.InvalidBookmark || next.kind == BlankKind.ZeroPage
        if (degradedBranch) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        }
        lastMark = RibbonblankMark.PLAIN
        stats = stats.copy(
            assessedCount = stats.assessedCount + 1,
            successCount = stats.successCount + 1,
            lastStamp = nowMs,
        )
        refreshStage()
        return publish()
    }

    /** 分支优先级：页高为零 > 无书签 > 书签失效 > 正常（判据①②③）。 */
    private fun classify(count: Int, valid: Boolean, pageH: Int): BlankState = when {
        pageH <= 0 -> BlankState(
            kind = BlankKind.ZeroPage,
            copyKey = "ribbon.blank.zero",
            suggestion = "ribbon.blank.zero.tip",
            reasonCode = 3,
        )
        count <= 0 -> BlankState(
            kind = BlankKind.NoBookmark,
            copyKey = "ribbon.blank.none",
            suggestion = "ribbon.blank.none.tip",
            reasonCode = 1,
        )
        !valid -> BlankState(
            kind = BlankKind.InvalidBookmark,
            copyKey = "ribbon.blank.invalid",
            suggestion = "ribbon.blank.invalid.tip",
            reasonCode = 2,
        )
        else -> BlankState(kind = BlankKind.None, copyKey = "", suggestion = "", reasonCode = 0)
    }

    private fun onReset(): BlankState {
        assessed = false
        state = BlankState(kind = BlankKind.None, copyKey = "", suggestion = "", reasonCode = 0)
        stage = RibbonblankStage.Empty
        reason = ""
        lastMark = RibbonblankMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == RibbonblankStage.Failed) {
            return
        }
        stage = when (state.kind) {
            BlankKind.None -> RibbonblankStage.Ready
            BlankKind.NoBookmark -> RibbonblankStage.Empty
            BlankKind.InvalidBookmark, BlankKind.ZeroPage -> RibbonblankStage.Degraded
        }
    }

    private fun reject(): BlankState {
        lastMark = RibbonblankMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = RibbonblankStage.Failed
        lastMark = RibbonblankMark.FAILED_INPUT
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): BlankState {
        return state
    }
}
