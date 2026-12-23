package io.legado.app.core.host.lockpin

/**
 * 数字口令校验状态机（纯 JVM，可单测）。
 *
 * 判定要点（对应派单判据）：
 * - ① 规范化先去全部空白，再做位数与字符校验。
 * - ② 位数钳在 [4, 8]，不足 TOO_SHORT、超出 TOO_LONG。
 * - ③ 非数字字符一律拒绝，原因码 NON_DIGIT。
 * - ④ 弱模式：全同数字 / 递增顺子 / 递减顺子，置 weak 并降级观察。
 * - ⑤ 规范化通过后才与基准比对，不一致给 MISMATCH；连续失败达上限进 Failed。
 * - ⑥ 四态 Ready / Degraded(弱或被拒) / Empty(未登记) / Failed(锁定)。
 *
 * Host 不做哈希、不取系统时钟、不碰平台类型。
 */
class LockpinHost {

    private companion object {
        /** 口令位数下限（判据②）。 */
        const val MIN_LEN = 4

        /** 口令位数上限。 */
        const val MAX_LEN = 8

        /** 连续失败上限，达此值进入锁定态（判据⑤）。 */
        const val MAX_FAIL = 5

        /** 判定弱模式的最短长度，避免两位同字误报。 */
        const val WEAK_MIN_LEN = 3
    }

    /** 当前判定快照（不可变，外部只读）。 */
    var state: PinState = PinState(
        reference = "",
        normalizedInput = "",
        matched = false,
        reason = PinReason.OK,
        attemptCount = 0,
        weak = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: LockpinStage = LockpinStage.Empty
        private set

    /** 拒绝或锁定的文字说明；常规态为空串，不用 null 兜底。 */
    var reasonText: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: LockpinMark = LockpinMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: LockpinStats = LockpinStats.Empty
        private set

    /** 规范化后的基准口令。 */
    private var reference: String = ""

    /** 最近一次规范化输入。 */
    private var normalizedInput: String = ""

    /** 最近一次是否一致。 */
    private var matched: Boolean = false

    /** 最近一次结论原因码。 */
    private var reason: PinReason = PinReason.OK

    /** 累计比对次数。 */
    private var attempts: Int = 0

    /** 最近一次是否弱模式。 */
    private var weak: Boolean = false

    /** 连续未通过次数。 */
    private var consecutiveFails: Int = 0

    /** 是否出现过降级（弱口令或被拒）。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: LockpinEvent): PinState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is LockpinEvent.SetReference -> onSetReference(event.raw)
            is LockpinEvent.Check -> onCheck(event.raw)
            is LockpinEvent.Reset -> onReset()
        }
    }

    private fun onSetReference(raw: String): PinState {
        if (stage == LockpinStage.Failed) {
            return reject(PinReason.NO_REFERENCE, "锁定态拒绝登记")
        }
        val norm = normalize(raw)
        val invalid = structuralReason(norm)
        if (invalid != null) {
            degraded = true
            return reject(invalid, "基准口令非法：$invalid")
        }
        reference = norm
        normalizedInput = ""
        matched = false
        reason = PinReason.OK
        weak = isWeak(norm)
        consecutiveFails = 0
        degraded = weak
        reasonText = ""
        lastMark = if (weak) LockpinMark.DEGRADED else LockpinMark.PLAIN
        if (weak) {
            stats = stats.copy(weakCount = stats.weakCount + 1)
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onCheck(raw: String): PinState {
        attempts += 1
        if (stage == LockpinStage.Failed) {
            return reject(PinReason.NO_REFERENCE, "锁定态拒绝校验")
        }
        if (reference.isEmpty()) {
            return reject(PinReason.NO_REFERENCE, "尚未登记基准口令")
        }
        val norm = normalize(raw)
        normalizedInput = norm
        val invalid = structuralReason(norm)
        if (invalid != null) {
            return failAttempt(invalid, "输入非法：$invalid")
        }
        weak = isWeak(norm)
        if (weak) {
            stats = stats.copy(weakCount = stats.weakCount + 1)
            degraded = true
        }
        if (norm != reference) {
            return failAttempt(PinReason.MISMATCH, "口令与基准不一致")
        }
        matched = true
        reason = PinReason.OK
        consecutiveFails = 0
        reasonText = ""
        lastMark = if (weak) LockpinMark.DEGRADED else LockpinMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        stats = stats.copy(matchedCount = stats.matchedCount + 1)
        refreshStage()
        return publish()
    }

    /** 去空白规范化：剔除所有空白字符，保留数字与其他字符待后续校验。 */
    private fun normalize(raw: String): String = raw.filter { !it.isWhitespace() }

    /** 结构性校验：返回首个命中的拒绝原因码；合法返回 null。 */
    private fun structuralReason(norm: String): PinReason? {
        if (norm.isEmpty()) {
            return PinReason.EMPTY
        }
        if (!norm.all { it.isDigit() }) {
            return PinReason.NON_DIGIT
        }
        if (norm.length < MIN_LEN) {
            return PinReason.TOO_SHORT
        }
        if (norm.length > MAX_LEN) {
            return PinReason.TOO_LONG
        }
        return null
    }

    /** 弱模式：全同、递增顺子、递减顺子（判据④）。 */
    private fun isWeak(norm: String): Boolean {
        if (norm.length < WEAK_MIN_LEN) {
            return false
        }
        val digits = norm.map { it.digitToInt() }
        val allSame = digits.all { it == digits[0] }
        var ascending = true
        var descending = true
        for (i in 1 until digits.size) {
            if (digits[i] != digits[i - 1] + 1) {
                ascending = false
            }
            if (digits[i] != digits[i - 1] - 1) {
                descending = false
            }
        }
        return allSame || ascending || descending
    }

    private fun failAttempt(code: PinReason, text: String): PinState {
        matched = false
        reason = code
        consecutiveFails += 1
        stats = stats.copy(mismatchCount = stats.mismatchCount + 1)
        return reject(code, text)
    }

    private fun reject(code: PinReason, text: String): PinState {
        reason = code
        reasonText = text
        degraded = true
        lastMark = LockpinMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        if (consecutiveFails >= MAX_FAIL) {
            stage = LockpinStage.Failed
            lastMark = LockpinMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        } else {
            refreshStage()
        }
        return publish()
    }

    private fun onReset(): PinState {
        reference = ""
        normalizedInput = ""
        matched = false
        reason = PinReason.OK
        attempts = 0
        weak = false
        consecutiveFails = 0
        degraded = false
        stage = LockpinStage.Empty
        reasonText = ""
        lastMark = LockpinMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == LockpinStage.Failed) {
            return
        }
        stage = when {
            reference.isEmpty() -> LockpinStage.Empty
            degraded -> LockpinStage.Degraded
            else -> LockpinStage.Ready
        }
    }

    private fun publish(): PinState {
        state = PinState(
            reference = reference,
            normalizedInput = normalizedInput,
            matched = matched,
            reason = reason,
            attemptCount = attempts,
            weak = weak,
        )
        return state
    }
}
