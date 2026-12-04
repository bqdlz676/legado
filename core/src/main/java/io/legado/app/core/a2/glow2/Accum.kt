package io.legado.app.core.a2.glow2

/**
 * 单点光源：平面位置 + RGB 通道（0..1）+ 强度系数。
 *
 * @param intensity 光源强度；越界按 0..1 钳，避免负强度把叠加结果抽暗
 */
data class Light(
    val x: Double,
    val y: Double,
    val red: Double,
    val green: Double,
    val blue: Double,
    val intensity: Double,
)

/**
 * 多光源叠加结果。
 *
 * @param red 色调映射后的红通道 0..1
 * @param green 色调映射后的绿通道 0..1
 * @param blue 色调映射后的蓝通道 0..1
 * @param rawPeak 映射前最大通道原始峰值，供统计溢出程度
 * @param overflow 线性叠加任一通道超过 1
 * @param merged 存在同点位同色的重复光源
 * @param lightCount 参与叠加的光源条数
 */
data class AccumResult(
    val red: Double,
    val green: Double,
    val blue: Double,
    val rawPeak: Double,
    val overflow: Boolean,
    val merged: Boolean,
    val lightCount: Int,
)

/**
 * 多光源线性叠加 + 色调映射。
 *
 * 为什么先线性相加再压回 0..1：光在物理上是能量叠加，先压会丢掉多灯
 * 交叠处的提亮关系；用 Reinhard 型 `v/(1+v)` 软压缩，高光不硬切，
 * 原始峰值另存，溢出程度不被压缩掩盖。
 */
object Accum {

    /** 同点位同色判重键：位置与三通道全等才算重复光源。 */
    private fun duplicateKey(light: Light): String =
        "${light.x},${light.y},${light.red},${light.green},${light.blue}"

    /**
     * 叠加光源列表；空列表返全零结果，不抛异常。
     */
    fun accumulate(lights: List<Light>): AccumResult {
        if (lights.isEmpty()) {
            return AccumResult(0.0, 0.0, 0.0, 0.0, overflow = false, merged = false, lightCount = 0)
        }

        var rawRed = 0.0
        var rawGreen = 0.0
        var rawBlue = 0.0
        var merged = false
        val seen = HashSet<String>()

        for (light in lights) {
            // 同点位同色重复出现：标 merged，强度仍各自计入叠加
            if (!seen.add(duplicateKey(light))) {
                merged = true
            }
            val k = light.intensity.coerceIn(0.0, 1.0)
            rawRed += light.red.coerceIn(0.0, 1.0) * k
            rawGreen += light.green.coerceIn(0.0, 1.0) * k
            rawBlue += light.blue.coerceIn(0.0, 1.0) * k
        }

        val rawPeak = maxOf(rawRed, rawGreen, rawBlue)
        val overflow = rawPeak > 1.0
        val map: (Double) -> Double = { v -> v / (1.0 + v) }
        return AccumResult(
            red = map(rawRed),
            green = map(rawGreen),
            blue = map(rawBlue),
            rawPeak = rawPeak,
            overflow = overflow,
            merged = merged,
            lightCount = lights.size,
        )
    }
}
