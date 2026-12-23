package io.legado.app.core.reading.state.select

/** 选区收尾方式：清空 / 保留。 */
enum class ClearMode {
    /** 清空当前选区；上次区间记录不动。 */
    CLEAR,

    /** 保留当前选区，并复制一份到上次区间供恢复。 */
    RETAIN
}

/**
 * 选区收尾：清空与保留两种；保留时记录上次区间。
 *
 * 〔口径〕
 * - [setCurrent] 记录当前选区；非法区间不入记。
 * - [dismiss] 按模式收尾：RETAIN 把当前区间复制到 lastRange，当前不变；
 *   CLEAR 置空当前，lastRange 不动。
 * - [restoreLast] 取上次区间；无记录返 null。
 */
class SelectClear {

    private var current: TextRange? = null
    private var lastRange: TextRange? = null

    /** 登记当前选区；非法区间忽略。 */
    fun setCurrent(range: TextRange) {
        if (range.isValid) current = range
    }

    /** 当前选区；无则 null。 */
    fun current(): TextRange? = current

    /** 上次保留的区间；无则 null。 */
    fun lastRange(): TextRange? = lastRange

    /**
     * 收尾。
     * @return 收尾后的当前选区（CLEAR 后为 null）。
     */
    fun dismiss(mode: ClearMode): TextRange? {
        when (mode) {
            ClearMode.RETAIN -> current?.let { lastRange = it }
            ClearMode.CLEAR -> current = null
        }
        return current
    }

    /** 恢复上次保留的区间。 */
    fun restoreLast(): TextRange? = lastRange
}
