package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.readingsprint.ReadingSprintEvent
import io.legado.app.core.host.readingsprint.ReadingSprintHost
import io.legado.app.core.host.readingsprint.ReadingSprintMark
import io.legado.app.core.host.readingsprint.ReadingSprintResult
import io.legado.app.core.host.readingsprint.ReadingSprintStage
import io.legado.app.core.host.readingsprint.ReadingSprintStats
import io.legado.app.core.host.readingsprint.SprintGoal
import io.legado.app.core.host.readingsprint.SprintState

/**
 * 阅读冲刺计时 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把开始目标 / 计时增量 / 跳过休息 / 停止 / 复位翻译成 core [ReadingSprintHost] 回执事件；
 * 轮次、阶段切换与休息计时收口在 core，本桥只回读最近回执与累计统计。
 *
 * 口径：Host 以 accept 返回回执而非存储 lastMark；桥自留最后一份回执供面板回读。
 */
class ReadingSprintBridge(
    private val host: ReadingSprintHost = ReadingSprintHost(),
) {

    private var lastResult: ReadingSprintResult? = null

    private fun accept(event: ReadingSprintEvent): ReadingSprintResult {
        val result = host.accept(event)
        lastResult = result
        return result
    }

    /** 开始一轮冲刺；目标轮次 / 时长由 core 钳制，重复开始被拒。 */
    fun start(goal: SprintGoal): ReadingSprintResult = accept(ReadingSprintEvent.Start(goal))

    /** 推进阶段计时；非正增量被拒，空闲 / 完成态被忽略。 */
    fun tick(deltaMs: Long): ReadingSprintResult = accept(ReadingSprintEvent.Tick(deltaMs))

    /** 跳过当前休息；仅在休息阶段生效。 */
    fun skipBreak(): ReadingSprintResult = accept(ReadingSprintEvent.SkipBreak)

    /** 停止当前冲刺。 */
    fun stop(): ReadingSprintResult = accept(ReadingSprintEvent.Stop)

    /** 清空目标与计时。 */
    fun reset(): ReadingSprintResult = accept(ReadingSprintEvent.Reset)

    /** 当前冲刺快照只读视图。 */
    fun state(): SprintState = host.state()

    /** 宿主显式状态枚举。 */
    fun stage(): ReadingSprintStage = host.stage()

    /** 最近一次回执标记；尚无回执为 null。 */
    fun lastMark(): ReadingSprintMark? = lastResult?.mark

    /** 最近一次回执原因码；无回执或无原因为 null。 */
    fun reason(): String? = lastResult?.reason

    /** 累计统计只读快照。 */
    fun stats(): ReadingSprintStats = host.stats()
}
