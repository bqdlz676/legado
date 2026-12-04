package io.legado.app.core.text.layout.terrain

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 单格明暗结果。
 *
 * @property brightness 归一化亮度 0..1；已压在亮度下限之上。
 * @property clamped ambient 越出 [0,1]，已被钳回区间参与混合。
 */
data class ShadeResult(val brightness: Double, val clamped: Boolean)

/**
 * 地形明暗：Lambert 漫反射 + 环境光兜底，背光面不糊成黑块。
 *
 * 〔光源口径〕方位角 / 仰角为度；仰角 90° 为正上方，0° 贴地平线；
 * 光向量 l = (cos el·cos az, cos el·sin az, sin el)，漫反射取 n·l 与 0 的较大者。
 * 〔混合口径〕亮度 = ambient + (1−ambient)·diffuse；[minBrightness] 为可注入下限
 * （默认 [DEFAULT_MIN_BRIGHTNESS]），下限过低会让背光坡沉成黑块，故默认留 0.15 兜底。
 */
object Relief {

    /** 亮度下限默认值：背光 / 缺失面仍保留一丝绢帛底色。 */
    const val DEFAULT_MIN_BRIGHTNESS: Double = 0.15

    /**
     * 按法线与光源方向算亮度。
     *
     * @param normal 格点单位法线。
     * @param lightAzimuthDeg 光源方位角（度，本层只取其水平投影方向）。
     * @param lightElevationDeg 光源仰角（度，0 贴地、90 正上）。
     * @param ambient 环境光占比，越界钳到 [0,1] 并标 clamped。
     * @param minBrightness 亮度下限，可注入；低于 0 按 0 处理。
     */
    fun shade(
        normal: NormalResult,
        lightAzimuthDeg: Double,
        lightElevationDeg: Double,
        ambient: Double,
        minBrightness: Double = DEFAULT_MIN_BRIGHTNESS,
    ): ShadeResult {
        val ambientClamped = ambient.coerceIn(0.0, 1.0)
        val clamped = ambient < 0.0 || ambient > 1.0

        val az = lightAzimuthDeg * PI / 180.0
        val el = lightElevationDeg * PI / 180.0
        val lx = cos(el) * cos(az)
        val ly = cos(el) * sin(az)
        val lz = sin(el)

        val diffuse = (normal.nx * lx + normal.ny * ly + normal.nz * lz).coerceAtLeast(0.0)
        val raw = ambientClamped + (1.0 - ambientClamped) * diffuse
        val floor = minBrightness.coerceAtLeast(0.0)
        val brightness = raw.coerceIn(floor, 1.0)
        return ShadeResult(brightness, clamped)
    }
}
