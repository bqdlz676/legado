package io.legado.app.ui.map.fallback

import io.legado.app.core.fallback.FallbackReason
import io.legado.app.core.fallback.RetryPolicy
import io.legado.app.core.fallback.SceneAvailabilitySnapshot
import io.legado.app.core.fallback.SceneDecision
import io.legado.app.core.fallback.SceneFallbackController
import io.legado.app.core.fallback.SceneMode

/**
 * MAP-INK-01 · 地图壳兜底桥接层（纯 JVM，平台无关）。
 *
 * 〔职责〕把 core 层 [SceneFallbackController] 的通用兜底状态机接到地图壳：
 * - GL 丢失 → 自动切 2D 水墨正式档，挂轻提示「已切水墨图，正在重试 3D」，后台探针重试，恢复后自动回 3D；
 * - 2D 水墨同时是用户可主动选用的正式「水墨图」模式；自选与 GL 自动兜底在模式 / 重试 / 提示三条线上严格区分，
 *   不把自动降级伪装成用户选择；
 * - 探针结果、轮询 tick、手动恢复、会话复位全部收口到本桥接，渲染层只喂快照、读决策。
 *
 * 〔边界〕本层不持有线程 / 定时器 / 时钟：后台重试由宿主帧节拍或轮询回调推 [advanceTick]，
 * 控制器只做纯函数判定；任何输入组合都给出非空 [SceneMode]，不空白、不抛异常。
 *
 * 〔二阶影响〕桥接只依赖 core 兜底契约，不直接碰 GLSurfaceView / Canvas；日后真实 GL 管线落地时，
 * 可用性快照由渲染宿主填，重试与回切口径无需改动。
 */
class MapSceneFallbackBridge(
    policy: RetryPolicy = RetryPolicy(),
) {

    private val controller = SceneFallbackController(policy)

    /** 最近一次决策快照；未决策过返回空决策（模式仍非空，TEXT_ONLY 边界）。 */
    val currentDecision: SceneDecision? get() = controller.currentDecision

    /** 最后一次新进入的兜底原因；从未触发为 null（不静默吞失败）。 */
    val lastTriggerReason: FallbackReason? get() = controller.lastTriggerReason

    /** 按原因分类的触发计数只读快照。 */
    val counters get() = controller.currentCounters

    /**
     * 喂一次可用性快照并出决策。
     *
     * @param packAvailable 场景包是否可用
     * @param glAvailable 3D / GL 渲染是否可用（false 即 GL 丢失）
     * @param configAvailable 气候 / 平台配置是否可用
     * @param textReadable 原文是否可读（缺包时决定是否伴随原文）
     * @param ink2dAvailable 2D 水墨资源是否可用（最差兜底边界位，默认 true）
     * @param inkModeUserChosen 是否用户主动选择水墨图模式
     */
    fun evaluate(
        packAvailable: Boolean,
        glAvailable: Boolean,
        configAvailable: Boolean,
        textReadable: Boolean,
        ink2dAvailable: Boolean = true,
        inkModeUserChosen: Boolean = false,
    ): SceneDecision = controller.evaluate(
        SceneAvailabilitySnapshot(
            packAvailable = packAvailable,
            glAvailable = glAvailable,
            configAvailable = configAvailable,
            textReadable = textReadable,
            ink2dAvailable = ink2dAvailable,
            inkModeUserChosen = inkModeUserChosen,
        ),
    )

    /** 上报后台 3D 探针结果；未在重试中属非法迁移，安全忽略。 */
    fun reportProbeResult(restored: Boolean) = controller.reportProbeResult(restored)

    /** 宿主推进一步轮询 tick；未在重试中安全忽略。 */
    fun advanceTick() = controller.advanceTick()

    /** 用户主动进入水墨图正式档：不启用后台 3D 重试，不出自动兜底提示。 */
    fun chooseUserInkMode() = controller.chooseUserInkMode()

    /** 用户退出自选水墨，回到按快照可用性自动兜底的规则。 */
    fun leaveUserInkMode() = controller.leaveUserInkMode()

    /**
     * 用户手动点「重试 3D / 恢复」：仅 GL 自动兜底且仍有重试资格时返回 true 并清零冷却；
     * 其余状态幂等 false。
     */
    fun requestManualRecovery(): Boolean = controller.requestManualRecovery()

    /** 会话切换复位全部状态（含自选水墨标记与计数）。 */
    fun reset() = controller.reset()

    /**
     * 当前是否处于「GL 自动兜底」而非用户自选水墨。
     * 口径：决策带 GL 丢失原因且提示为自动兜底文案；用于壳层区分轻提示归属，
     * 禁止在自选水墨态挂自动重试文案。
     */
    val isAutoGlFallback: Boolean
        get() {
            val decision = controller.currentDecision ?: return false
            return decision.hint == SceneDecision.HINT_GL_AUTO_FALLBACK &&
                FallbackReason.GL_LOST in decision.reasons
        }

    /** 决策模式便捷读数；未决策过按最差兜底 TEXT_ONLY 收口，不返 null。 */
    val mode: SceneMode
        get() = controller.currentDecision?.mode ?: SceneMode.TEXT_ONLY
}
