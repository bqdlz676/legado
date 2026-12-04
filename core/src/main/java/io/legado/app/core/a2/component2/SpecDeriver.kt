package io.legado.app.core.a2.component2

import kotlin.math.abs

/** 语义角色：决定组件基础尺寸档位；角色不明时回落兜底规格。 */
enum class RoleKind {
    /** 主行动位：最大尺寸与圆角，承担页面首要操作。 */
    HERO,

    /** 常规位：默认档位，覆盖多数列表与表单组件。 */
    STANDARD,

    /** 紧凑位：缩小尺寸与间距，用于信息密集区域。 */
    COMPACT,

    /** 行内位：最薄档位，嵌入文本流或工具条。 */
    INLINE,
}

/** 组件参数规格：尺寸、间距、圆角，单位 dp；三字段同一档位口径。 */
data class RoleSpec(
    val sizeDp: Int,
    val spacingDp: Int,
    val radiusDp: Int,
)

/**
 * 参数推导回执（三态契约 + 正常态）。
 *
 * 为什么用 sealed 收口：推导结果只有「角色命中 / 角色不明兜底 / 越界夹回 / 输入非法」
 * 四类出口；非法输入显式失败并带兜底规格，不抛异常、不用 null 规格兜底。
 */
sealed class SpecOutcome {

    /** 实际落地的规格：任何出口都带可读兜底值，便于回源对账。 */
    abstract val spec: RoleSpec

    /** 正常出口：角色命中档位，规格由角色表与阶梯对齐得出。 */
    data class Derived(
        override val spec: RoleSpec,
        val role: RoleKind,
    ) : SpecOutcome()

    /** 兜底出口：角色缺失或不可识别，回落紧凑档规格。 */
    data class Assumed(
        override val spec: RoleSpec,
        val reason: String,
    ) : SpecOutcome()

    /** 夹回出口：字段越过全局上下界被夹回，记录被夹字段数。 */
    data class Clamped(
        override val spec: RoleSpec,
        val clampedFields: Int,
    ) : SpecOutcome()

    /** 失败出口：输入非法，显式带原因与兜底规格。 */
    data class Invalid(
        override val spec: RoleSpec,
        val reason: String,
    ) : SpecOutcome()
}

/**
 * 组件参数内核：由语义角色推导尺寸/间距/圆角，尺寸对齐阶梯值，越界字段夹到全局边界。
 *
 * 为什么尺寸要过阶梯对齐：同一角色在不同调用处才会落到同一档，避免半档尺寸破坏
 * 栅格节奏；对齐后再夹边界，保证最终值既在阶梯上又在合法区间内。
 */
class SpecDeriver(
    private val minDp: Int,
    private val maxDp: Int,
) {

    /** 配置是否失效：下界为负，或上界低于下界。 */
    val invalid: Boolean = minDp < 0 || maxDp < minDp

    private val effMin: Int = if (invalid) DEFAULT_MIN_DP else minDp
    private val effMax: Int = if (invalid) DEFAULT_MAX_DP else maxDp

    private var derived: Long = 0L
    private var assumed: Long = 0L
    private var clamped: Long = 0L
    private var invalidRuns: Long = 0L
    private var totalRadius: Int = 0

    /**
     * 推导某角色的组件规格：先验配置与非法覆盖值，再查角色表、对齐阶梯、夹边界。
     *
     * 为什么负覆盖尺寸判 Invalid：尺寸不可能为负，放行会把负值带进圆角与间距联动；
     * 宁可回落兜底规格，也不让负参数参与档位对齐。
     */
    fun derive(role: RoleKind?, overrideSize: Int? = null): SpecOutcome {
        if (invalid) {
            invalidRuns++
            return SpecOutcome.Invalid(
                spec = fallbackSpec(),
                reason = "deriver config invalid: min=$minDp max=$maxDp",
            )
        }

        if (overrideSize != null && overrideSize < 0) {
            invalidRuns++
            return SpecOutcome.Invalid(
                spec = fallbackSpec(),
                reason = "negative override size: $overrideSize",
            )
        }

        if (role == null) {
            assumed++
            val base = baseSpec(RoleKind.COMPACT)
            return SpecOutcome.Assumed(
                spec = clampSpec(base),
                reason = "role missing: fell back to compact role",
            )
        }

        val base = baseSpec(role)
        val size = if (overrideSize != null) alignToLadder(overrideSize) else base.sizeDp
        val candidate = RoleSpec(sizeDp = size, spacingDp = base.spacingDp, radiusDp = base.radiusDp)
        val clampedSpec = clampSpec(candidate)
        val clampedFields = countClamped(candidate, clampedSpec)

        derived++
        totalRadius += clampedSpec.radiusDp
        return if (clampedFields > 0) {
            this.clamped++
            SpecOutcome.Clamped(spec = clampedSpec, clampedFields = clampedFields)
        } else {
            SpecOutcome.Derived(spec = clampedSpec, role = role)
        }
    }

    /** 取推导侧计数只读快照；阶梯对齐旁路计数归对齐支路，此处归零。 */
    fun snapshot(): ComponentStats = ComponentStats(
        derived = derived,
        assumed = assumed,
        clamped = clamped,
        invalid = invalidRuns,
        totalRadius = totalRadius,
    )

    /** 角色基础表：每角色一档尺寸/间距/圆角，间距与圆角随尺寸收敛。 */
    private fun baseSpec(role: RoleKind): RoleSpec = when (role) {
        RoleKind.HERO -> RoleSpec(48, 16, 16)
        RoleKind.STANDARD -> RoleSpec(32, 12, 12)
        RoleKind.COMPACT -> RoleSpec(24, 8, 8)
        RoleKind.INLINE -> RoleSpec(16, 6, 4)
    }

    /** 把候选规格每个字段夹到 [effMin, effMax]，字段间互不影响。 */
    private fun clampSpec(spec: RoleSpec): RoleSpec = RoleSpec(
        sizeDp = spec.sizeDp.coerceIn(effMin, effMax),
        spacingDp = spec.spacingDp.coerceIn(effMin, effMax),
        radiusDp = spec.radiusDp.coerceIn(effMin, effMax),
    )

    /** 数出候选与夹后之间发生改动的字段数，供 Clamped 出口报夹回规模。 */
    private fun countClamped(before: RoleSpec, after: RoleSpec): Int {
        var count = 0
        if (before.sizeDp != after.sizeDp) count++
        if (before.spacingDp != after.spacingDp) count++
        if (before.radiusDp != after.radiusDp) count++
        return count
    }

    /** 对齐到尺寸阶梯：取距离最近的档；平票取较低档，避免尺寸偏大。 */
    private fun alignToLadder(raw: Int): Int {
        var best = LADDER.first()
        var bestDistance = abs(raw - best)
        for (step in LADDER) {
            val distance = abs(raw - step)
            if (distance < bestDistance) {
                best = step
                bestDistance = distance
            }
        }
        return best
    }

    /** 兜底规格：紧凑档尺寸，保证任何失败出口都有可读值。 */
    private fun fallbackSpec(): RoleSpec = RoleSpec(24, 8, 8)

    companion object {
        /** 配置失效回落默认下界：4 dp。 */
        const val DEFAULT_MIN_DP: Int = 4

        /** 配置失效回落默认上界：64 dp。 */
        const val DEFAULT_MAX_DP: Int = 64

        /** 尺寸阶梯：档位间隔 8 dp，覆盖行内到主行动位全区间。 */
        val LADDER: List<Int> = listOf(16, 24, 32, 40, 48, 56, 64)
    }
}
