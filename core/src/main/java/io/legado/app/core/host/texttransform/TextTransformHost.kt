package io.legado.app.core.host.texttransform

import io.legado.app.core.host.texttransform.SIMP_TO_TRAD
import io.legado.app.core.host.texttransform.TRAD_TO_SIMP
import io.legado.app.core.host.texttransform.TextTransformEvent
import io.legado.app.core.host.texttransform.TextTransformMark
import io.legado.app.core.host.texttransform.TextTransformStage
import io.legado.app.core.host.texttransform.TextTransformStats
import io.legado.app.core.host.texttransform.TransformKind
import io.legado.app.core.host.texttransform.TransformState

/**
 * 文本变换面板状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 繁简只查包内 20 条常用字表，未命中汉字原样保留（判据①）；
 * - 同种类二次应用结果不变则计幂等，不入 applied 栈（判据②）；
 * - `Undo` 弹出上一步原文与栈顶种类，空栈计 rejected（判据③）；
 * - 全角 / 半角只改写 ASCII 可打印字符与全角标点区间，其余字符保留（判据④）；
 * - `Load` 清空 applied 栈与历史（判据⑤）；
 * - 状态派生：有未命中字符为 Degraded；原文为空为 Empty；其余 Ready（判据⑥）。
 *
 * 边界兜底：复位只清状态，累计统计不清零；变换在空串上幂等返回，不抛异常。
 */
class TextTransformHost {

    /** 当前变换快照（不可变，外部只读）。 */
    var state: TransformState = TransformState(original = "", current = "", applied = emptyList())
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: TextTransformStage = TextTransformStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: TextTransformMark = TextTransformMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TextTransformStats = TextTransformStats.Empty
        private set

    private var original: String = ""
    private var current: String = ""
    private val applied: MutableList<TransformKind> = mutableListOf()
    private val history: MutableList<String> = mutableListOf()
    private var hasMiss: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: TextTransformEvent): TransformState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = TextTransformMark.PLAIN
        return when (event) {
            is TextTransformEvent.Load -> onLoad(event.text)
            is TextTransformEvent.Apply -> onApply(event.kind)
            TextTransformEvent.Undo -> onUndo()
            TextTransformEvent.Reset -> onReset()
        }
    }

    private fun onLoad(text: String): TransformState {
        original = text
        current = text
        applied.clear()
        history.clear()
        hasMiss = false
        stage = deriveStage()
        return snapshot()
    }

    private fun onApply(kind: TransformKind): TransformState {
        val transformed = applyKind(kind, current)
        val isSimpTrad = kind == TransformKind.SIMPLIFIED || kind == TransformKind.TRADITIONAL
        val missed = if (isSimpTrad) countUnmapped(current) else 0
        if (transformed == current) {
            // 未命中汉字原样保留时文本虽未变，仍须落未命中账；不能被幂等早退吞掉。
            if (missed > 0) {
                hasMiss = true
                stats = stats.copy(missedCount = stats.missedCount + missed)
                lastMark = TextTransformMark.MISS
            } else {
                lastMark = TextTransformMark.IDEMPOTENT
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            }
            stage = deriveStage()
            return snapshot()
        }
        history.add(current)
        current = transformed
        applied.add(kind)
        if (isSimpTrad && missed > 0) {
            hasMiss = true
            stats = stats.copy(missedCount = stats.missedCount + missed)
            lastMark = TextTransformMark.MISS
        }
        stage = deriveStage()
        return snapshot()
    }

    private fun onUndo(): TransformState {
        if (history.isEmpty()) {
            lastMark = TextTransformMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        current = history.removeAt(history.size - 1)
        if (applied.isNotEmpty()) {
            applied.removeAt(applied.size - 1)
        }
        return snapshot()
    }

    private fun onReset(): TransformState {
        original = ""
        current = ""
        applied.clear()
        history.clear()
        hasMiss = false
        stage = TextTransformStage.Empty
        return snapshot()
    }

    private fun applyKind(kind: TransformKind, source: String): String = buildString {
        for (char in source) {
            append(
                when (kind) {
                    TransformKind.SIMPLIFIED -> TRAD_TO_SIMP[char] ?: char
                    TransformKind.TRADITIONAL -> SIMP_TO_TRAD[char] ?: char
                    TransformKind.FULLWIDTH -> toFullWidth(char)
                    TransformKind.HALFWIDTH -> toHalfWidth(char)
                    TransformKind.UPPER -> char.uppercaseChar()
                    TransformKind.LOWER -> char.lowercaseChar()
                },
            )
        }
    }

    private fun toFullWidth(char: Char): Char {
        if (char == ' ') {
            return '　'
        }
        val code = char.code
        if (code in 0x21..0x7E) {
            return (0xFF01 + (code - 0x21)).toChar()
        }
        return char
    }

    private fun toHalfWidth(char: Char): Char {
        if (char == '　') {
            return ' '
        }
        val code = char.code
        if (code in 0xFF01..0xFF5E) {
            return (0x21 + (code - 0xFF01)).toChar()
        }
        return char
    }

    /** 统计 CJK 基本区里不在繁简对照表内的汉字个数。 */
    private fun countUnmapped(text: String): Int {
        var missed = 0
        for (char in text) {
            val code = char.code
            if (code in 0x4E00..0x9FFF && char !in SIMP_TO_TRAD && char !in TRAD_TO_SIMP) {
                missed += 1
            }
        }
        return missed
    }

    private fun deriveStage(): TextTransformStage {
        if (original.isEmpty()) {
            return TextTransformStage.Empty
        }
        if (hasMiss) {
            return TextTransformStage.Degraded
        }
        return TextTransformStage.Ready
    }

    private fun snapshot(): TransformState {
        state = TransformState(
            original = original,
            current = current,
            applied = applied.toList(),
        )
        return state
    }
}
