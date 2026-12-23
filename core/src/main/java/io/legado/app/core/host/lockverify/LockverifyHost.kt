package io.legado.app.core.host.lockverify

/**
 * 手势密码比对状态机（纯 JVM，可单测）。
 *
 * 判定要点（对应派单判据）：
 * - ① 基准手势登记：空序列回到 Empty；结构合法才落 Ready。
 * - ② 长度不足最小手势长度一律拒绝，原因码 TOO_SHORT。
 * - ③ 重复落点、越界坐标一律拒绝，原因码 DUPLICATE_POINT / OUT_OF_BOUNDS。
 * - ④ 比对先比长度再比点序，分别给 LENGTH_MISMATCH / SEQUENCE_MISMATCH。
 * - ⑤ 连续失败达上限进入 Failed 锁定；复位后解除。
 * - ⑥ 四态 Ready / Degraded(被拒观察) / Empty(未登记) / Failed(锁定)。
 *
 * Host 不取系统时钟、不碰平台类型；时间相关判定不在本包。
 */
class LockverifyHost {

    private companion object {
        /** 九宫格单边格数，合法坐标 [0, 2]（判据③）。 */
        const val GRID_SIZE = 3

        /** 手势最小落点个数（判据②）。 */
        const val MIN_LEN = 4

        /** 连续失败上限，达此值进入锁定态（判据⑤）。 */
        const val MAX_FAIL = 5
    }

    /** 当前判定快照（不可变，外部只读）。 */
    var state: LockverifyState = LockverifyState(
        reference = emptyList(),
        lastInput = emptyList(),
        matched = false,
        reason = VerifyReason.OK,
        attemptCount = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: LockverifyStage = LockverifyStage.Empty
        private set

    /** 锁定或拒绝的文字说明；常规态为空串，不用 null 兜底。 */
    var reasonText: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: LockverifyMark = LockverifyMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: LockverifyStats = LockverifyStats.Empty
        private set

    /** 已存基准点序列。 */
    private var reference: List<GesturePoint> = emptyList()

    /** 最近一次输入序列。 */
    private var lastInput: List<GesturePoint> = emptyList()

    /** 最近一次是否通过。 */
    private var matched: Boolean = false

    /** 最近一次结论原因码。 */
    private var reason: VerifyReason = VerifyReason.OK

    /** 累计比对次数。 */
    private var attempts: Int = 0

    /** 连续未通过次数。 */
    private var consecutiveFails: Int = 0

    /** 是否出现过被拒降级。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: LockverifyEvent): LockverifyState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is LockverifyEvent.DataReady -> onDataReady(event.reference)
            is LockverifyEvent.Attempt -> onAttempt(event.input)
            is LockverifyEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(raw: List<GesturePoint>): LockverifyState {
        if (stage == LockverifyStage.Failed) {
            return reject(VerifyReason.NO_REFERENCE, "锁定态拒绝登记")
        }
        if (raw.isEmpty()) {
            reference = emptyList()
            lastInput = emptyList()
            matched = false
            reason = VerifyReason.NO_REFERENCE
            consecutiveFails = 0
            degraded = false
            reasonText = ""
            lastMark = LockverifyMark.PLAIN
            stats = stats.copy(successCount = stats.successCount + 1)
            refreshStage()
            return publish()
        }
        val invalid = validate(raw)
        if (invalid != null) {
            degraded = true
            return reject(invalid, "基准手势结构非法：$invalid")
        }
        reference = raw
        lastInput = emptyList()
        matched = false
        reason = VerifyReason.OK
        consecutiveFails = 0
        degraded = false
        reasonText = ""
        lastMark = LockverifyMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onAttempt(input: List<GesturePoint>): LockverifyState {
        attempts += 1
        if (stage == LockverifyStage.Failed) {
            return reject(VerifyReason.NO_REFERENCE, "锁定态拒绝比对")
        }
        if (reference.isEmpty()) {
            return reject(VerifyReason.NO_REFERENCE, "尚未登记基准手势")
        }
        lastInput = input
        val invalid = validate(input)
        if (invalid != null) {
            return failAttempt(invalid, "输入结构非法：$invalid")
        }
        if (input.size != reference.size) {
            return failAttempt(VerifyReason.LENGTH_MISMATCH, "长度 ${input.size} 与基准 ${reference.size} 不一致")
        }
        if (input != reference) {
            return failAttempt(VerifyReason.SEQUENCE_MISMATCH, "点序与基准不一致")
        }
        matched = true
        reason = VerifyReason.OK
        consecutiveFails = 0
        reasonText = ""
        lastMark = LockverifyMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        stats = stats.copy(matchedCount = stats.matchedCount + 1)
        refreshStage()
        return publish()
    }

    /** 结构校验：返回首个命中的拒绝原因码；合法返回 null。 */
    private fun validate(seq: List<GesturePoint>): VerifyReason? {
        if (seq.isEmpty()) {
            return VerifyReason.EMPTY_INPUT
        }
        for (point in seq) {
            if (point.row < 0 || point.row >= GRID_SIZE || point.col < 0 || point.col >= GRID_SIZE) {
                return VerifyReason.OUT_OF_BOUNDS
            }
        }
        val seen = mutableSetOf<GesturePoint>()
        for (point in seq) {
            if (!seen.add(point)) {
                return VerifyReason.DUPLICATE_POINT
            }
        }
        if (seq.size < MIN_LEN) {
            return VerifyReason.TOO_SHORT
        }
        return null
    }

    private fun failAttempt(code: VerifyReason, text: String): LockverifyState {
        matched = false
        reason = code
        consecutiveFails += 1
        stats = stats.copy(mismatchCount = stats.mismatchCount + 1)
        return reject(code, text)
    }

    private fun reject(code: VerifyReason, text: String): LockverifyState {
        reason = code
        reasonText = text
        degraded = true
        lastMark = LockverifyMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        if (consecutiveFails >= MAX_FAIL) {
            stage = LockverifyStage.Failed
            lastMark = LockverifyMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        } else {
            refreshStage()
        }
        return publish()
    }

    private fun onReset(): LockverifyState {
        reference = emptyList()
        lastInput = emptyList()
        matched = false
        reason = VerifyReason.OK
        attempts = 0
        consecutiveFails = 0
        degraded = false
        stage = LockverifyStage.Empty
        reasonText = ""
        lastMark = LockverifyMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == LockverifyStage.Failed) {
            return
        }
        stage = when {
            reference.isEmpty() -> LockverifyStage.Empty
            degraded -> LockverifyStage.Degraded
            else -> LockverifyStage.Ready
        }
    }

    private fun publish(): LockverifyState {
        state = LockverifyState(
            reference = reference,
            lastInput = lastInput,
            matched = matched,
            reason = reason,
            attemptCount = attempts,
        )
        return state
    }
}
