package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.readinggoal.GoalState
import io.legado.app.core.host.readinggoal.GoalTarget
import io.legado.app.core.host.readinggoal.ReadingGoalEvent
import io.legado.app.core.host.readinggoal.ReadingGoalHost
import io.legado.app.core.host.readinggoal.ReadingGoalMark
import io.legado.app.core.host.readinggoal.ReadingGoalResult
import io.legado.app.core.host.readinggoal.ReadingGoalStage
import io.legado.app.core.host.readinggoal.ReadingGoalStats

/**
 * 阅读目标 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把目标配置 / 累计分钟 / 读完一本 / 跨日推进翻译成 core [ReadingGoalHost] 事件；
 * 日分钟 [1, 600]、月本数 [0, 100] 钳制、负数分钟驳回、连续达标口径收口在 core。
 */
class ReadingGoalBridge(
    private val host: ReadingGoalHost = ReadingGoalHost(),
) {

    private var lastResult: ReadingGoalResult = host.state().let {
        ReadingGoalResult(it, ReadingGoalMark.OK, null)
    }

    private fun accept(event: ReadingGoalEvent): ReadingGoalResult {
        lastResult = host.accept(event)
        return lastResult
    }

    /** 设定 / 修改阅读目标；越界字段由 Host 钳制。 */
    fun setTarget(minutesPerDay: Int, booksPerMonth: Int): ReadingGoalResult =
        accept(ReadingGoalEvent.SetTarget(GoalTarget(minutesPerDay = minutesPerDay, booksPerMonth = booksPerMonth)))

    /** 累计当日阅读分钟数；负数按非法输入处理，不进快照。 */
    fun addMinutes(minutes: Int): ReadingGoalResult = accept(ReadingGoalEvent.AddMinutes(minutes))

    /** 读完一本书：本月已读完 +1。 */
    fun bookFinished(): ReadingGoalResult = accept(ReadingGoalEvent.BookFinished)

    /** 跨日推进：清零当日进度，按昨日是否达标更新连续天数。 */
    fun newDay(): ReadingGoalResult = accept(ReadingGoalEvent.NewDay)

    /** 复位：回到未设定目标的初始态；累计统计不清零。 */
    fun reset(): ReadingGoalResult = accept(ReadingGoalEvent.Reset)

    /** 当前目标只读快照。 */
    fun state(): GoalState = host.state()

    /** 宿主显式状态枚举。 */
    fun stage(): ReadingGoalStage = host.stage()

    /** 最近一次处置标记。 */
    fun lastMark(): ReadingGoalMark = lastResult.mark

    /** 累计统计只读快照。 */
    fun stats(): ReadingGoalStats = host.stats()
}
