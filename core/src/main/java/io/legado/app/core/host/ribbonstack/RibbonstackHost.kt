package io.legado.app.core.host.ribbonstack

import kotlin.math.max

/**
 * 书签叠放状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，层号、偏移与可见比例
 * 公式及钳位规则收口在本类，接线侧只能发事件不能就地改列表；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① Bind 给的 pageH <= 0 判非法输入，进 Failed。
 * - ② Add 的 posY 钳到 [0, pageH]，越界计 clamped。
 * - ③ offsetX = layer × [STEP_X]，layer 为插入序层号。
 * - ④ visiblePermille = clamp(1000 − layer × [OCCLUSION], 0, 1000)。
 * - ⑤ Remove 越界序号拒入；空列表再次清空计幂等。
 * - ⑥ 四态 Ready / Degraded（有 clamped）/ Empty（无条目）/ Failed。
 *
 * 收口取舍：层号 / 偏移 / 可见比例都按当前顺序重算，移除后剩余条目顺位抬层而不是保留旧层号，避免叠放顺序错位；可见比例钳到 [0, 1000] 整数，底层完全遮挡时归零、顶层满显，不出现负比例；越界位置只钳位记标记不丢条目，保证叠放序列完整。
 */
class RibbonstackHost {

    private companion object {
        /** 每层横向偏移（px，判据③）。 */
        const val STEP_X = 4

        /** 每层被遮挡的可见比例（千分比，判据④）。 */
        const val OCCLUSION = 200

        /** 可见比例上限（千分比，判据④）。 */
        const val MAX_VISIBLE = 1000
    }

    /** 当前叠放快照（不可变，外部只读）。 */
    var state: StackState = StackState(entries = emptyList(), pageH = 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: RibbonstackStage = RibbonstackStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不使用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RibbonstackMark = RibbonstackMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: RibbonstackStats = RibbonstackStats.Empty
        private set

    /** 是否已绑定页高。 */
    private var bound: Boolean = false

    /** 当前页高。 */
    private var pageH: Int = 0

    /** 内部可变条目表；对外只发不可变副本。 */
    private val entries: MutableList<StackEntry> = mutableListOf()

    /** 降级置位：发生过 clamped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RibbonstackEvent): StackState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RibbonstackEvent.Bind -> onBind(event.pageH, event.nowMs)
            is RibbonstackEvent.Add -> onAdd(event.posY, event.nowMs)
            is RibbonstackEvent.Remove -> onRemove(event.index, event.nowMs)
            is RibbonstackEvent.Clear -> onClear(event.nowMs)
            RibbonstackEvent.Reset -> onReset()
        }
    }

    private fun onBind(pageIn: Int, nowMs: Long): StackState {
        if (stage == RibbonstackStage.Failed) {
            return reject()
        }
        if (pageIn <= 0) {
            fail("页高必须为正：$pageIn")
            return state
        }
        pageH = pageIn
        bound = true
        stats = stats.copy(successCount = stats.successCount + 1, lastStamp = nowMs)
        refreshStage()
        return publish()
    }

    private fun onAdd(posIn: Int, nowMs: Long): StackState {
        if (stage == RibbonstackStage.Failed) {
            return reject()
        }
        if (!bound) {
            return reject()
        }

        val posClamped = posIn < 0 || posIn > pageH
        val pos = posIn.coerceIn(0, pageH)
        entries.add(StackEntry(index = entries.size, layer = entries.size, offsetX = 0, visiblePermille = MAX_VISIBLE, sourcePos = pos))
        recompute()
        if (posClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (posClamped) RibbonstackMark.CLAMPED else RibbonstackMark.PLAIN
        stats = stats.copy(addedCount = stats.addedCount + 1, successCount = stats.successCount + 1, lastStamp = nowMs)
        refreshStage()
        return publish()
    }

    private fun onRemove(index: Int, nowMs: Long): StackState {
        if (stage == RibbonstackStage.Failed) {
            return reject()
        }
        if (index < 0 || index >= entries.size) {
            return reject()
        }
        entries.removeAt(index)
        recompute()
        lastMark = RibbonstackMark.PLAIN
        stats = stats.copy(removedCount = stats.removedCount + 1, successCount = stats.successCount + 1, lastStamp = nowMs)
        refreshStage()
        return publish()
    }

    private fun onClear(nowMs: Long): StackState {
        if (stage == RibbonstackStage.Failed) {
            return reject()
        }
        if (entries.isEmpty()) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1, lastStamp = nowMs)
            lastMark = RibbonstackMark.IDEMPOTENT
            return publish()
        }
        entries.clear()
        recompute()
        lastMark = RibbonstackMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1, lastStamp = nowMs)
        refreshStage()
        return publish()
    }

    /** 移除后按当前顺序重排层号、偏移与可见比例（判据③④）。 */
    private fun recompute() {
        val rebuilt = entries.mapIndexed { i, old ->
            val visible = max(0, MAX_VISIBLE - i * OCCLUSION)
            StackEntry(
                index = i,
                layer = i,
                offsetX = i * STEP_X,
                visiblePermille = visible,
                sourcePos = old.sourcePos,
            )
        }
        entries.clear()
        entries.addAll(rebuilt)
    }

    private fun onReset(): StackState {
        bound = false
        pageH = 0
        entries.clear()
        degraded = false
        stage = RibbonstackStage.Empty
        reason = ""
        lastMark = RibbonstackMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == RibbonstackStage.Failed) {
            return
        }
        stage = when {
            entries.isEmpty() -> RibbonstackStage.Empty
            degraded -> RibbonstackStage.Degraded
            else -> RibbonstackStage.Ready
        }
    }

    private fun reject(): StackState {
        lastMark = RibbonstackMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = RibbonstackStage.Failed
        lastMark = RibbonstackMark.FAILED_INPUT
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): StackState {
        state = StackState(entries = entries.toList(), pageH = pageH)
        return state
    }
}
