package io.legado.app.core.text.layout.blend

/**
 * 图层链合成：底层之上按列表序逐层压色。
 *
 * 〔顺序口径〕[layers] 为自下而上序：首元素紧贴底层，末元素在最上层；合成从底层起，
 * 依次把当前结果与下一层做 [AlphaComposite]。混合不可交换，调用方必须按叠放先后传序，
 * 本层不重排、不自行调换。
 * 〔上限口径〕可注入 [maxLayers]（默认 [DEFAULT_MAX_LAYERS]）；超出时只保留自下而上
 * 前 N 层，截断标 [Result.overCap]，防止多纹样叠层无界增长爆内存。空图层列表直接返回
 * 底层标 [Result.noLayer]，不抛空指针。
 */
class Stack(
    private val maxLayers: Int = DEFAULT_MAX_LAYERS,
) {

    /** 合成结果：输出 RGB + 计数与标记快照，统计由 [BlendStats] 只读回算。 */
    data class Result(
        val rgb: List<Int>,
        val inputCount: Int,
        val appliedCount: Int,
        val skippedEmpty: Int,
        val overCap: Boolean,
        val noLayer: Boolean,
        val transparent: Int,
        val opaque: Int,
        val clamped: Int,
        val invalid: Int,
        val modeUsage: Map<BlendMode, Int>,
    )

    /** 逐层合成；[bottom] 为最底层 RGB，[layers] 自下而上排列。 */
    fun stack(bottom: List<Int>, layers: List<Layer>): Result {
        val base = bottom.map { it.coerceIn(0, 255) }
        if (layers.isEmpty()) {
            return Result(
                rgb = base,
                inputCount = 0,
                appliedCount = 0,
                skippedEmpty = 0,
                overCap = false,
                noLayer = true,
                transparent = 0,
                opaque = 0,
                clamped = 0,
                invalid = 0,
                modeUsage = emptyMap(),
            )
        }
        val overCap = layers.size > maxLayers
        val kept = if (overCap) layers.take(maxLayers) else layers

        var current = base
        var applied = 0
        var skippedEmpty = 0
        var transparent = 0
        var opaque = 0
        var clamped = 0
        var invalid = 0
        val usage = mutableMapOf<BlendMode, Int>()

        for (layer in kept) {
            if (layer.empty) {
                skippedEmpty++
                continue
            }
            val comp = AlphaComposite.composite(current, layer.rgb, layer.mode, layer.alpha)
            current = comp.rgb
            applied++
            if (comp.transparent) transparent++
            if (comp.opaque) opaque++
            if (comp.clamped) clamped++
            if (layer.clamped) clamped++
            if (layer.modeInvalid) invalid++
            usage[layer.mode] = (usage[layer.mode] ?: 0) + 1
        }

        return Result(
            rgb = current.map { it.coerceIn(0, 255) },
            inputCount = layers.size,
            appliedCount = applied,
            skippedEmpty = skippedEmpty,
            overCap = overCap,
            noLayer = false,
            transparent = transparent,
            opaque = opaque,
            clamped = clamped,
            invalid = invalid,
            modeUsage = usage.toMap(),
        )
    }

    companion object {
        /** 默认链长上限；多纹样叠层（底纹 + 墨 + 辉光 + 印章 + 批注）通常远低于此值。 */
        const val DEFAULT_MAX_LAYERS: Int = 64
    }
}
