package io.legado.app.core.host.numblank

/**
 * 编号空态判定宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 判定口径（按优先级自上而下，先命中先返回）：
 * - 编号等于哨兵 [EMPTY_NUMBER]：编号为空，进 Empty 态。
 * - 位数为负：参数非法，进 Failed 态，不臆造位数。
 * - 位数为 0：空态，进 Degraded 态，提示按实际位数重算宽度。
 * - 字号小于等于 0：字号非法，进 Degraded 态，提示恢复默认字号。
 * - 其余为正常就绪态，文案键与建议均为空串。
 */
class NumblankHost {

    private val recorder = NumblankStatsRecorder()

    private var initialized = false
    private var last: BlankState = BlankState(0, 0, 0, BlankKind.None, "", "", "")
    private var lastMark: BlankMark = BlankMark.OK

    /** 投递一个判定事件，返回空态只读快照。 */
    fun accept(event: BlankEvent): BlankState = when (event) {
        is BlankEvent.Inspect -> inspect(event.number, event.digitCount, event.fontSize, event.nowMs)
        is BlankEvent.Reset -> onReset()
    }

    /** 检查一条编号登记，返回命中的空态文案键与建议。 */
    fun inspect(number: Int, digitCount: Int, fontSize: Int, nowMs: Long): BlankState {
        recorder.recordInspect(nowMs)
        if (number == EMPTY_NUMBER) {
            recorder.recordNumberEmpty()
            initialized = true
            lastMark = BlankMark.NUMBER_EMPTY
            last = BlankState(
                numberRaw = number,
                digitCount = digitCount,
                fontSize = fontSize,
                kind = BlankKind.NumberEmpty,
                copyKey = KEY_NUMBER,
                suggestion = SUGGEST_NUMBER,
                reason = "number empty",
            )
            return last
        }
        if (digitCount < MIN_DIGITS) {
            recorder.recordInvalid()
            initialized = true
            lastMark = BlankMark.INVALID
            last = BlankState(
                numberRaw = number,
                digitCount = digitCount,
                fontSize = fontSize,
                kind = BlankKind.None,
                copyKey = "",
                suggestion = "",
                reason = "digit count invalid",
            )
            return last
        }
        if (digitCount == DIGIT_ZERO) {
            recorder.recordDigitZero()
            initialized = true
            lastMark = BlankMark.DIGIT_ZERO
            last = BlankState(
                numberRaw = number,
                digitCount = digitCount,
                fontSize = fontSize,
                kind = BlankKind.DigitZero,
                copyKey = KEY_DIGITS,
                suggestion = SUGGEST_DIGITS,
                reason = "digit count zero",
            )
            return last
        }
        if (fontSize <= MIN_SIZE) {
            recorder.recordSizeInvalid()
            initialized = true
            lastMark = BlankMark.SIZE_INVALID
            last = BlankState(
                numberRaw = number,
                digitCount = digitCount,
                fontSize = fontSize,
                kind = BlankKind.SizeInvalid,
                copyKey = KEY_SIZE,
                suggestion = SUGGEST_SIZE,
                reason = "font size invalid",
            )
            return last
        }
        initialized = true
        lastMark = BlankMark.OK
        last = BlankState(
            numberRaw = number,
            digitCount = digitCount,
            fontSize = fontSize,
            kind = BlankKind.None,
            copyKey = "",
            suggestion = "",
            reason = "",
        )
        return last
    }

    /** 当前空态只读快照。 */
    fun state(): BlankState = last

    /** 当前宿主显式状态。 */
    fun stage(): BlankStage = when {
        !initialized -> BlankStage.Empty
        lastMark == BlankMark.NUMBER_EMPTY -> BlankStage.Empty
        lastMark == BlankMark.INVALID -> BlankStage.Failed
        lastMark == BlankMark.DIGIT_ZERO -> BlankStage.Degraded
        lastMark == BlankMark.SIZE_INVALID -> BlankStage.Degraded
        else -> BlankStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): NumblankStats = recorder.snapshot()

    private fun onReset(): BlankState {
        initialized = false
        lastMark = BlankMark.OK
        last = BlankState(0, 0, 0, BlankKind.None, "", "", "")
        return last
    }

    private companion object {
        const val MIN_DIGITS: Int = 0
        const val MIN_SIZE: Int = 0
        const val DIGIT_ZERO: Int = 0
        const val EMPTY_NUMBER: Int = Int.MIN_VALUE
        const val KEY_NUMBER: String = "num.blank.number"
        const val KEY_DIGITS: String = "num.blank.digits"
        const val KEY_SIZE: String = "num.blank.size"
        const val SUGGEST_NUMBER: String = "请在藏书登记处补录编号后再烫印"
        const val SUGGEST_DIGITS: String = "按编号实际位数重算版心宽度"
        const val SUGGEST_SIZE: String = "恢复默认字号后再排版"
    }
}
