package io.legado.app.ui2.reading.state

import io.legado.app.core.host.readingtimer.ReadingTimerHost
import io.legado.app.core.host.readingtimer.ReadingTimerStats
import io.legado.app.core.host.readingtimer.TimerEvent
import io.legado.app.core.host.readingtimer.TimerMark
import io.legado.app.core.host.readingtimer.TimerStage
import io.legado.app.core.host.readingtimer.TimerState
import io.legado.app.core.port.ClockPort

/**
 * 阅读计时 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher 依赖）。
 *
 * 职责：把阅读页前台 / 后台 / 心跳 / 收口调用面翻译成 core [ReadingTimerHost] 事件；
 * 前台累计、后台暂停、自然周归组、4 小时封顶、30 秒以下片段丢弃、四态迁移规则全部收口在
 * core，本桥不重复实现第二份。时钟经 [ClockPort] 注入——生产走平台系统时钟，测试可注入
 * 固定 / 可进退时钟；Host 自身不读系统时钟，时刻由事件携带。
 *
 * 持有方式：桥实例由阅读壳按会话持有；Host 为桥内部私有字段，构造缝可在测试替换。事件
 * 单向流进 [host.dispatch]，快照经只读访问器回读，壳层不直接改 Host 内部表。
 */
class ReadingTimerBridge(
    private val clock: ClockPort,
    private val host: ReadingTimerHost = ReadingTimerHost(),
) {

    /** 进入阅读前台：开启一段开口计时；负时间戳由 Host 判 Failed。 */
    fun enterForeground(): TimerState =
        host.dispatch(TimerEvent.Foreground(clock.nowMillis()))

    /** 退到后台：结算当前开口段；后台态重复 Background 被 Host 驳回。 */
    fun leaveBackground(): TimerState =
        host.dispatch(TimerEvent.Background(clock.nowMillis()))

    /** 心跳上报：幂等回报已累计值，不改开口段与账目。 */
    fun heartbeat(): Long = host.tick(clock.nowMillis())

    /** 强制收口当前开口段（不关闭前台），按最近一次事件时间结算。 */
    fun flush(): TimerState = host.dispatch(TimerEvent.Flush)

    /** 当前计时只读快照。 */
    fun snapshot(): TimerState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): TimerStage = host.stage

    /** 最近一次事件处置标记。 */
    fun lastMark(): TimerMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): ReadingTimerStats = host.stats

    /** 各自然周入账时长（毫秒）只读视图。 */
    fun weekly(): Map<String, Long> = host.weekly
}
