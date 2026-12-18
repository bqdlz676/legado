package io.legado.app.core.scheduler

import io.legado.app.core.scheduler.BgState.PAUSED
import io.legado.app.core.scheduler.BgState.RUNNING
import io.legado.app.core.scheduler.ForegroundPhase.LAUNCH_FIRST_FRAME
import io.legado.app.core.scheduler.ForegroundPhase.PAGE_TURN
import io.legado.app.core.scheduler.ForegroundPhase.READ_STEADY
import io.legado.app.core.scheduler.ForegroundPhase.THREE_D_INVISIBLE
import io.legado.app.core.scheduler.ForegroundPhase.THREE_D_VISIBLE
import io.legado.app.core.scheduler.ForegroundPhase.TRANSITION
import io.legado.app.core.scheduler.NetworkState.CELLULAR
import io.legado.app.core.scheduler.NetworkState.NONE
import io.legado.app.core.scheduler.NetworkState.WIFI
import io.legado.app.core.scheduler.SchedReason.HIDDEN_STOP_DRAW
import io.legado.app.core.scheduler.SchedReason.KILL_SWITCH
import io.legado.app.core.scheduler.SchedReason.MISSING_INPUT
import io.legado.app.core.scheduler.SchedReason.NETWORK_NOT_WIFI
import io.legado.app.core.scheduler.SchedReason.NOT_CHARGING
import io.legado.app.core.scheduler.SchedReason.NOT_IDLE
import io.legado.app.core.scheduler.SchedReason.PHASE_YIELD
import io.legado.app.core.scheduler.SchedReason.READY
import io.legado.app.core.scheduler.SchedReason.SERIAL_BUSY
import io.legado.app.core.scheduler.SchedReason.VISIBLE
import io.legado.app.core.scheduler.TaskKind.BG_PRELOAD
import io.legado.app.core.scheduler.TaskKind.BG_UNZIP
import io.legado.app.core.scheduler.TaskKind.READER_FIRST_FRAME
import io.legado.app.core.scheduler.TaskKind.VISIBLE_3D
import io.legado.app.core.scheduler.Verdict.ALLOW
import io.legado.app.core.scheduler.Verdict.PAUSE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SchedKernel] + [SchedPolicy] + [SchedTask] 纯 JVM 单测（只用 org.junit）。
 *
 * 断言回源 §6.0 PERF-SCHED-01：阅读首帧 > 当前可见 3D > 后台预下载；不可见停绘；
 * 后台仅 WiFi/充电/空闲；翻页/转场暂停；下载解压串行化；异常 kill switch 保前台。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class SchedKernelTest {

    /** 造快照：默认阅读稳态 + WiFi + 充电 + 空闲（后台可放行的满配环境）。 */
    private fun ctx(
        phase: ForegroundPhase? = READ_STEADY,
        network: NetworkState? = WIFI,
        charging: Boolean? = true,
        idle: Boolean? = true,
    ) = SchedContext(phase, network, charging, idle)

    @Test
    fun `启动首帧期间后台不跑`() {
        // 红点：首帧阶段后台被放行，启动期抢资源拖慢首帧。
        val kernel = SchedKernel()
        kernel.submit("bg", BG_PRELOAD)
        kernel.submit("frame", READER_FIRST_FRAME)
        val result = kernel.evaluate(ctx(phase = LAUNCH_FIRST_FRAME))

        assertEquals(PAUSE, result.decisionFor("bg")!!.verdict)
        assertEquals(PHASE_YIELD, result.decisionFor("bg")!!.reason)
        assertEquals(ALLOW, result.decisionFor("frame")!!.verdict)
        assertTrue(kernel.task("bg")!!.state != RUNNING)
    }

    @Test
    fun `翻页暂停后台下载与解压`() {
        // 红点：翻页期后台仍在跑，翻页帧预算被挤占。
        val kernel = SchedKernel()
        kernel.submit("dl", BG_PRELOAD)
        kernel.submit("uz", BG_UNZIP)
        val result = kernel.evaluate(ctx(phase = PAGE_TURN))

        assertEquals(PHASE_YIELD, result.decisionFor("dl")!!.reason)
        assertEquals(PHASE_YIELD, result.decisionFor("uz")!!.reason)
        assertTrue(kernel.task("dl")!!.state != RUNNING)
        assertTrue(kernel.task("uz")!!.state != RUNNING)
    }

    @Test
    fun `转场暂停后台下载与解压`() {
        // 红点：转场期后台重活未让路，转场动画掉帧。
        val kernel = SchedKernel()
        kernel.submit("dl", BG_PRELOAD)
        kernel.submit("uz", BG_UNZIP)
        val result = kernel.evaluate(ctx(phase = TRANSITION))

        assertEquals(PHASE_YIELD, result.decisionFor("dl")!!.reason)
        assertEquals(PHASE_YIELD, result.decisionFor("uz")!!.reason)
    }

    @Test
    fun `WiFi充电空闲齐备才放行后台预下载`() {
        // 红点：任一条件缺失仍放行，后台在蜂窝/掉电/繁忙时抢资源。
        val kernel = SchedKernel()
        kernel.submit("dl", BG_PRELOAD)
        val result = kernel.evaluate(ctx())

        assertEquals(ALLOW, result.decisionFor("dl")!!.verdict)
        assertEquals(READY, result.decisionFor("dl")!!.reason)
        assertEquals(RUNNING, kernel.task("dl")!!.state)
    }

    @Test
    fun `蜂窝网络拦截后台`() {
        // 红点：蜂窝下自动跑后台下载，消耗用户流量。
        val kernel = SchedKernel()
        kernel.submit("dl", BG_PRELOAD)
        val result = kernel.evaluate(ctx(network = CELLULAR))

        assertEquals(PAUSE, result.decisionFor("dl")!!.verdict)
        assertEquals(NETWORK_NOT_WIFI, result.decisionFor("dl")!!.reason)
    }

    @Test
    fun `断网拦截后台`() {
        // 红点：断网仍判可下载，空转重试占线程。
        val kernel = SchedKernel()
        kernel.submit("dl", BG_PRELOAD)
        val result = kernel.evaluate(ctx(network = NONE))

        assertEquals(NETWORK_NOT_WIFI, result.decisionFor("dl")!!.reason)
    }

    @Test
    fun `未充电拦截后台重活`() {
        // 红点：未插电仍跑解压/下载，电池期被后台耗电。
        val kernel = SchedKernel()
        kernel.submit("uz", BG_UNZIP)
        val result = kernel.evaluate(ctx(charging = false))

        assertEquals(PAUSE, result.decisionFor("uz")!!.verdict)
        assertEquals(NOT_CHARGING, result.decisionFor("uz")!!.reason)
    }

    @Test
    fun `非空闲拦截后台重活`() {
        // 红点：用户操作繁忙时后台仍跑，前台交互卡顿。
        val kernel = SchedKernel()
        kernel.submit("dl", BG_PRELOAD)
        val result = kernel.evaluate(ctx(idle = false))

        assertEquals(PAUSE, result.decisionFor("dl")!!.verdict)
        assertEquals(NOT_IDLE, result.decisionFor("dl")!!.reason)
    }

    @Test
    fun `可见3D优先于后台`() {
        // 红点：3D 可见优先级低于后台，沙盘帧预算被后台挤占。
        val kernel = SchedKernel()
        kernel.submit("map", VISIBLE_3D)
        kernel.submit("dl", BG_PRELOAD)
        val result = kernel.evaluate(ctx(phase = THREE_D_VISIBLE))

        assertEquals(ALLOW, result.decisionFor("map")!!.verdict)
        assertEquals(VISIBLE, result.decisionFor("map")!!.reason)
        assertTrue(result.decisionFor("map")!!.preempts.contains(BG_PRELOAD))
        assertTrue(VISIBLE_3D.priority > BG_PRELOAD.priority)
        assertEquals(RUNNING, kernel.task("map")!!.state)
    }

    @Test
    fun `不可见3D停绘`() {
        // 红点：3D 不可见仍继续绘，白占渲染预算。
        val kernel = SchedKernel()
        kernel.submit("map", VISIBLE_3D)
        val result = kernel.evaluate(ctx(phase = THREE_D_INVISIBLE))

        assertEquals(PAUSE, result.decisionFor("map")!!.verdict)
        assertEquals(HIDDEN_STOP_DRAW, result.decisionFor("map")!!.reason)
        assertFalse(kernel.task("map")!!.state == RUNNING)
    }

    @Test
    fun `后台被抢占让路后回稳态恢复`() {
        // 红点：翻页暂停后回稳态不恢复，后台任务永久饿死；或让路时未真停。
        val kernel = SchedKernel()
        kernel.submit("dl", BG_PRELOAD)

        kernel.evaluate(ctx())
        assertEquals(RUNNING, kernel.task("dl")!!.state)

        kernel.evaluate(ctx(phase = PAGE_TURN))
        assertEquals(PAUSED, kernel.task("dl")!!.state)

        kernel.evaluate(ctx())
        assertEquals(RUNNING, kernel.task("dl")!!.state)
    }

    @Test
    fun `后台下载解压串行化同时最多一个在跑`() {
        // 红点：两类后台重活并发，IO/解压压满槽位，违反串行化口径。
        val kernel = SchedKernel()
        kernel.submit("dl", BG_PRELOAD)
        kernel.submit("uz", BG_UNZIP)
        val result = kernel.evaluate(ctx())

        val running = kernel.snapshot().filter { it.state == RUNNING }
        assertEquals(1, running.size)
        assertEquals(SERIAL_BUSY, result.decisionFor("uz")!!.reason)
        assertEquals(PAUSED, kernel.task("uz")!!.state)
    }

    @Test
    fun `输入缺失回落保守口径不崩`() {
        // 红点：网络档未知时抛异常或放行，缺输入场景崩溃/抢资源。
        val kernel = SchedKernel()
        kernel.submit("dl", BG_PRELOAD)
        val result = kernel.evaluate(ctx(network = null))

        assertEquals(PAUSE, result.decisionFor("dl")!!.verdict)
        assertEquals(MISSING_INPUT, result.decisionFor("dl")!!.reason)
    }

    @Test
    fun `kill switch触发后后台全暂停保前台`() {
        // 红点：异常后后台仍放行，kill switch 未保住前台。
        val kernel = SchedKernel()
        kernel.submit("dl", BG_PRELOAD)
        kernel.submit("frame", READER_FIRST_FRAME)
        kernel.triggerKillSwitch()

        val result = kernel.evaluate(ctx())
        assertTrue(result.killSwitchEngaged)
        assertEquals(KILL_SWITCH, result.decisionFor("dl")!!.reason)
        assertEquals(PAUSED, kernel.task("dl")!!.state)
        assertEquals(ALLOW, result.decisionFor("frame")!!.verdict)
    }

    @Test
    fun `状态机暂停保留进度恢复不丢`() {
        // 红点：暂停清掉进度，恢复后从头重跑；终态仍可迁移。
        val task = SchedTask("t", BG_PRELOAD)
        assertTrue(task.start())
        task.updateProgress(40)
        assertEquals(40, task.progress)

        assertTrue(task.pause())
        assertEquals(PAUSED, task.state)
        assertEquals(40, task.progress)

        assertTrue(task.resume())
        assertEquals(RUNNING, task.state)
        assertEquals(40, task.progress)

        assertTrue(task.complete())
        assertTrue(task.terminal)
        assertFalse(task.resume())
        assertFalse(task.pause())
    }

    @Test
    fun `优先级链首帧高于可见3D高于后台`() {
        // 红点：优先级排序颠倒，调度让出资源顺序与规格链不符。
        assertTrue(READER_FIRST_FRAME.priority > VISIBLE_3D.priority)
        assertTrue(VISIBLE_3D.priority > BG_PRELOAD.priority)
        assertTrue(BG_PRELOAD.priority > BG_UNZIP.priority)
    }
}
