package io.legado.app.core.permission

/**
 * 权限拒绝流转状态（PRIV-PERM-01/02，v3 §6.0/§6.6）。
 *
 * 状态迁移纯函数：未请求 → 首次拒绝 → 再次拒绝 → 永久拒绝；已授权为另一吸收态。
 * 永久拒绝后重复拒绝不再迁移；本层不做非法回退，也不构造弹窗。
 */
enum class DenialStatus {
    /** 尚未向用户申请过该权限。 */
    NOT_REQUESTED,

    /** 首次被拒：展示三段式说明 + 替代方案，不立即循环再弹。 */
    DENIED_ONCE,

    /** 再次被拒：引导理解永久拒绝后果，给去系统设置的路径。 */
    DENIED_TWICE,

    /** 永久拒绝：引导去系统设置手动开启；跳转失败回落手动路径。 */
    PERMANENTLY_DENIED,

    /** 已授权。 */
    GRANTED;

    /** 记录一次用户拒绝，返回迁移后状态；吸收态不重复迁移。 */
    fun recordDeny(): DenialStatus = when (this) {
        NOT_REQUESTED -> DENIED_ONCE
        DENIED_ONCE -> DENIED_TWICE
        DENIED_TWICE -> PERMANENTLY_DENIED
        PERMANENTLY_DENIED -> PERMANENTLY_DENIED
        GRANTED -> GRANTED
    }
}

/**
 * 拒绝决策阶段：决定本轮该给用户看哪一类说明/引导。
 */
enum class DenialPhase {
    /** 未拒绝，不弹说明。 */
    NONE,

    /** 首次拒绝：三段式说明 + 替代方案。 */
    FIRST_DENIAL,

    /** 再次拒绝：永久拒绝后果引导。 */
    SECOND_DENIAL,

    /** 永久拒绝：系统设置/手动路径引导。 */
    PERMANENT_DENIAL,
}

/**
 * 一次拒绝决策的纯数据结果：阶段、说明器、替代方案、是否需要再弹、下一步文案。
 */
data class DenialDecision(
    val phase: DenialPhase,
    val explainer: PermissionExplainer?,
    val alternatives: List<PermissionAlternative>,
    /** 本次是否需要再次弹说明；同一状态连续两次调用必须为 false（不循环弹窗）。 */
    val repeatPrompt: Boolean,
    /** 面向用户的下一步文案。 */
    val message: String,
)

/**
 * 拒绝流转策略（纯函数）：状态 → 决策；不循环弹窗、不连续两次弹同一说明。
 */
object DenialFlowPolicy {

    /** 按当前拒绝状态产出决策；说明器由调用方注入，策略本身不读注册表以外的状态。 */
    fun decide(status: DenialStatus, explainer: PermissionExplainer): DenialDecision = when (status) {
        DenialStatus.NOT_REQUESTED, DenialStatus.GRANTED -> DenialDecision(
            phase = DenialPhase.NONE,
            explainer = null,
            alternatives = emptyList(),
            repeatPrompt = false,
            message = "",
        )

        DenialStatus.DENIED_ONCE -> DenialDecision(
            phase = DenialPhase.FIRST_DENIAL,
            explainer = explainer,
            alternatives = explainer.alternatives,
            repeatPrompt = false,
            message = "该权限的用途与拒绝后仍可用的功能如下；您可选用替代方案，" +
                "稍后仍可在系统设置中重新授权。",
        )

        DenialStatus.DENIED_TWICE -> DenialDecision(
            phase = DenialPhase.SECOND_DENIAL,
            explainer = explainer,
            alternatives = explainer.alternatives,
            repeatPrompt = false,
            message = "多次拒绝后系统可能视为永久关闭；可前往系统设置手动开启，" +
                "或继续使用替代方案。",
        )

        DenialStatus.PERMANENTLY_DENIED -> DenialDecision(
            phase = DenialPhase.PERMANENT_DENIAL,
            explainer = explainer,
            alternatives = explainer.alternatives,
            repeatPrompt = false,
            message = "权限已被永久拒绝：请在系统设置中手动开启；若设置页打不开，" +
                "按手动路径操作。",
        )
    }

    /** 连续两次决策是否重复弹同一说明：同阶段且同说明器即视为重复。 */
    fun isRepeat(last: DenialDecision, next: DenialDecision): Boolean =
        last.phase == next.phase && last.explainer == next.explainer

    /**
     * 本轮是否应弹说明：前一轮为空（首次）才弹；与上一轮重复则不弹（不循环弹窗）。
     * NONE 阶段永远不弹。
     */
    fun shouldPrompt(previous: DenialDecision?, next: DenialDecision): Boolean {
        if (next.phase == DenialPhase.NONE) return false
        if (previous == null) return true
        return !isRepeat(previous, next)
    }
}
