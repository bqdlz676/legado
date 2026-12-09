package io.legado.app.ui2.reading.state

import io.legado.app.core.port.ClockPort
import io.legado.app.help.SystemClockPort

/**
 * 落文 · 阅读计时 app 面门面（纯 JVM，可单测）。
 *
 * 开口段累计 / 后台暂停 / 自然周入账 / 封顶 / 丢弃规则收口在 core [ReadingTimerHost]，
 * 经 [ReadingTimerBridge] 事件转发，本对象不重复实现第二份。持久化（阅读时长写回本地库、
 * 统计页周 / 日聚合）仍归 app 侧，core 不碰存储。
 *
 * 会话桥由阅读壳持有：[session] 起一个生产时钟桥；壳生命周期回调（进前台 / 退后台 /
 * 心跳 / 收口）转发到桥，快照经桥只读回读。
 */
object ReadingTimer {

    /** 生产时钟：平台系统时钟；测试经 [ReadingTimerBridge] 构造缝注入固定 / 可进退时钟。 */
    private val clock: ClockPort = SystemClockPort

    /** 起一个阅读会话桥（生产时钟）；壳层持有到会话结束。 */
    fun session(): ReadingTimerBridge = ReadingTimerBridge(clock)

    /**
     * 已入账毫秒 → 整分钟（向下取整）；负值按 0 兜底。
     * 展示格式化留壳层：core 记账口径只出毫秒累计，不做单位换算。
     */
    fun minutesOf(accumulatedMs: Long): Int =
        (accumulatedMs.coerceAtLeast(0L) / 60_000L).toInt()
}
