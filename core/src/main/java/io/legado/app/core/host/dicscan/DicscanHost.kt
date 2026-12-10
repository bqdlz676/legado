package io.legado.app.core.host.dicscan

import kotlin.math.max
import kotlin.math.min

/**
 * 正文扫描取词宿主（纯 JVM，无 IO / 协程 / 日志 / 随机 / 系统时钟）。
 *
 * 规则口径：
 * - 成字词：字母、数字、汉字；标点、空白在切词处切断，不进候选。
 * - 光标前：取紧贴光标的连续成字词的后缀，长度 1..窗口；光标后：取前缀，长度 1..窗口。
 * - 越界光标（<0 或 >文本长度）判非法，置 [DicscanState.Failed]，不静默截断。
 * - 两侧成字词超出窗口的部分记入 [DicscanState.Degraded.clipped]，候选仍按窗口发出。
 */
sealed interface DicscanState {

    /** 正常出词，未触发截断。 */
    data class Ready(
        val candidates: List<ScanCandidate>,
    ) : DicscanState

    /** 出词正常，但两侧成字词超出窗口；[clipped] 为被窗口截掉的字数。 */
    data class Degraded(
        val candidates: List<ScanCandidate>,
        val clipped: Int,
    ) : DicscanState

    /** 光标前后均无成字词，链路正常。 */
    data object Empty : DicscanState

    /** 入参非法：携带可读原因，等待下一次扫描恢复。 */
    data class Failed(
        val reason: String,
    ) : DicscanState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [DicscanState] 一一对应。 */
enum class DicscanStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 扫描宿主：一次 [scan] 调用迁移一次状态；统计只读累计，不参与取词判定。
 *
 * @param maxWindow 每侧最长取词字数；构造时夹到 [MIN_WINDOW]..[MAX_WINDOW]。
 */
class DicscanHost(maxWindow: Int) {

    private val window: Int = maxWindow.coerceIn(MIN_WINDOW, MAX_WINDOW)

    private var stats: DicscanStats = DicscanStats.Empty

    private var state: DicscanState = DicscanState.Empty

    /**
     * 扫描 [text]，光标下标 [caret]。返回迁移后的状态；非法入参不抛异常，落 Failed。
     * 为什么标点处切断：成字词只取连续字母/数字/汉字，标点空白不进候选；窗口夹界，越界光标判非法不静默截断。
     */
    fun scan(text: String, caret: Int): DicscanState {
        stats = stats.bumpScan()
        if (caret < 0 || caret > text.length) {
            state = DicscanState.Failed("caret=$caret out of range 0..${text.length}")
            stats = stats.bumpMiss()
            return state
        }
        val before = collectBefore(text, caret)
        val after = collectAfter(text, caret)
        val candidates = mutableListOf<ScanCandidate>()
        for (k in 1..min(window, before.length)) {
            val word = before.substring(before.length - k)
            candidates.add(
                ScanCandidate(
                    word = word,
                    side = ScanSide.Before,
                    startIndex = caret - k,
                    length = k,
                ),
            )
        }
        for (k in 1..min(window, after.length)) {
            val word = after.substring(0, k)
            candidates.add(
                ScanCandidate(
                    word = word,
                    side = ScanSide.After,
                    startIndex = caret,
                    length = k,
                ),
            )
        }
        if (candidates.isEmpty()) {
            state = DicscanState.Empty
            stats = stats.bumpMiss()
            return state
        }
        val clipped = max(0, before.length - window) + max(0, after.length - window)
        state = if (clipped > 0) {
            DicscanState.Degraded(candidates.toList(), clipped)
        } else {
            DicscanState.Ready(candidates.toList())
        }
        stats = stats.bumpHit(candidates.size)
        return state
    }

    /** 当前状态只读副本；引用透出后内部状态字段不被外部改乱。 */
    fun state(): DicscanState = state

    /** 当前宿主显式状态；视觉层按枚举分流，不必逐条密封状态做 when。 */
    fun stage(): DicscanStage = when (state) {
        is DicscanState.Ready -> DicscanStage.Ready
        is DicscanState.Degraded -> DicscanStage.Degraded
        is DicscanState.Empty -> DicscanStage.Empty
        is DicscanState.Failed -> DicscanStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): DicscanStats = stats

    private fun collectBefore(text: String, caret: Int): String {
        var end = caret
        while (end > 0 && isWordChar(text[end - 1])) end--
        return text.substring(end, caret)
    }

    private fun collectAfter(text: String, caret: Int): String {
        var start = caret
        while (start < text.length && isWordChar(text[start])) start++
        return text.substring(caret, start)
    }

    private fun isWordChar(ch: Char): Boolean = ch.isLetter() || ch.isDigit()

    companion object {
        private const val MIN_WINDOW = 1
        private const val MAX_WINDOW = 4
    }
}
