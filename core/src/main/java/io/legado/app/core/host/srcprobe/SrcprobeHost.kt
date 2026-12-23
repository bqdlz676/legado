package io.legado.app.core.host.srcprobe

/**
 * 静态探针状态机（纯 JVM，不联网不解析 HTML；事件进结论出）。
 * 判据：① 空/空白拒绝 ② 三类括号成对 ③ 方括号内属性名非空
 * ④ 合法 XPath/CSS 判 valid ⑤ 问题码分流 ⑥ 四态 Ready/Degraded/Empty/Failed。
 */
class SrcprobeHost {

    private companion object {
        const val ISSUE_EMPTY = "空选择器拒绝"
        const val ISSUE_BRACKET = "括号不配对"
        const val ISSUE_ATTR = "属性名缺失"
        const val CONTROL_CODE_MAX = 31
    }

    var state: ProbeState = ProbeState(emptyList(), 0L)
        private set
    var stage: SrcprobeStage = SrcprobeStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: SrcprobeMark = SrcprobeMark.PLAIN
        private set
    var stats: SrcprobeStats = SrcprobeStats.Empty
        private set

    private var results: List<ProbeResult> = emptyList()
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SrcprobeEvent): ProbeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SrcprobeEvent.Probe -> onProbe(event.inputs, event.nowMs)
            is SrcprobeEvent.Reset -> onReset()
        }
    }

    private fun onProbe(inputs: List<ProbeInput>, nowMs: Long): ProbeState {
        if (stage == SrcprobeStage.Failed) return reject()
        for (input in inputs) {
            if (hasControlChar(input.raw)) {
                fail("选择器含控制字符：${input.raw}")
                return publish(nowMs)
            }
        }
        val probed = inputs.map { probeOne(it) }
        val valid = probed.count { it.valid }
        val invalid = probed.size - valid
        results = probed
        if (invalid > 0) {
            degraded = true
            stats = stats.copy(invalidCount = stats.invalidCount + invalid)
            lastMark = SrcprobeMark.INVALID
        } else {
            lastMark = SrcprobeMark.PLAIN
        }
        stats = stats.copy(validCount = stats.validCount + valid)
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish(nowMs)
    }

    private fun onReset(): ProbeState {
        results = emptyList()
        degraded = false
        reason = ""
        stage = SrcprobeStage.Empty
        lastMark = SrcprobeMark.PLAIN
        return publish(0L)
    }

    /** 单条形态校验：空串先走拒绝支路，非空再查括号与属性。 */
    private fun probeOne(input: ProbeInput): ProbeResult {
        val raw = input.raw
        val issues = mutableListOf<String>()
        if (raw.isBlank()) {
            issues.add(ISSUE_EMPTY)
        } else {
            if (!bracketsPaired(raw)) issues.add(ISSUE_BRACKET)
            if (!attributeNamesPresent(raw)) issues.add(ISSUE_ATTR)
        }
        return ProbeResult(raw, input.kind, issues.isEmpty(), issues.toList())
    }

    /** 判据②：三类括号各自计数归零且过程中不为负。 */
    private fun bracketsPaired(raw: String): Boolean {
        var paren = 0
        var square = 0
        var curly = 0
        for (ch in raw) {
            when (ch) {
                '(' -> paren += 1
                ')' -> paren -= 1
                '[' -> square += 1
                ']' -> square -= 1
                '{' -> curly += 1
                '}' -> curly -= 1
            }
            if (paren < 0 || square < 0 || curly < 0) return false
        }
        return paren == 0 && square == 0 && curly == 0
    }

    /** 判据③：每个已闭合方括号内，`=` 前的属性名去空白后非空。 */
    private fun attributeNamesPresent(raw: String): Boolean {
        var i = 0
        while (i < raw.length) {
            if (raw[i] != '[') {
                i += 1
                continue
            }
            val close = raw.indexOf(']', i)
            // 无闭合方括号已由括号支路报问题，这里不重复记属性缺失。
            if (close < 0) return true
            val inner = raw.substring(i + 1, close)
            if (inner.substringBefore('=').trim().isEmpty()) return false
            i = close + 1
        }
        return true
    }

    private fun hasControlChar(text: String): Boolean =
        text.any { it.code <= CONTROL_CODE_MAX && !it.isWhitespace() }

    private fun refreshStage() {
        if (stage == SrcprobeStage.Failed) return
        stage = when {
            results.isEmpty() -> SrcprobeStage.Empty
            degraded -> SrcprobeStage.Degraded
            else -> SrcprobeStage.Ready
        }
    }

    private fun reject(): ProbeState {
        lastMark = SrcprobeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = SrcprobeStage.Failed
        lastMark = SrcprobeMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): ProbeState {
        state = ProbeState(results, nowMs)
        return state
    }
}
