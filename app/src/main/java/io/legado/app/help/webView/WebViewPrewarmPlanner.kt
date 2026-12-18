package io.legado.app.help.webView

import io.legado.app.core.port.ScheduledHandle
import io.legado.app.core.port.SchedulerPort

/**
 * WebView 冷启预热编排器（纯 JVM 件，不引用任何 Android 类型）。
 *
 * 为什么独立成件：预热要先「登记一个 2s 后的延时任务」，到点再补池；任务体真建 WebView
 * 属 Android 副作用，若直接写进池对象，纯 JVM 单测无法推进时间。本件只收口「排轮 / 到点
 * 补缺 / 上限约束 / 幂等」四项判定，建实例与入池经 [createOne] 回调交给池侧，测试用假
 * 调度器手动到点即可核对契约。
 *
 * @param cap 闲置池硬上限；任何一轮预热都不得把闲置实例推过这个数。
 * @param scheduler 延时任务端口；生产接协程作用域，测试接 FakeSchedulerPort 手动触发。
 * @param idleCount 回读当前闲置池实例数；到点补缺每次创建后重算，避免并发借出把口径带偏。
 * @param createOne 创建一个实例并压入闲置池；本件不碰 WebView 构造。
 */
internal class WebViewPrewarmPlanner(
    private val cap: Int,
    private val scheduler: SchedulerPort,
    private val idleCount: () -> Int,
    private val createOne: () -> Unit,
) {
    /** 本轮冷启是否已排过预热；排过即幂等，重复触发不再登记第二轮。 */
    private var scheduled = false

    /** 已登记任务句柄；复位时撤掉未到点任务，避免测试 / 池重建后悬空回调。 */
    private var handle: ScheduledHandle? = null

    /**
     * 排一轮后台预热：延迟 [delayMillis] 后把闲置池补到 [target]。
     *
     * @param target 目标闲置数；超出 [cap] 的部分截断到上限，负数归零。
     * 幂等：同一实例内重复调用只保留第一轮，不叠加延时任务。
     */
    @Synchronized
    fun schedule(target: Int, delayMillis: Long) {
        if (scheduled) return
        scheduled = true
        val safeTarget = target.coerceIn(0, cap)
        handle = scheduler.postDelayed({ fire(safeTarget) }, delayMillis)
    }

    /** 到点补缺：按当前闲置数逐个补到目标；遇硬上限即停，不超池。 */
    @Synchronized
    private fun fire(target: Int) {
        while (idleCount() < target && idleCount() < cap) {
            createOne()
        }
    }

    /** 复位排轮标记并撤掉未到点任务；供测试隔离与池重建后重新排轮使用。 */
    @Synchronized
    fun reset() {
        handle?.let(scheduler::cancel)
        handle = null
        scheduled = false
    }
}
