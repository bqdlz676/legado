package io.legado.app.core.host.tablecite

/**
 * 地址互转宿主（纯 JVM，无 IO / 协程 / 日志 / 随机 / 系统时钟）。
 *
 * 规则口径：
 * - 编码：0 起列下标转列字母（0→A，25→Z，26→AA），行号 +1；解码逆向精确换算。
 * - 地址需经去空白、字母归一写大写；凡做过归一化的记 [TableciteState.Degraded] 并附说明。
 * - 下标为负、地址缺列字母或行号为 0 / 前导零判非法，落 [TableciteState.Failed]；空地址落 Empty。
 */
sealed interface TableciteState {

    /** 互转正常，输入无需归一化。 */
    data class Ready(
        val ref: CellRef,
        val address: String,
    ) : TableciteState

    /** 互转完成但地址经过归一化：[note] 记录归一化原因。 */
    data class Degraded(
        val ref: CellRef,
        val address: String,
        val note: String,
    ) : TableciteState

    /** 地址为空，链路正常。 */
    data object Empty : TableciteState

    /** 入参非法：携带可读原因，等待下一次互转恢复。 */
    data class Failed(
        val reason: String,
    ) : TableciteState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [TableciteState] 一一对应。 */
enum class TableciteStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 互转宿主：一次 [encode] / [decode] 调用迁移一次状态；统计只读累计，不参与换算判定。
 */
class TableciteHost {

    private var stats: TableciteStats = TableciteStats.Empty

    private var state: TableciteState = TableciteState.Empty

    /**
     * 由 0 起下标编码 A1 地址，调用时刻 [nowMs] 由外部传入。
     */
    fun encode(col: Int, row: Int, nowMs: Long): TableciteState {
        stats = stats.bumpProbe(nowMs)
        if (col < 0 || row < 0) {
            state = TableciteState.Failed("negative index: col=$col row=$row")
            stats = stats.bumpMiss()
            return state
        }
        val letters = colToLetters(col)
        val address = letters + (row + 1).toString()
        state = TableciteState.Ready(CellRef(col, row), address)
        stats = stats.bumpEncoded()
        return state
    }

    /**
     * 由 A1 地址解码 0 起下标，调用时刻 [nowMs] 由外部传入。
     */
    fun decode(address: String, nowMs: Long): TableciteState {
        stats = stats.bumpProbe(nowMs)
        if (address.isBlank()) {
            state = TableciteState.Empty
            stats = stats.bumpMiss()
            return state
        }
        val trimmed = address.trim()
        val match = ADDRESS_PATTERN.matchEntire(trimmed)
        if (match == null) {
            state = TableciteState.Failed("malformed address: $address")
            stats = stats.bumpMiss()
            return state
        }
        val letters = match.groupValues[1]
        val digits = match.groupValues[2]
        val normalized = trimmed != address || letters.any { it.isLowerCase() }
        val canonicalLetters = letters.uppercase()
        val col = lettersToCol(canonicalLetters)
        val row = digits.toInt() - 1
        val canonical = canonicalLetters + digits
        val ref = CellRef(col, row)
        state = if (normalized) {
            TableciteState.Degraded(ref, canonical, "address normalized: trimmed and uppercased")
        } else {
            TableciteState.Ready(ref, canonical)
        }
        stats = stats.bumpDecoded()
        return state
    }

    /** 当前状态只读副本。 */
    fun state(): TableciteState = state

    /** 当前宿主显式状态。 */
    fun stage(): TableciteStage = when (state) {
        is TableciteState.Ready -> TableciteStage.Ready
        is TableciteState.Degraded -> TableciteStage.Degraded
        is TableciteState.Empty -> TableciteStage.Empty
        is TableciteState.Failed -> TableciteStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): TableciteStats = stats

    private fun colToLetters(col: Int): String {
        var n = col + 1
        val builder = StringBuilder()
        while (n > 0) {
            n -= 1
            builder.insert(0, ('A' + n % 26))
            n /= 26
        }
        return builder.toString()
    }

    private fun lettersToCol(letters: String): Int {
        var col = 0
        for (char in letters) {
            col = col * 26 + (char - 'A' + 1)
        }
        return col - 1
    }

    companion object {
        /** A1 地址：一个以上字母 + 1 起行号（禁前导零、禁 0）。 */
        private val ADDRESS_PATTERN = Regex("^([A-Za-z]+)([1-9]\\d*)$")
    }
}
