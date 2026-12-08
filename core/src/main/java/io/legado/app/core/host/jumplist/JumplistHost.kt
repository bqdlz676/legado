package io.legado.app.core.host.jumplist

import kotlin.math.max

/**
 * 跳转历史栈宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 栈口径：
 * - 新跳转先清空前进栈，再压入过去栈；容量超限时从最旧一端淘汰。
 * - 后退要求过去栈至少两条：栈顶移入前进栈；前进要求前进栈非空，取回过去栈。
 * - 条目章节号必须 1 起；小于 1 拒收，进 Failed 态，不改两栈。
 * - 百分比越界钳位到 0..100，留痕 clamped。
 */
class JumplistHost(capacity: Int = DEFAULT_CAPACITY) {

    private val recorder = JumplistStatsRecorder()

    private val past: MutableList<JumpEntry> = mutableListOf()
    private val forward: MutableList<JumpEntry> = mutableListOf()
    private val capacity: Int = capacity.coerceIn(MIN_CAPACITY, MAX_CAPACITY)

    private var initialized = false
    private var lastMark: ListMark = ListMark.OK
    private var lastReason: String = ""

    /** 投递一个历史事件，返回只读快照。 */
    fun accept(event: ListEvent): ListState = when (event) {
        is ListEvent.Push -> push(event.chapter, event.percent, event.nowMs)
        is ListEvent.Back -> goBack()
        is ListEvent.Forward -> goForward()
        is ListEvent.Reset -> onReset()
    }

    /** 记录一次新的跳转位置。 */
    fun push(chapter: Int, percent: Int, nowMs: Long): ListState {
        if (chapter < MIN_CHAPTER) {
            recorder.recordInvalid()
            initialized = true
            lastMark = ListMark.INVALID
            lastReason = "entry invalid"
            return state()
        }
        val clampedPercent = percent.coerceIn(MIN_PERCENT, MAX_PERCENT)
        val clamped = clampedPercent != percent
        forward.clear()
        past.add(JumpEntry(chapter, clampedPercent, nowMs))
        var evicted = false
        while (past.size > capacity) {
            past.removeAt(0)
            recorder.recordEvicted()
            evicted = true
        }
        recorder.recordPushed()
        initialized = true
        lastReason = ""
        lastMark = when {
            evicted -> ListMark.EVICTED
            clamped -> ListMark.CLAMPED
            else -> ListMark.OK
        }
        return state()
    }

    /** 后退一步；过去栈不足两条时不改动。 */
    fun goBack(): ListState {
        if (past.size >= 2) {
            forward.add(past.removeAt(past.size - 1))
            recorder.recordBack()
        }
        return state()
    }

    /** 前进一步；前进栈为空时不改动。 */
    fun goForward(): ListState {
        if (forward.isNotEmpty()) {
            past.add(forward.removeAt(forward.size - 1))
            recorder.recordForward()
        }
        return state()
    }

    /** 当前条目；无当前条目时返回零值哨兵，hasCurrent 为 false。 */
    fun current(): JumpEntry = if (past.isEmpty()) SENTINEL else past.last()

    /** 当前历史栈只读快照。 */
    fun state(): ListState = ListState(
        entries = past.toList(),
        currentIndex = if (past.isEmpty()) -1 else past.size - 1,
        backCount = max(0, past.size - 1),
        forwardCount = forward.size,
        hasCurrent = past.isNotEmpty(),
        reason = lastReason,
    )

    /** 当前宿主显式状态。 */
    fun stage(): ListStage = when {
        !initialized -> ListStage.Empty
        lastMark == ListMark.INVALID -> ListStage.Failed
        lastMark == ListMark.EVICTED || lastMark == ListMark.CLAMPED -> ListStage.Degraded
        else -> ListStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): JumplistStats = recorder.snapshot()

    private fun onReset(): ListState {
        past.clear()
        forward.clear()
        initialized = false
        lastMark = ListMark.OK
        lastReason = ""
        return state()
    }

    private companion object {
        const val MIN_CHAPTER: Int = 1
        const val MIN_PERCENT: Int = 0
        const val MAX_PERCENT: Int = 100
        const val MIN_CAPACITY: Int = 1
        const val MAX_CAPACITY: Int = 64
        const val DEFAULT_CAPACITY: Int = 16
        val SENTINEL: JumpEntry = JumpEntry(0, 0, 0L)
    }
}
