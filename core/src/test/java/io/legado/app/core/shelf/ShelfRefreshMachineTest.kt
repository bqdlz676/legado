package io.legado.app.core.shelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架刷新指示器状态机单测：锁定下拉未达 / 达阈值、刷新中幂等、最短展示满额收起与未满延后、
 * 失败保留、负距离 / 阈值非正 / 时刻倒退 / 非法迁移拒收、夹取、连续两轮、成功后再失败、
 * 大样本抽样、确定序回放。纯 JVM，无 android / ui 依赖。
 */
class ShelfRefreshMachineTest {

    /** 默认配置：触发 120px、最短展示 400ms、上限 240px，与 [ShelfRefreshConfig.DEFAULT] 对齐。 */
    private val config: ShelfRefreshConfig = ShelfRefreshConfig.DEFAULT

    @Test
    fun `pull below threshold yields pulling and release returns idle`() {
        // 断言①：下拉 60px 未达 120px 阈值，进下拉中；松手回空闲。
        val pulling = ShelfRefreshMachine.pull(ShelfRefreshState.Idle, 60.0, 0L, config)
        assertTrue(pulling is ShelfRefreshState.Pulling)
        assertEquals(0.5, (pulling as ShelfRefreshState.Pulling).progress, 1e-9)
        val released = ShelfRefreshMachine.release(pulling)
        assertTrue(released is ShelfRefreshState.Idle)
    }

    @Test
    fun `pull at threshold enters refreshing`() {
        // 断言②：下拉距离达到触发阈值，直接进刷新中并携带开始时刻。
        val state = ShelfRefreshMachine.pull(ShelfRefreshState.Idle, 120.0, 100L, config)
        assertTrue(state is ShelfRefreshState.Refreshing)
        assertEquals(100L, (state as ShelfRefreshState.Refreshing).startedAtMs)
    }

    @Test
    fun `repeat trigger while refreshing is idempotent`() {
        // 断言③：刷新中重复触发，开始时刻不重启，状态原样保留。
        val first = ShelfRefreshMachine.trigger(ShelfRefreshState.Idle, 100L, config)
        val repeated = ShelfRefreshMachine.trigger(first, 250L, config)
        assertTrue(repeated is ShelfRefreshState.Refreshing)
        assertEquals(100L, (repeated as ShelfRefreshState.Refreshing).startedAtMs)
    }

    @Test
    fun `succeed after min display dismisses directly`() {
        // 断言④：展示时长已满最短展示 400ms，成功回流直接收起回空闲，不挂延后态。
        val refreshing = ShelfRefreshMachine.trigger(ShelfRefreshState.Idle, 0L, config)
        val state = ShelfRefreshMachine.succeed(refreshing, 400L, config)
        assertTrue(state is ShelfRefreshState.Idle)
    }

    @Test
    fun `succeed before min display defers and reports remaining`() {
        // 断言⑤：仅展示 100ms 未满 400ms，进完成态并回报剩余 300ms，禁静默收起。
        val refreshing = ShelfRefreshMachine.trigger(ShelfRefreshState.Idle, 0L, config)
        val state = ShelfRefreshMachine.succeed(refreshing, 100L, config)
        assertTrue(state is ShelfRefreshState.Completed)
        val completed = state as ShelfRefreshState.Completed
        assertEquals(300L, completed.remainingMs)
        assertEquals(0L, completed.startedAtMs)
    }

    @Test
    fun `fail enters failed state with error code`() {
        // 断言⑥：刷新中失败进错误态，错误码、细节与开始时刻一并保留。
        val refreshing = ShelfRefreshMachine.trigger(ShelfRefreshState.Idle, 120L, config)
        val state = ShelfRefreshMachine.fail(refreshing, "SOURCE_TIMEOUT", "书源超时")
        assertTrue(state is ShelfRefreshState.Failed)
        val failed = state as ShelfRefreshState.Failed
        assertEquals("SOURCE_TIMEOUT", failed.errorCode)
        assertEquals("书源超时", failed.detail)
        assertEquals(120L, failed.startedAtMs)
    }

