package io.legado.app.core.host.lockmask

/**
 * 内存擦除计划状态机（纯 JVM，可单测）。
 *
 * 判定要点（对应派单判据）：
 * - ① 密文块一律排在明文块之前，先擦密文后擦明文。
 * - ② 同类别内脏块优先，其次按区块序号升序，次序稳定可复现。
 * - ③ 字节数非正为结构非法，进 Failed；序号重复为拒绝，保留旧计划。
 * - ④ 计划为空记 Empty；擦完仍推进给 ADVANCE_EMPTY 拒绝。
 * - ⑤ 每次 Advance 只擦当前一格，推进下标与已擦数同步增长。
 * - ⑥ 四态 Ready / Degraded(被拒观察) / Empty(空计划) / Failed(结构非法)。
 *
 * Host 不分配内存、不做实际清零，只产出次序计划。
 */
class LockmaskHost {

    /** 当前计划快照（不可变，外部只读）。 */
    var state: MaskState = MaskState(
        order = emptyList(),
        nextIndex = 0,
        clearedCount = 0,
        allCleared = true,
        reason = MaskReason.EMPTY_PLAN,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: LockmaskStage = LockmaskStage.Empty
        private set

    /** 异常说明；常规态为空串，不用 null 兜底。 */
    var reasonText: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: LockmaskMark = LockmaskMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: LockmaskStats = LockmaskStats.Empty
        private set

    /** 擦除次序：密文在前、明文在后。 */
    private var order: List<MaskBlock> = emptyList()

    /** 下一个待擦区块下标。 */
    private var nextIndex: Int = 0

    /** 已擦除区块数。 */
    private var cleared: Int = 0

    /** 最近一次结论原因码。 */
    private var reason: MaskReason = MaskReason.EMPTY_PLAN

    /** 是否出现过被拒降级。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: LockmaskEvent): MaskState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is LockmaskEvent.PlanReady -> onPlanReady(event.blocks)
            is LockmaskEvent.Advance -> onAdvance()
            is LockmaskEvent.Reset -> onReset()
        }
    }

    private fun onPlanReady(blocks: List<MaskBlock>): MaskState {
        if (stage == LockmaskStage.Failed) {
            return reject(MaskReason.BAD_BYTES, "非法态拒绝下发计划")
        }
        if (blocks.isEmpty()) {
            order = emptyList()
            nextIndex = 0
            cleared = 0
            reason = MaskReason.EMPTY_PLAN
            degraded = false
            reasonText = ""
            lastMark = LockmaskMark.PLAIN
            stats = stats.copy(successCount = stats.successCount + 1)
            refreshStage()
            return publish()
        }
        for (block in blocks) {
            if (block.bytes <= 0) {
                return fail("区块 ${block.id} 字节数非法：${block.bytes}")
            }
        }
        val seen = mutableSetOf<Int>()
        for (block in blocks) {
            if (!seen.add(block.id)) {
                degraded = true
                return reject(MaskReason.DUPLICATE_ID, "区块序号重复：${block.id}")
            }
        }
        val ciphertext = blocks.filter { it.kind == BlockKind.CIPHERTEXT }
            .sortedWith(orderWithinGroup())
        val plaintext = blocks.filter { it.kind == BlockKind.PLAINTEXT }
            .sortedWith(orderWithinGroup())
        order = ciphertext + plaintext
        nextIndex = 0
        cleared = 0
        reason = MaskReason.OK
        degraded = false
        reasonText = ""
        lastMark = LockmaskMark.PLAIN
        stats = stats.copy(
            ciphertextCount = stats.ciphertextCount + ciphertext.size,
            plaintextCount = stats.plaintextCount + plaintext.size,
        )
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onAdvance(): MaskState {
        if (stage == LockmaskStage.Failed) {
            return reject(MaskReason.BAD_BYTES, "非法态拒绝推进")
        }
        if (nextIndex >= order.size) {
            degraded = true
            return reject(MaskReason.ADVANCE_EMPTY, "计划已擦完，无可推进区块")
        }
        cleared += 1
        nextIndex += 1
        reason = MaskReason.OK
        lastMark = LockmaskMark.PLAIN
        stats = stats.copy(advanceCount = stats.advanceCount + 1)
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 同类别次序：脏块优先，其次序号升序（判据②）。 */
    private fun orderWithinGroup(): Comparator<MaskBlock> =
        compareByDescending<MaskBlock> { it.dirty }.thenBy { it.id }

    private fun reject(code: MaskReason, text: String): MaskState {
        reason = code
        reasonText = text
        degraded = true
        lastMark = LockmaskMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        refreshStage()
        return publish()
    }

    private fun fail(text: String): MaskState {
        reason = MaskReason.BAD_BYTES
        reasonText = text
        stage = LockmaskStage.Failed
        lastMark = LockmaskMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        return publish()
    }

    private fun onReset(): MaskState {
        order = emptyList()
        nextIndex = 0
        cleared = 0
        reason = MaskReason.EMPTY_PLAN
        degraded = false
        stage = LockmaskStage.Empty
        reasonText = ""
        lastMark = LockmaskMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == LockmaskStage.Failed) {
            return
        }
        stage = when {
            order.isEmpty() -> LockmaskStage.Empty
            degraded -> LockmaskStage.Degraded
            else -> LockmaskStage.Ready
        }
    }

    private fun publish(): MaskState {
        val next = MaskState(
            order = order,
            nextIndex = nextIndex,
            clearedCount = cleared,
            allCleared = nextIndex >= order.size,
            reason = reason,
        )
        state = next
        return next
    }
}
