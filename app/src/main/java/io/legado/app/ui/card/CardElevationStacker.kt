package io.legado.app.ui.card

import kotlin.math.pow

/**
 * WB250 · 卡片层级叠算归约器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 层数为零：层表空落 [ElevationRejectReason.EMPTY_STACK]；
 *  - 层数超上限：层表大小严格大于 [CardElevationBudget.MAX_STACK_LAYERS] 落
 *    [ElevationRejectReason.EXCEEDS_CAPACITY]，不裁切、不压到上限；
 *  - 基础圆角非正：基础圆角非有限值或 ≤ 0 落 [ElevationRejectReason.NON_POSITIVE_RADIUS]；
 *  - 阴影强度非正：基础阴影强度非有限值或 ≤ 0 落 [ElevationRejectReason.NON_POSITIVE_SHADOW]；
 *  - 叠放顺序重复：order 去重后少于层表大小落 [ElevationRejectReason.DUPLICATE_ORDER]；
 *  - 衰减后圆角为负：某一层线性递减后圆角 < 0f 落 [ElevationRejectReason.RADIUS_UNDERFLOW]，
 *    不夹到 0、不静默降级；
 *  - 几何：层表按 order 升序定确定序，level 从 0 递增；圆角逐层绝对内缩
 *    `baseRadius − level × step`，阴影强度逐层乘性衰减 `baseStrength × (1 - fraction)^level`；
 *  - 幂等：同输入同请求归约结果一致；不读时钟 / 网络 / 平台句柄，不抛业务异常。
 */
object CardElevationStacker {

    /** 纯函数归约：[request] → 叠放成立态或拒绝态；不碰平台 / 网络 / Compose。 */
    fun stack(request: CardElevationRequest): CardElevationState {
        validate(request)?.let { return it }
        val ordered = request.layers.sortedBy { it.order }
        val resolved = ordered.mapIndexed { level, layer ->
            val radius = cornerRadiusAt(request.baseCornerRadius, level)
            if (radius < 0f) {
                return CardElevationState.Rejected(
                    reason = ElevationRejectReason.RADIUS_UNDERFLOW,
                    request = request,
                )
            }
            ResolvedElevationLayer(
                order = layer.order,
                level = level,
                cornerRadius = radius,
                shadowStrength = shadowStrengthAt(request.baseShadowStrength, level),
            )
        }
        return CardElevationState.Stacked(request = request, layers = resolved)
    }

    /** 输入校验：六类边界按固定顺序闸口；通过返回 null，未通过返回对应拒绝态。 */
    private fun validate(request: CardElevationRequest): CardElevationState.Rejected? {
        if (request.layers.isEmpty()) {
            return CardElevationState.Rejected(ElevationRejectReason.EMPTY_STACK, request)
        }
        if (request.layers.size > CardElevationBudget.MAX_STACK_LAYERS) {
            return CardElevationState.Rejected(ElevationRejectReason.EXCEEDS_CAPACITY, request)
        }
        if (!request.baseCornerRadius.isFinite() || request.baseCornerRadius <= 0f) {
            return CardElevationState.Rejected(ElevationRejectReason.NON_POSITIVE_RADIUS, request)
        }
        if (!request.baseShadowStrength.isFinite() || request.baseShadowStrength <= 0f) {
            return CardElevationState.Rejected(ElevationRejectReason.NON_POSITIVE_SHADOW, request)
        }
        if (request.layers.distinctBy { it.order }.size != request.layers.size) {
            return CardElevationState.Rejected(ElevationRejectReason.DUPLICATE_ORDER, request)
        }
        return null
    }

    /** 第 level 层圆角：基础圆角逐层绝对内缩一步长；level 0 取基础值；负值由调用闸口拒绝。 */
    private fun cornerRadiusAt(baseRadius: Float, level: Int): Float =
        baseRadius - level * CardElevationBudget.LAYER_CORNER_STEP_DP

    /** 第 level 层阴影强度：基础强度逐层乘性衰减 `(1 - fraction)^level`；level 0 取基础值。 */
    private fun shadowStrengthAt(baseStrength: Float, level: Int): Float =
        baseStrength * (1f - CardElevationBudget.SHADOW_DECAY_FRACTION).pow(level)
}