    @Test
    fun `negative distance is rejected`() {
        // 断言⑦：下拉距离为负，显式拒收，不回退成零距离下拉。
        val state = ShelfRefreshMachine.pull(ShelfRefreshState.Idle, -1.0, 0L, config)
        assertTrue(state is ShelfRefreshState.Rejected)
        assertEquals(
            ShelfRefreshRejectReason.NEGATIVE_DISTANCE,
            (state as ShelfRefreshState.Rejected).reason,
        )
    }

    @Test
    fun `non positive threshold is rejected`() {
        // 断言⑧：触发距离为 0，配置不成立，建机即落阈值非正拒收。
        val badConfig = ShelfRefreshConfig(
            triggerDistancePx = 0.0,
            minDisplayMs = 400L,
            maxPullDistancePx = 240.0,
        )
        val state = ShelfRefreshMachine.initial(badConfig)
        assertTrue(state is ShelfRefreshState.Rejected)
        assertEquals(
            ShelfRefreshRejectReason.NON_POSITIVE_THRESHOLD,
            (state as ShelfRefreshState.Rejected).reason,
        )
    }

    @Test
    fun `clock regression on succeed is rejected`() {
        // 断言⑨：成功时刻早于开始时刻，时钟倒退显式拒收，不结算剩余。
        val refreshing = ShelfRefreshMachine.trigger(ShelfRefreshState.Idle, 1000L, config)
        val state = ShelfRefreshMachine.succeed(refreshing, 500L, config)
        assertTrue(state is ShelfRefreshState.Rejected)
        assertEquals(
            ShelfRefreshRejectReason.CLOCK_REGRESSION,
            (state as ShelfRefreshState.Rejected).reason,
        )
    }

    @Test
    fun `same input twice yields identical result`() {
        // 断言⑩：同一输入裁决两次，结果逐位一致（幂等，不依赖调用次序）。
        val first = ShelfRefreshMachine.pull(ShelfRefreshState.Idle, 90.0, 0L, config)
        val second = ShelfRefreshMachine.pull(ShelfRefreshState.Idle, 90.0, 0L, config)
        assertEquals(first, second)
    }

    @Test
    fun `oversize pull clamps to max pull and reports both distances`() {
        // 断言⑪：下拉 300px 超上限 240px，夹取到 240px 并同时回报请求距离，进度封顶 1。
        val state = ShelfRefreshMachine.pull(ShelfRefreshState.Idle, 300.0, 0L, config)
        assertTrue(state is ShelfRefreshState.Pulling)
        val pulling = state as ShelfRefreshState.Pulling
        assertEquals(300.0, pulling.requestedPx.toDouble(), 1e-9)
        assertEquals(240.0, pulling.clampedPx.toDouble(), 1e-9)
        assertEquals(1.0, pulling.progress.toDouble(), 1e-9)
    }

    @Test
    fun `two consecutive refresh rounds both complete`() {
        // 断言⑫：第一轮成功收起后触发第二轮，第二轮满展示再收起，两轮互不串计时。
        val roundOne = ShelfRefreshMachine.succeed(
            ShelfRefreshMachine.trigger(ShelfRefreshState.Idle, 0L, config),
            400L,
            config,
        )
        assertTrue(roundOne is ShelfRefreshState.Idle)
        val roundTwo = ShelfRefreshMachine.succeed(
            ShelfRefreshMachine.trigger(roundOne, 600L, config),
            1000L,
            config,
        )
        assertTrue(roundTwo is ShelfRefreshState.Idle)
    }

    @Test
    fun `release from pulling returns idle without armed refresh`() {
        // 断言⑬：下拉中松手，未达阈值不武装触发，回空闲态。
        val pulling = ShelfRefreshMachine.pull(ShelfRefreshState.Idle, 40.0, 0L, config)
        val released = ShelfRefreshMachine.release(pulling)
        assertTrue(released is ShelfRefreshState.Idle)
    }

    @Test
    fun `success in one round then failure in next keeps failed code`() {
        // 断言⑭：第一轮成功收起，第二轮失败进错误态并保留本轮错误码。
        val idle = ShelfRefreshMachine.succeed(
            ShelfRefreshMachine.trigger(ShelfRefreshState.Idle, 0L, config),
            400L,
            config,
        )
        val failed = ShelfRefreshMachine.fail(
            ShelfRefreshMachine.trigger(idle, 500L, config),
            "PARSE_ERROR",
            "正文解析失败",
        )
        assertTrue(failed is ShelfRefreshState.Failed)
        assertEquals("PARSE_ERROR", (failed as ShelfRefreshState.Failed).errorCode)
    }

