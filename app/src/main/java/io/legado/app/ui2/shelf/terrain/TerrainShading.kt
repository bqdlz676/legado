package io.legado.app.ui2.shelf.terrain

/**
 * 地形墨色分层：高度低→高对应墨色由淡到浓（视觉次序 ink5 → ink1）。
 * 纯函数，零 Compose / 零 Android 依赖，可在 JVM 单测内逐档位核验。
 *
 * 五档 alpha 压出浓淡：0f..0.2 淡染 / 0.2..0.4 浅墨 / 0.4..0.6 中墨 /
 * 0.6..0.8 浓墨 / 0.8..1.0 沉墨；返回带 alpha 的 0xAARRGGBB [Long]。
 *
 * @param ink 基础墨色，RGB 取自皮肤色板墨槽；本函数只重写 alpha 通道，不动 RGB。
 */
fun shade(height: Float, ink: Long): Long {
    val h = height.coerceIn(0f, 1f)
    val tier = (h * TIERS).toInt().coerceIn(0, TIERS - 1)
    val alpha255 = (ALPHA_TIERS[tier] * 255f).toInt() and 0xFF
    val rgb = ink and RGB_MASK
    return (alpha255.toLong() shl 24) or rgb
}

private const val TIERS = 5
private const val RGB_MASK = 0x00FFFFFFL

/** 低→高五阶 alpha：淡染到沉墨，与 ink5→ink1 的浓淡次序对齐。 */
private val ALPHA_TIERS = floatArrayOf(0.20f, 0.35f, 0.50f, 0.68f, 0.88f)
