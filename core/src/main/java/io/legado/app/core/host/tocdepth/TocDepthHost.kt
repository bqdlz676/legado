package io.legado.app.core.host.tocdepth

import io.legado.app.core.host.tocdepth.DepthEntry
import io.legado.app.core.host.tocdepth.DepthEvent
import io.legado.app.core.host.tocdepth.DepthMark
import io.legado.app.core.host.tocdepth.DepthStage
import io.legado.app.core.host.tocdepth.DepthState
import io.legado.app.core.host.tocdepth.DepthScheme
import io.legado.app.core.host.tocdepth.TocDepthStats

/**
 * 标题层级推断状态机迁移器（纯 JVM，可单测）。
 *
 * 编号归约规则：
 * - 「卷一 / 卷二」中文数字卷号 → 深度 0（JUAN_CN）；
 * - 「第一章 / 第一回 / 第一节」数字或中文数字章号 → 深度 1（ZHANG_CN）；
 * - 「1.2」点分编号 → 深度 = 段数 - 1，超出 0..2 视为异常（DOTTED）；
 * - 「一、」中文数字顿号编号 → 深度 1（CN_DUN）；
 * - 空标题、残号（第章 / 卷）、无法匹配的编号 → UNKNOWN，深度 -1，序列落 Degraded；
 * - 四态：Ready / Degraded（含异常编号）/ Empty（零标题）/ Failed（数据缺失）。
 */
class TocDepthHost {

    /** 当前推断快照（不可变，外部只读）。 */
    var state: DepthState = DepthState(emptyList(), emptyList())
        private set

    /** 宿主显式状态。 */
    var stage: DepthStage = DepthStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: DepthMark = DepthMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TocDepthStats = TocDepthStats.Empty
        private set

    /** 已推断条目，按装载顺序保留。 */
    private var entries: List<DepthEntry> = emptyList()

    /** 事件入口。 */
    fun dispatch(event: DepthEvent): DepthState {
        val eventMs = when (event) {
            is DepthEvent.Analyze -> event.nowMs
            is DepthEvent.AnalyzeOne -> event.nowMs
            is DepthEvent.DataMissing -> event.nowMs
        }
        stats = stats.copy(eventTotal = stats.eventTotal + 1, lastEventMs = eventMs)
        when (event) {
            is DepthEvent.Analyze -> onAnalyze(event.titles)
            is DepthEvent.AnalyzeOne -> onAnalyzeOne(event.title)
            is DepthEvent.DataMissing -> onDataMissing(event.reason)
        }
        return state
    }

    private fun onAnalyze(titles: List<String>) {
        entries = titles.map { infer(it) }
        settle()
    }

    private fun onAnalyzeOne(title: String) {
        entries = entries + infer(title)
        settle()
    }

    private fun onDataMissing(reason: String) {
        entries = emptyList()
        stage = DepthStage.Failed
        this.reason = reason
        lastMark = DepthMark.INVALID
        publish()
    }

    /** 按当前条目集合收口四态。 */
    private fun settle() {
        val bad = entries.filter { it.scheme == DepthScheme.UNKNOWN }
        when {
            entries.isEmpty() -> {
                stage = DepthStage.Empty
                lastMark = DepthMark.PLAIN
            }
            bad.isNotEmpty() -> {
                stage = DepthStage.Degraded
                lastMark = DepthMark.DEGRADED
                stats = stats.copy(degradedCount = stats.degradedCount + 1)
            }
            else -> {
                stage = DepthStage.Ready
                lastMark = DepthMark.PLAIN
            }
        }
        reason = ""
        publish()
    }

    private fun infer(title: String): DepthEntry {
        val t = title.trim()
        if (t.isEmpty()) {
            return fail(t)
        }
        if (t.startsWith("卷") && isCnNumRun(t.substring(1))) {
            return DepthEntry(t, 0, DepthScheme.JUAN_CN)
        }
        if (isZhangHead(t)) {
            val mid = t.substring(1, t.length - 1)
            if (mid.isNotEmpty() && (mid.all { it.isDigit() } || isCnNumRun(mid))) {
                return DepthEntry(t, 1, DepthScheme.ZHANG_CN)
            }
        }
        if (t.contains(".")) {
            val parts = t.split(".")
            if (parts.size >= 2 && parts.all { it.isNotEmpty() && it.all { c -> c.isDigit() } }) {
                val depth = parts.size - 1
                if (depth in 0..2) {
                    return DepthEntry(t, depth, DepthScheme.DOTTED)
                }
                return fail(t)
            }
        }
        val dun = t.indexOf("、")
        if (dun > 0 && isCnNumRun(t.substring(0, dun))) {
            return DepthEntry(t, 1, DepthScheme.CN_DUN)
        }
        return fail(t)
    }

    private fun isZhangHead(t: String): Boolean {
        if (!t.startsWith("第")) {
            return false
        }
        return t.endsWith("章") || t.endsWith("回") || t.endsWith("节")
    }

    private fun fail(title: String): DepthEntry {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        return DepthEntry(title, -1, DepthScheme.UNKNOWN)
    }

    private fun isCnNumRun(s: String): Boolean {
        if (s.isEmpty()) {
            return false
        }
        return s.all { it in CN_NUMERALS }
    }

    private fun publish() {
        val degradedTitles = entries.filter { it.scheme == DepthScheme.UNKNOWN }.map { it.title }
        state = DepthState(entries = entries, degradedTitles = degradedTitles)
    }

    private companion object {
        /** 可识别的中文数字字符集；只做成员判定，不做数值换算。 */
        const val CN_NUMERALS = "零一二三四五六七八九十百"
    }
}