    @Test
    fun `large sample pull distances clamp and stay deterministic`() {
        // 断言⑮：100 个抽样距离，夹取值在 [0, 240]、进度在 [0, 1]；两轮回放逐项一致。
        val distances = (0 until 100).map { it * 3.0 }
        fun replay(): List<ShelfRefreshState> =
            distances.map { ShelfRefreshMachine.pull(ShelfRefreshState.Idle, it, 0L, config) }
        val first = replay()
        val second = replay()
        assertEquals(first, second)
        first.forEach { state ->
            when (state) {
                is ShelfRefreshState.Pulling -> {
                    assertTrue(state.clampedPx in 0.0..config.maxPullDistancePx)
                    assertTrue(state.progress in 0.0..1.0)
                }
                is ShelfRefreshState.Refreshing -> Unit
                else -> error("抽样只应落下拉中或刷新中：$state")
            }
        }
    }

    @Test
    fun `replayed event sequence yields the same deterministic order`() {
        // 断言⑯：同一份事件序列回放两遍，状态序列逐项一致；结果不依赖 hash 序或遍历稳定性。
        val events = listOf(
            { s: ShelfRefreshState -> ShelfRefreshMachine.pull(s, 30.0, 0L, config) },
            { s: ShelfRefreshState -> ShelfRefreshMachine.pull(s, 90.0, 1L, config) },
            { s: ShelfRefreshState -> ShelfRefreshMachine.release(s) },
            { s: ShelfRefreshState -> ShelfRefreshMachine.trigger(s, 2L, config) },
            { s: ShelfRefreshState -> ShelfRefreshMachine.succeed(s, 402L, config) },
        )
        fun run(): List<ShelfRefreshState> {
            var state: ShelfRefreshState = ShelfRefreshState.Idle
            return events.map { state = it(state); state }
        }
        assertEquals(run(), run())
    }

    @Test
    fun `advance drives remaining down to zero then idle`() {
        // 断言⑰：完成态推进 200ms 仍剩 200ms；推进到 400ms 剩余归零，收回空闲。
        val completed = ShelfRefreshState.Completed(startedAtMs = 0L, remainingMs = 400L)
        val stillPending = ShelfRefreshMachine.advance(completed, 200L, config)
        assertTrue(stillPending is ShelfRefreshState.Completed)
        assertEquals(200L, (stillPending as ShelfRefreshState.Completed).remainingMs)
        val dismissed = ShelfRefreshMachine.advance(stillPending, 400L, config)
        assertTrue(dismissed is ShelfRefreshState.Idle)
    }

    @Test
    fun `blank error code is rejected`() {
        // 断言⑱：失败错误码空白，拒收，不造空白错误态。
        val refreshing = ShelfRefreshMachine.trigger(ShelfRefreshState.Idle, 0L, config)
        val state = ShelfRefreshMachine.fail(refreshing, "   ", null)
        assertTrue(state is ShelfRefreshState.Rejected)
        assertEquals(
            ShelfRefreshRejectReason.ILLEGAL_TRANSITION,
            (state as ShelfRefreshState.Rejected).reason,
        )
    }

    @Test
    fun `illegal transition from idle to succeed is rejected`() {
        // 断言⑲：空闲态上报成功属非法迁移，显式拒收，不静默吞成空态。
        val state = ShelfRefreshMachine.succeed(ShelfRefreshState.Idle, 0L, config)
        assertTrue(state is ShelfRefreshState.Rejected)
        assertEquals(
            ShelfRefreshRejectReason.ILLEGAL_TRANSITION,
            (state as ShelfRefreshState.Rejected).reason,
        )
    }

    @Test
    fun `failed state keeps error on later trigger`() {
        // 断言⑳：错误态保留，后续触发不自动重开刷新；重试编排归上层机器。
        val refreshing = ShelfRefreshMachine.trigger(ShelfRefreshState.Idle, 0L, config)
        val failed = ShelfRefreshMachine.fail(refreshing, "OFFLINE", "无网络")
        val kept = ShelfRefreshMachine.trigger(failed, 100L, config)
        assertTrue(kept is ShelfRefreshState.Failed)
        assertEquals("OFFLINE", (kept as ShelfRefreshState.Failed).errorCode)
    }
}
