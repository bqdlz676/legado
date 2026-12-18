package io.legado.app.ui.map.sandbox

/**
 * 地形高度 → 绢帛底色（纯 JVM，输出 ARGB Int）。
 *
 * 为什么输出 Int 而不是 Compose 的 Color：`Color` 属于 Compose 运行时，
 * 引用它就把这一层变成 Android 依赖，纯 JVM 单测立刻失效。输出 0xAARRGGBB，
 * 上层一句 `Color(argb)` 就能用，边界干净。
 *
 * 色阶取的是绢帛与旧金的意象，不是等高线地图的配色：
 * 水是青灰（绢上淡墨），低处米白（绢底），中段淡金到旧金（墨色渐浓），
 * 高处赭褐（山根积墨）。高度越高颜色越沉，视觉上自然形成压感，
 * 不需要额外画阴影。
 *
 * 兜底：任何非有限高度按 0 处理；入参 null 不适用（本类无集合入参）。
 */
object SandboxColorRamp {

    // 颜色一律由 12 色 token + 石青经 ColorMath 混色派生，不写 8 位裸 hex（DesignTokenGuard 护栏口径）。
    // 用 val 而非 const：ColorMath.mix 是运行时函数，不能在编译期求值。
    /** 水面：石青向绢帛纸白提亮（青灰）。 */
    val WATER: Int = ColorMath.mix(SandboxTokens.stoneBlue, SandboxTokens.bgPage, 0.35f).toInt()

    /** 水下：石青少混一点纸白，比水面更深一档。 */
    val UNDERWATER: Int = ColorMath.mix(SandboxTokens.stoneBlue, SandboxTokens.bgPage, 0.15f).toInt()

    /** 低处：绢底米白（直接取 bg-surface）。 */
    val LOW: Int = SandboxTokens.bgSurface.toInt()

    /** 中段：淡金（绢底向暖金混 55%）。 */
    val MID: Int = ColorMath.mix(SandboxTokens.bgSurface, SandboxTokens.brandGold, 0.55f).toInt()

    /** 高处：旧金（绢底向暖金混 78%）。 */
    val HIGH: Int = ColorMath.mix(SandboxTokens.bgSurface, SandboxTokens.brandGold, 0.78f).toInt()

    /** 顶：赭褐（古铜向绢底轻混，山根积墨）。 */
    val TOP: Int = ColorMath.mix(SandboxTokens.brandCopper, SandboxTokens.bgSurface, 0.12f).toInt()

    /** 色阶断点（世界 Y）。 */
    const val Y_LOW = 0.0
    const val Y_MID = 3.0
    const val Y_HIGH = 8.0
    const val Y_TOP = 14.0

    /**
     * 按高度取色。
     *
     * @param worldY 最终世界高度（已含地形与地点抬升）
     * @param isWater 该点是否属于水域
     */
    fun colorAt(worldY: Double, isWater: Boolean = false): Int {
        if (isWater) return if (worldY < 0.0) UNDERWATER else WATER
        val y = if (worldY.isFinite()) worldY else 0.0
        return when {
            y <= Y_LOW -> lerp(LOW, MID, 0.0)
            y <= Y_MID -> lerp(LOW, MID, (y - Y_LOW) / (Y_MID - Y_LOW))
            y <= Y_HIGH -> lerp(MID, HIGH, (y - Y_MID) / (Y_HIGH - Y_MID))
            y <= Y_TOP -> lerp(HIGH, TOP, (y - Y_HIGH) / (Y_TOP - Y_HIGH))
            else -> TOP
        }
    }

    /**
     * 明暗调整：factor<1 变暗、>1 变亮，只动 RGB 不动 A。
     *
     * 用于体块侧面与背光面。单独一个函数而不是调用方各写一遍，
     * 是因为「暗到什么程度」是画面风格的一部分，应该只有一处定义。
     */
    fun shade(argb: Int, factor: Double): Int {
        val f = if (factor.isFinite()) factor.coerceIn(0.0, 2.0) else 1.0
        val a = (argb ushr 24) and 0xFF
        val r = ((argb ushr 16) and 0xFF).let { (it * f).toInt().coerceIn(0, 255) }
        val g = ((argb ushr 8) and 0xFF).let { (it * f).toInt().coerceIn(0, 255) }
        val b = (argb and 0xFF).let { (it * f).toInt().coerceIn(0, 255) }
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    /** 两色线性插值（t 会被夹到 0..1）。 */
    fun lerp(from: Int, to: Int, t: Double): Int {
        val k = if (t.isFinite()) t.coerceIn(0.0, 1.0) else 0.0
        val a = channel(from, 24).let { (it + (channel(to, 24) - it) * k).toInt() }
        val r = channel(from, 16).let { (it + (channel(to, 16) - it) * k).toInt() }
        val g = channel(from, 8).let { (it + (channel(to, 8) - it) * k).toInt() }
        val b = channel(from, 0).let { (it + (channel(to, 0) - it) * k).toInt() }
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    /** 取某一通道（24/16/8/0）。 */
    fun channel(argb: Int, shift: Int): Int = (argb ushr shift) and 0xFF
}
