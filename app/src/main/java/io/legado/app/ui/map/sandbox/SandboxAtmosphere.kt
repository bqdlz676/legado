package io.legado.app.ui.map.sandbox

/**
 * 沙盘远景大气衰减（规格 §2.2 / §3.2「SandboxAtmosphere」）。
 *
 * 为什么独立成纯 JVM 数学层：雾浓度与混色必须在地形 pass 之后叠加，且同一真值只此一处；
 * 不引 Android 类型，JVM 单测可直接喂深度断言曲线，渲染壳层只取结果。
 */
object SandboxAtmosphere {

    /** 最远面片雾浓度上限：0.72（落在 §7 验收区间 0.55~0.75 内，留出雾感又不压死地形）。 */
    const val MAX_FOG: Float = 0.72f

    /** 用默认视角参数：近端取 FOG_START_UNITS，远端取 CAMERA_MAX_DISTANCE。 */
    fun fogFactor(depthUnits: Double): Float =
        fogFactor(depthUnits, SandboxConfig.FOG_START_UNITS, SandboxConfig.CAMERA_MAX_DISTANCE)

    /**
     * 深度 → 雾浓度（0..MAX_FOG）。
     * 口径：t 线性归一后套 smoothstep（t²·(3−2t)）——线性雾在中段变化过快，画面会出现一条
     * 明显「雾带边」；smoothstep 让起止两侧缓入缓出，边界不可见。
     */
    fun fogFactor(depthUnits: Double, nearUnits: Double, farUnits: Double): Float {
        // 非数值与无穷深按「近端以内」兜底为 0：脏深度不得把雾染成 NaN 或数值炸开。
        if (depthUnits.isNaN() || depthUnits.isInfinite()) return 0f
        // 远端不大于近端时退化为阶跃：防除零；d≥near 直接满雾，避免零宽度区间算出无定义值。
        if (farUnits <= nearUnits) return if (depthUnits >= nearUnits) MAX_FOG else 0f
        val t = ((depthUnits - nearUnits) / (farUnits - nearUnits)).coerceIn(0.0, 1.0)
        val smooth = t * t * (3.0 - 2.0 * t)
        return (MAX_FOG * smooth).toFloat()
    }

    /** 颜色与雾色混色：直接复用 ColorMath.mix，不另写通道插值，避免出现第二套混色口径。 */
    fun blend(color: Long, haze: Long, fog: Float): Long =
        ColorMath.mix(color, haze, fog.coerceIn(0f, 1f))

    /** 雾色取绢帛暗底：雾色必须与底同源，否则远景发灰发脏、与纸底两张皮。 */
    fun hazeColor(): Long = SandboxTokens.bgPage

    /**
     * 远景透明度衰减：baseAlpha ×（1 − 雾浓度 × 0.85）。
     * 远景除了变淡还要让位给雾色，但不许全透明消失（信息不能丢），远端仍留 15% 以上权重。
     */
    // 1.0f 而不是 1.0：fogFactor 返回 Float，混入 Double 字面量会让整个表达式变 Double，
    // 与声明的 Float 返回类型冲突（CI 会直接编译红）。
    fun depthAlpha(depthUnits: Double, baseAlpha: Float): Float =
        baseAlpha * (1.0f - fogFactor(depthUnits) * 0.85f)
}
