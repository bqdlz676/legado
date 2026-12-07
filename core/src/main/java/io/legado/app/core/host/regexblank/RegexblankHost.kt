package io.legado.app.core.host.regexblank

import java.util.regex.PatternSyntaxException

/**
 * 调试空态装配宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 判定口径：
 * - 规则串为空白：装配 RuleEmpty 文案与补规则建议，进 Empty 态。
 * - 样本为空白：装配 SampleEmpty 文案与补样本建议，进 Empty 态。
 * - 规则可编译性校验失败：捕获 [PatternSyntaxException]，装配 SyntaxError
 *   文案与修语法建议，进 Failed 态。
 * - 三者皆不沾：放行进 Ready 态，文案键留空，不兜底成空态提示。
 */
class RegexblankHost {

    private val recorder = RegexblankStatsRecorder()

    private var initialized = false
    private var last = BlankState("", "", "", false, 0L)

    /** 投递一个空态事件，返回装配结果。 */
    fun accept(event: BlankEvent): BlankState = when (event) {
        is BlankEvent.Report -> report(event.rule, event.sample, event.nowMs)
        is BlankEvent.ReportCause -> onCause(event.cause, event.nowMs)
        BlankEvent.Reset -> onReset()
    }

    /** 用规则 [rule] 与样本 [sample] 判定空态场景并装配文案。 */
    fun report(rule: String, sample: String, nowMs: Long): BlankState {
        recorder.recordEvent()
        if (rule.isBlank()) {
            recorder.recordRuleEmpty()
            return assemble(BlankCause.RuleEmpty, nowMs)
        }
        if (sample.isBlank()) {
            recorder.recordSampleEmpty()
            return assemble(BlankCause.SampleEmpty, nowMs)
        }
        try {
            Regex(rule)
        } catch (e: PatternSyntaxException) {
            recorder.recordSyntaxError()
            return assemble(BlankCause.SyntaxError, nowMs)
        }
        recorder.recordReady()
        initialized = true
        last = BlankState("", "", "", false, nowMs)
        return last
    }

    /** 直接上报一个已知场景，装配对应文案与建议。 */
    fun reportCause(cause: BlankCause, nowMs: Long): BlankState {
        recorder.recordEvent()
        return onCause(cause, nowMs)
    }

    private fun onCause(cause: BlankCause, nowMs: Long): BlankState {
        when (cause) {
            BlankCause.RuleEmpty -> recorder.recordRuleEmpty()
            BlankCause.SampleEmpty -> recorder.recordSampleEmpty()
            BlankCause.SyntaxError -> recorder.recordSyntaxError()
        }
        return assemble(cause, nowMs)
    }

    private fun assemble(cause: BlankCause, nowMs: Long): BlankState {
        initialized = true
        val code: String
        val copyKey: String
        val fixKey: String
        val retryable: Boolean
        when (cause) {
            BlankCause.RuleEmpty -> {
                code = "rule_empty"
                copyKey = "regex.blank.rule_empty"
                fixKey = "regex.blank.fix.rule"
                retryable = false
            }
            BlankCause.SampleEmpty -> {
                code = "sample_empty"
                copyKey = "regex.blank.sample_empty"
                fixKey = "regex.blank.fix.sample"
                retryable = false
            }
            BlankCause.SyntaxError -> {
                code = "syntax_error"
                copyKey = "regex.blank.syntax_error"
                fixKey = "regex.blank.fix.syntax"
                retryable = true
            }
        }
        last = BlankState(code, copyKey, fixKey, retryable, nowMs)
        return last
    }

    /** 当前装配只读结果。 */
    fun state(): BlankState = last

    /** 当前宿主显式状态。 */
    fun stage(): BlankStage = when {
        !initialized -> BlankStage.Empty
        last.causeCode == "syntax_error" -> BlankStage.Failed
        last.causeCode.isEmpty() -> BlankStage.Ready
        else -> BlankStage.Empty
    }

    /** 当前累计统计只读快照。 */
    fun stats(): RegexblankStats = recorder.snapshot()

    private fun onReset(): BlankState {
        initialized = false
        last = BlankState("", "", "", false, 0L)
        return last
    }
}
