package io.legado.app.core.host.regextest

import java.util.regex.PatternSyntaxException

/**
 * 规则试跑宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 试跑口径：
 * - 规则串或样本为空：直接进 Empty 态，命中数归零、区间归零，不兜底成通配。
 * - 规则串编译失败（语法错误）：捕获 [PatternSyntaxException] 转 Failed 态，
 *   不把异常抛到视觉层。
 * - 编译成功后用 [Regex.findAll] 取非重叠命中；首命中区间由匹配区间换算为
 *   半开区间；整段匹配用 [Regex.matches] 判定。
 * - 零命中进 Empty 态；普通命中 Ready；整段匹配 Degraded（提示规则过宽）。
 */
class RegextestHost {

    private val recorder = RegextestStatsRecorder()

    private var initialized = false
    private var last = TestResult(
        pattern = "",
        sample = "",
        hitCount = 0,
        firstSpan = TestSpan(0, 0),
        wholeMatch = false,
        mark = TestMark.EMPTY,
        nowMs = 0L,
    )

    /** 投递一个试跑事件，返回试跑结果。 */
    fun accept(event: TestEvent): TestResult = when (event) {
        is TestEvent.Run -> run(event.pattern, event.sample, event.nowMs)
        TestEvent.Reset -> onReset()
    }

    /** 把规则串 [pattern] 跑到样本 [sample] 上，返回命中数、首命中区间与整段标记。 */
    fun run(pattern: String, sample: String, nowMs: Long): TestResult {
        recorder.recordRun()
        if (sample.isEmpty() || pattern.isEmpty()) {
            recorder.recordEmpty()
            initialized = true
            last = TestResult(pattern, sample, 0, TestSpan(0, 0), false, TestMark.EMPTY, nowMs)
            return last
        }
        val regex = try {
            Regex(pattern)
        } catch (e: PatternSyntaxException) {
            recorder.recordFailed()
            initialized = true
            last = TestResult(pattern, sample, 0, TestSpan(0, 0), false, TestMark.FAILED, nowMs)
            return last
        }
        val matches = regex.findAll(sample).toList()
        if (matches.isEmpty()) {
            recorder.recordNoHit()
            initialized = true
            last = TestResult(pattern, sample, 0, TestSpan(0, 0), false, TestMark.NO_HIT, nowMs)
            return last
        }
        val first = matches.first()
        val span = TestSpan(first.range.first, first.range.last + 1)
        val whole = regex.matches(sample)
        val mark = if (whole) TestMark.WHOLE else TestMark.OK
        recorder.recordHit()
        if (whole) recorder.recordWhole()
        initialized = true
        last = TestResult(pattern, sample, matches.size, span, whole, mark, nowMs)
        return last
    }

    /** 当前试跑只读结果。 */
    fun state(): TestResult = last

    /** 当前宿主显式状态。 */
    fun stage(): TestStage = when {
        !initialized -> TestStage.Empty
        last.mark == TestMark.FAILED -> TestStage.Failed
        last.mark == TestMark.EMPTY || last.mark == TestMark.NO_HIT -> TestStage.Empty
        last.mark == TestMark.WHOLE -> TestStage.Degraded
        else -> TestStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): RegextestStats = recorder.snapshot()

    private fun onReset(): TestResult {
        initialized = false
        last = TestResult("", "", 0, TestSpan(0, 0), false, TestMark.EMPTY, 0L)
        return last
    }
}
