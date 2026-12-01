package io.legado.app.core.port

/**
 * 调度触发端口（副作用端口，实现可换）。
 *
 * 为什么需要它：延时重试、节流、会话超时等编排需要「过一会儿再跑一段逻辑」；功能逻辑
 * 一旦直调 `Handler` / `postDelayed`，纯 JVM 测试无法推进时间，用例会真实等待。本端口
 * 把「登记一个延时任务并可取消」抽象出去：生产实现接平台主线程调度，测试实现把任务挂
 * 在内存队列里，由测试手动触发。
 *
 * 谁消费它：core 内需要延时 / 重试 / 超时收口的编排器官；消费方拿到 [ScheduledHandle]
 * 后可在取消窗口内撤掉任务。
 *
 * 边界：只做单次延时任务，不做周期循环、不做闹钟持久化；任务体抛异常的行为由生产实现
 * 兜底，端口契约不承诺跨任务隔离；`delayMillis <= 0` 表示尽快执行，不抛异常。
 * 零平台包依赖（不引用任何平台 / ui 包）。
 */
interface SchedulerPort {

    /**
     * 登记一个延时任务。
     *
     * @param task 到点执行的逻辑体；实现层不得在登记线程上同步跑它。
     * @param delayMillis 延时毫秒；`<= 0` 表示尽快执行。
     * @return 句柄，供 [cancel] 撤掉尚未执行的任务。
     */
    fun postDelayed(task: () -> Unit, delayMillis: Long): ScheduledHandle

    /** 按句柄取消任务；已执行 / 已取消 / 句柄不属于本实例时为静默空操作。 */
    fun cancel(handle: ScheduledHandle)
}

/**
 * 调度句柄的纯数据标识；实现层用不透明 token 区分任务，消费方不解析其内部结构。
 *
 * @param token 不透明标识；同一端口实例内唯一。
 */
data class ScheduledHandle(val token: String)

/**
 * 内存假实现：任务挂在内存队列，不自动到点执行；供测试手动 [runAll] 推进。
 *
 * 为什么不按延时毫秒模拟时钟：本端口不持有时钟源（时钟归 [ClockPort]），假实现只负责
 * 登记与取消；「到没到点」由接线层或测试结合时钟判定。这样避免调度端口与时钟端口两套
 * 时间口径分叉。
 */
class FakeSchedulerPort : SchedulerPort {

    /** 内部待执行记录；私有可变，外部只能经端口方法操作。 */
    private data class Pending(val task: () -> Unit, var cancelled: Boolean = false)

    private val queue: MutableMap<String, Pending> = LinkedHashMap()
    private var nextToken: Long = 0

    override fun postDelayed(task: () -> Unit, delayMillis: Long): ScheduledHandle {
        val token = "sched-${nextToken++}"
        queue[token] = Pending(task = task)
        return ScheduledHandle(token)
    }

    override fun cancel(handle: ScheduledHandle) {
        queue[handle.token]?.cancelled = true
    }

    /** 按登记顺序执行全部未取消任务，并从队列移除；返回执行条数。 */
    fun runAll(): Int {
        val due = queue.values.filterNot { it.cancelled }.toList()
        queue.clear()
        due.forEach { it.task() }
        return due.size
    }

    /** 当前未取消的待执行任务数；已取消但未清出的不计入。 */
    fun pendingCount(): Int = queue.values.count { !it.cancelled }
}
