package io.legado.app.core.schedule

/**
 * 可注入时钟的节拍器（纯函数推进，零线程、零 sleep）。
 *
 * 为什么归 core：「到点没有」是时刻比较的纯规则，可在纯 JVM 下单测；本件不自己起线程、
 * 不读系统时钟、不挂 Handler/回调。当前时刻由调用方以参数 [now] 传入（生产侧接
 * `io.legado.app.core.port.ClockPort.nowMillis()`，测试侧固定毫秒值）。
 *
 * 与既有 [ScheduleEngine] 的分工：既有引擎走自然日轴排「今日 / 逾期阅读计划」；本件走
 * epoch 毫秒轴排「一次性 / 重复节拍事件」，两套规则互不调用。
 *
 * 〔无数据口径〕空待发表 → 双槽位空列表；不抛异常、不留空白态。
 */
object BeatScheduler {

    /**
     * 推进一轮节拍：返回本轮到点应触发的事件列表，以及推进后仍待触发的剩余列表。
     *
     * @param pending 当前待发表（不可变快照；本函数不改入参）。
     * @param now 本轮时刻（epoch 毫秒，调用方注入）。
     * @return [BeatOutcome.fired] 按到点时刻升序、同刻按 id 升序；[BeatOutcome.remaining]
     *   同序排列。重复节拍（[ScheduledBeat.repeatIntervalMs] > 0）触发后按原间隔重新排回剩余表；
     *   一次性节拍（间隔 0）触发后移出队列。
     */
    fun tick(pending: List<ScheduledBeat>, now: Long): BeatOutcome {
        if (pending.isEmpty()) return BeatOutcome(emptyList(), emptyList())

        val fired = mutableListOf<ScheduledBeat>()
        val remaining = mutableListOf<ScheduledBeat>()
        for (beat in pending) {
            if (beat.dueAt <= now) {
                fired += beat
                if (beat.repeatIntervalMs > 0L) {
                    remaining += beat.copy(dueAt = beat.dueAt + beat.repeatIntervalMs)
                }
            } else {
                remaining += beat
            }
        }

        val order = compareBy<ScheduledBeat>({ it.dueAt }, { it.id })
        fired.sortWith(order)
        remaining.sortWith(order)
        return BeatOutcome(fired = fired, remaining = remaining)
    }
}

/**
 * 一条节拍事件（不可变）。
 *
 * @param id 稳定标识；取消 / 去重按 id 关联，不用 payload 当键。
 * @param dueAt 到点时刻（epoch 毫秒，含等于：`dueAt <= now` 即触发）。
 * @param payload 透传负载（语义归调用方，core 不解析）。
 * @param repeatIntervalMs 重复间隔（毫秒）；0 = 一次性事件；负值按 0 处理（一次性）。
 */
data class ScheduledBeat(
    val id: String,
    val dueAt: Long,
    val payload: String,
    val repeatIntervalMs: Long = 0L,
)

/**
 * 一轮节拍结果（不可变）。
 *
 * @param fired 本轮到点触发的事件（已按到点时刻 + id 排序）。
 * @param remaining 推进后仍待触发的事件（含已重排的重复节拍）。
 */
data class BeatOutcome(
    val fired: List<ScheduledBeat>,
    val remaining: List<ScheduledBeat>,
)
