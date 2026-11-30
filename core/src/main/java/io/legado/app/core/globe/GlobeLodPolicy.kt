package io.legado.app.core.globe

import kotlin.math.max

/**
 * 地球仪 LOD 分级内核（纯 JVM 纯函数 reducer，零平台依赖）。
 *
 * 距离按「相机到球心距离 / 球半径」归一化（对齐旧 LodSelector，旧件 mesh/LodSelector.kt:18）：
 *  - > 3R      → LOD0（128×128，2K）
 *  - 1R – 3R   → LOD1（256×256，4K）
 *  - < 1R      → LOD2（512×512，8K）
 *
 * 〔迟滞 / 抖动抑制〕旧 LodSelector.select 在阈值边界（ratio 恰为 1.0 / 3.0）逐帧抖动时
 * 会在两档间来回跳；本内核在每个切换方向上加 [HYSTERESIS_MARGIN] 带宽：只有越过带宽边界
 * 才允许换档，边界带内保留当前档。morph 帧数与旧口径一致（2–3 帧内完成，旧值 GlobeConfig.kt:122）。
 *
 * 旧件锚点：`app/src/main/java/io/legado/app/ui/map/globe/mesh/LodSelector.kt:18-95`、
 * `app/src/main/java/io/legado/app/ui/map/globe/mesh/LodLevel.kt:11-29`、
 * `app/src/main/java/io/legado/app/ui/map/globe/GlobeConfig.kt:116-122`。
 */
enum class GlobeLodLevel {
    /** 远距（整球可见）。 */
    LOD0,

    /** 中距（大洲可见）。 */
    LOD1,

    /** 近距（国家可见）。 */
    LOD2,
}

/** LOD 状态快照（不可变；迁移由 [GlobeLodPolicy.select] / [GlobeLodPolicy.advance] 纯函数产出）。 */
data class GlobeLodState(
    val current: GlobeLodLevel,
    val target: GlobeLodLevel,
    /** morph 剩余帧数；0 表示已稳定在 current。 */
    val framesLeft: Int,
) {
    val isMorphing: Boolean get() = framesLeft > 0 || current != target

    companion object {
        /** 初始稳定态。 */
        fun initial(level: GlobeLodLevel = GlobeLodLevel.LOD0): GlobeLodState =
            GlobeLodState(level, level, 0)
    }
}

object GlobeLodPolicy {

    /** >3R → LOD0（对齐 GlobeConfig.LOD_FAR_RATIO，旧值 GlobeConfig.kt:116）。 */
    const val LOD_FAR_RATIO: Double = 3.0

    /** 1R–3R → LOD1；<1R → LOD2（对齐 GlobeConfig.LOD_NEAR_RATIO，旧值 GlobeConfig.kt:119）。 */
    const val LOD_NEAR_RATIO: Double = 1.0

    /**
     * 迟滞带宽（距离比单位）：边界 ±[HYSTERESIS_MARGIN] 内不换档，抑制阈值附近逐帧抖动。
     * 这是相对旧实现有意补强的一档：旧件无迟滞（LodSelector.kt:63-76），边界浮点抖动会直切。
     */
    const val HYSTERESIS_MARGIN: Double = 0.2

    /** LOD 切换 morph 帧数（旧值 GlobeConfig.LOD_MORPH_FRAMES，GlobeConfig.kt:122）。 */
    const val MORPH_FRAMES: Int = 3

    /** 不计迟滞的原始分级（供对照与单测断言裸阈值）。 */
    fun rawLevel(ratio: Double): GlobeLodLevel = when {
        ratio > LOD_FAR_RATIO -> GlobeLodLevel.LOD0
        ratio >= LOD_NEAR_RATIO -> GlobeLodLevel.LOD1
        else -> GlobeLodLevel.LOD2
    }

    /**
     * 按归一化距离选层级；带迟滞：边界带内保留当前档，不随单点浮点抖动换档。
     *
     * @param state 上一帧 LOD 快照
     * @param ratio 相机距离 / 球半径；radius ≤ 0 时按 1.0（中距）兜底，不产出非法档
     */
    fun select(state: GlobeLodState, ratio: Double): GlobeLodState {
        val r = if (ratio.isFinite() && ratio >= 0.0) ratio else 1.0
        val target = when (state.current) {
            // 远档：只有拉进到 FAR - margin 以内才允许降档；边界带内继续保持 LOD0。
            GlobeLodLevel.LOD0 ->
                if (r < LOD_FAR_RATIO - HYSTERESIS_MARGIN) rawLevel(r) else GlobeLodLevel.LOD0

            // 近档：只有推远到 NEAR + margin 以外才允许升档；边界带内继续保持 LOD2。
            GlobeLodLevel.LOD2 ->
                if (r > LOD_NEAR_RATIO + HYSTERESIS_MARGIN) rawLevel(r) else GlobeLodLevel.LOD2

            // 中档：两侧都要越过各自带宽才换档；带内留 LOD1。
            GlobeLodLevel.LOD1 -> when {
                r > LOD_FAR_RATIO + HYSTERESIS_MARGIN -> GlobeLodLevel.LOD0
                r < LOD_NEAR_RATIO - HYSTERESIS_MARGIN -> GlobeLodLevel.LOD2
                else -> GlobeLodLevel.LOD1
            }
        }
        val framesLeft = if (target != state.target) MORPH_FRAMES else state.framesLeft
        return state.copy(target = target, framesLeft = framesLeft)
    }

    /** 每帧推进 morph；返回推进后的快照（对齐旧 LodSelector.update:79-87）。 */
    fun advance(state: GlobeLodState): GlobeLodState {
        if (state.framesLeft > 0) {
            val left = max(0, state.framesLeft - 1)
            val current = if (left == 0) state.target else state.current
            return state.copy(current = current, framesLeft = left)
        }
        return if (state.current != state.target) state.copy(current = state.target) else state
    }

    /** morph 进度 0f → 1f（1 表示新层级已就位；对齐旧 LodSelector.morphProgress:33-39）。 */
    fun morphProgress(state: GlobeLodState): Float {
        if (state.current == state.target) return 1f
        val done = MORPH_FRAMES - state.framesLeft
        return (done.toFloat() / MORPH_FRAMES).coerceIn(0f, 1f)
    }

    /**
     * 连续 LOD 混合权重：0 = 最近档 LOD2，1 = 最远档 LOD0（对齐旧 LodSelector.blendWeight:51-56）。
     * 中间在 1R–3R 之间线性过渡；视觉连续 ≠ 几何连续，本权重只作插值依据。
     */
    fun blendWeight(ratio: Double): Float {
        val t = (ratio - LOD_NEAR_RATIO) / (LOD_FAR_RATIO - LOD_NEAR_RATIO)
        return t.toFloat().coerceIn(0f, 1f)
    }
}
