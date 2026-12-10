package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.readingspeed.ReadingSpeedEvent
import io.legado.app.core.host.readingspeed.ReadingSpeedHost
import io.legado.app.core.host.readingspeed.ReadingSpeedMark
import io.legado.app.core.host.readingspeed.ReadingSpeedStage
import io.legado.app.core.host.readingspeed.ReadingSpeedStats
import io.legado.app.core.host.readingspeed.SpeedState

/**
 * 阅读速度 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把阅读样本 / 窗口调整 / 重算翻译成 core [ReadingSpeedHost] 事件；滑窗剔除、零字数丢弃、
 * 零跨度取 0、时间回退驳回、样本上限裁剪等规则收口在 core，本桥只回读速率快照与统计。
 *
 * 口径：时间戳由调用方经事件携带，Host 不取系统时钟；速率单位为字 / 分钟（CPM）。
 */
class ReadingSpeedBridge(
    private val host: ReadingSpeedHost = ReadingSpeedHost(),
) {

    /** 上报一条阅读样本；[atMs] 为样本时刻（epoch 毫秒），[chars] 为该段字数。 */
    fun sample(atMs: Long, chars: Int): SpeedState =
        host.dispatch(ReadingSpeedEvent.Sample(atMs = atMs, chars = chars))

    /** 调整滑动窗口长度（毫秒）；非正值被 core 拒绝。 */
    fun setWindow(ms: Long): SpeedState = host.dispatch(ReadingSpeedEvent.SetWindow(ms))

    /** 以给定时间戳为基准重算窗口并刷新速率，不新增样本。 */
    fun computeNow(atMs: Long): SpeedState = host.dispatch(ReadingSpeedEvent.ComputeNow(atMs))

    /** 清空样本与速率，窗口复位；累计统计不清零。 */
    fun reset(): SpeedState = host.dispatch(ReadingSpeedEvent.Reset)

    /** 当前速度快照只读视图。 */
    fun state(): SpeedState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): ReadingSpeedStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): ReadingSpeedMark = host.lastMark

    /** 失败 / 退化携带的原因；常规态为 null。 */
    fun reason(): String? = host.reason

    /** 累计统计只读快照。 */
    fun stats(): ReadingSpeedStats = host.stats
}
