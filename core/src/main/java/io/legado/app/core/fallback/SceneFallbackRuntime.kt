package io.legado.app.core.fallback

/**
 * core 侧运行时入口门面（MAP-FALLBACK-01 装配点）：进程内持有单一 [SceneFallbackController]，
 * 把纯规则状态机以无平台依赖的方式暴露给 UI / 接入层。
 *
 * 为什么需要它：控制器本身是可实例化的纯 JVM 状态机，此前没有任何 core 侧入口把它挂到运行时；
 * 本门面只做持有与转发，规则判定、重试计数、提示口径全部仍在控制器内，门面不新增决策。
 *
 * 线程口径：所有转发方法加同一把对象锁串行化，避免探针回调与 UI 轮询并发改写内部重试态；
 * 状态快照（计数 / 最后原因 / 最近决策）同样在锁内读取。会话切换、场景退出后调用 [reset] 复位。
 */
object SceneFallbackRuntime {

    private val controller = SceneFallbackController()

    /** 主入口：按快照出决策并迁移状态，转发控制器规则。 */
    @Synchronized
    fun evaluate(snapshot: SceneAvailabilitySnapshot): SceneDecision =
        controller.evaluate(snapshot)

    /** 上报一次后台 3D 探针结果；未在重试中属非法迁移，安全忽略。 */
    @Synchronized
    fun reportProbeResult(restored: Boolean) {
        controller.reportProbeResult(restored)
    }

    /** 调用方推进一步轮询 tick；未在重试中安全忽略。 */
    @Synchronized
    fun advanceTick() {
        controller.advanceTick()
    }

    /** 用户主动进入水墨图模式：与 GL 自动兜底区分，不重试、不出自动提示。 */
    @Synchronized
    fun chooseUserInkMode() {
        controller.chooseUserInkMode()
    }

    /** 用户退出自选水墨模式，回到按快照可用性自动兜底的规则。 */
    @Synchronized
    fun leaveUserInkMode() {
        controller.leaveUserInkMode()
    }

    /** 用户手动点「重试 3D / 恢复」：仅自动兜底且仍有资格时返回 true 并清零冷却。 */
    @Synchronized
    fun requestManualRecovery(): Boolean = controller.requestManualRecovery()

    /** 会话切换等场景复位全部状态（计数、自选标记一并清零）。 */
    @Synchronized
    fun reset() {
        controller.reset()
    }

    /** 按原因分类的兜底触发计数只读快照。 */
    @get:Synchronized
    val currentCounters: FallbackCounters get() = controller.currentCounters

    /** 最后一次新进入的兜底原因；从未触发过为 null。 */
    @get:Synchronized
    val lastTriggerReason: FallbackReason? get() = controller.lastTriggerReason

    /** 最近一次决策结果；未决策过为 null。 */
    @get:Synchronized
    val currentDecision: SceneDecision? get() = controller.currentDecision
}
