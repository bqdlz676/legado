package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.readingtimer.ReadingTimerHost
import io.legado.app.core.host.readingtimer.ReadingTimerStats
import io.legado.app.core.host.readingtimer.SEGMENT_MIN_MS
import io.legado.app.core.host.readingtimer.SESSION_CAP_MS
import io.legado.app.core.host.readingtimer.TimerEvent
import io.legado.app.core.host.readingtimer.TimerMark
import io.legado.app.core.host.readingtimer.TimerStage
import io.legado.app.core.host.readingtimer.TimerState
import io.legado.app.core.port.ClockPort

/**
 * 阅读计时 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher 依赖）。
 *
 * 职责：把阅读页前台 / 后台 / 心跳 / 收口调用面翻译成 core [ReadingTimerHost] 事件；
 * 四态迁移、自然周归组、事件统计收口在 core，本桥不重复实现第二套状态机。
 *
 * 口径适配（桥层裁决，不改 core、不改 app 既有断言）：
 * - core 记账口径：单段 < [SEGMENT_MIN_MS]（30s）丢弃、单段 > [SESSION_CAP_MS]（4h）封顶、
 *   按自然周拆分入账；app 既有口径：非负间隔全量入账、无短段丢弃、无 4h 封顶。
 * - 桥层把两个阈值做成构造缝：[minSegmentMs] 默认 0L（app 现值：短段 0s 丢弃 = 不丢弃），
 *   [capMs] 默认 [Long.MAX_VALUE]（app 现值：无 4h 封顶）。app 面累计 [accumulatedMs] 按
 *   app 阈值在桥层入账；core 账本 [hostAccumulatedMs] / [weekly] 仍按 core 口径收口，
 *   供观测与对照，两套账互不覆盖。
 * - 时钟经 [ClockPort] 注入：生产走平台系统时钟，测试可注入固定 / 可进退时钟；Host 自身
 *   不读系统时钟，时刻由事件携带。
 *
 * 持有方式：桥实例由阅读壳按会话持有；Host 为桥内部私有字段，构造缝可在测试替换。
 */
class ReadingTimerBridge(
    private val clock: ClockPort,
    private val minSegmentMs: Long = 0L,
    private val capMs: Long = Long.MAX_VALUE,
    private val host: ReadingTimerHost = ReadingTimerHost(),
) {

    /** app 面累计入账毫秒（非负、全量入账；阈值取构造缝 app 现值）。 */
    private var appAccumulatedMs: Long = 0L

    /** 当前开口段起点；null 表示后台 / 未开始。 */
    private var openStartMs: Long? = null

    /** 进入阅读前台：开启一段开口计时；负时间戳由 Host 判 Failed。 */
    fun enterForeground(): TimerState {
        val now = clock.nowMillis()
        openStartMs = now
        return host.dispatch(TimerEvent.Foreground(now))
    }

    /**
     * 退到后台：结算当前开口段。app 面先按 app 阈值夹取入账（非负、不超 [capMs]、
     * 不短于 [minSegmentMs]）；core 事件照常转发，core 账本按 core 口径独立收口。
     */
    fun leaveBackground(): TimerState {
        val now = clock.nowMillis()
        val start = openStartMs
        if (start != null) {
            val raw = now - start
            val accepted = raw.coerceIn(0L, capMs)
            if (accepted >= minSegmentMs) {
                appAccumulatedMs += accepted
            }
        }
        openStartMs = null
        return host.dispatch(TimerEvent.Background(now))
    }

    /** 心跳上报：幂等回报 core 已累计值，不改开口段与账目。 */
    fun heartbeat(): Long = host.tick(clock.nowMillis())

    /** 强制收口当前开口段（不关闭前台），按最近一次事件时间结算。 */
    fun flush(): TimerState = host.dispatch(TimerEvent.Flush)

    /** app 面累计入账毫秒（非负；阈值取构造缝）。 */
    fun accumulatedMs(): Long = appAccumulatedMs.coerceAtLeast(0L)

    /** core 账本累计毫秒（core 口径：30s 丢弃 / 4h 封顶后的值），供观测对照。 */
    fun hostAccumulatedMs(): Long = host.state.accumulatedMs

    /** 当前计时只读快照（core 口径）。 */
    fun snapshot(): TimerState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): TimerStage = host.stage

    /** 最近一次事件处置标记。 */
    fun lastMark(): TimerMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): ReadingTimerStats = host.stats

    /** 各自然周入账时长（毫秒，core 口径）只读视图。 */
    fun weekly(): Map<String, Long> = host.weekly
}
