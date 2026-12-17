package io.legado.app.port

import io.legado.app.core.port.BootStage
import io.legado.app.core.port.BootStagePort
import io.legado.app.core.port.BootStep
import io.legado.app.core.port.BootStepReport

/**
 * [BootStagePort] 的唯一生产实现：把启动编排的阶段推进 / 失败收敛桥到既有启动流程。
 *
 * 为什么放在 app 层：本类是全仓唯一持有启动阶段状态机的端口实现；core 侧功能器官只依赖
 * [BootStagePort] 接口，不接触 Activity / Intent / 平台句柄（R4：调用方 grep 不到实现类名）。
 *
 * 被调用既有 API 回源（grep 命中行，禁止编造方法名）：
 *  - 启动早期字体预载，失败由 `runCatching` 兜底、不阻断启动：
 *    `app/src/main/java/io/legado/app/ui/welcome/WelcomeActivity.kt:36`
 *    `runCatching { InkFontLoader.init(this) }`
 *  - 启动动画收口回调，编排结束必进书架、不等后台初始化：
 *    `app/src/main/java/io/legado/app/ui/welcome/WelcomeActivity.kt:44`
 *    `SplashScene(onFinish = ::enterMain)`
 *  - 动画收口后落主壳宿主：
 *    `app/src/main/java/io/legado/app/ui/welcome/WelcomeActivity.kt:48`
 *    `private fun enterMain() {`
 *  - 后台纪年表兜底装载，`runCatching` 包裹、失败不外抛：
 *    `app/src/main/java/io/legado/app/App.kt:124`
 *    `launch { runCatching { io.legado.app.help.chrono.Chronology.ensureLoaded(appCtx) } }`
 *
 * 失败口径：任一步 `succeeded = false`，或推进过程抛异常，在实现内收敛为显式失败态
 * [BootStage.DEGRADED]，不外抛、不卡启动页；降级后壳仍可读阶段、可继续登记后续步骤。
 */
class BootStagePortAdapter : BootStagePort {

    @Volatile
    private var stage: BootStage = BootStage.SPLASH

    private val reports = mutableListOf<BootStepReport>()

    override fun currentStage(): BootStage = stage

    override fun advance(step: BootStep, succeeded: Boolean): BootStage = runCatching {
        val next = when {
            !succeeded -> BootStage.DEGRADED
            stage == BootStage.DEGRADED -> BootStage.DEGRADED
            else -> stageAfterSuccess(step)
        }
        val note = if (succeeded) {
            ""
        } else {
            "步骤 ${step.name} 失败，启动收敛到 DEGRADED，壳仍可用"
        }
        reports += BootStepReport(step = step, succeeded = succeeded, stageAfter = next, note = note)
        stage = next
        next
    }.getOrElse { BootStage.DEGRADED }

    /** 成功步的阶段递进：动画 → 书架装载 → 可用；自检步不回退已达成的阶段。 */
    private fun stageAfterSuccess(step: BootStep): BootStage = when (step) {
        BootStep.SPLASH_ANIM -> BootStage.LOAD_SHELF
        BootStep.FONT_PRELOAD, BootStep.SELF_CHECK -> stage
        BootStep.SHELF_LOAD -> BootStage.READY
    }

    /** 已登记的一步结论快照；不可变副本，供调用方回源失败步。 */
    fun reports(): List<BootStepReport> = reports.toList()
}
