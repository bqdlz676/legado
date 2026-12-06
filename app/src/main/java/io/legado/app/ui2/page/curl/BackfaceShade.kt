package io.legado.app.ui2.page.curl

/** 纸背着色下限：折角刚掀起时纸背也带一层薄影，不露白。 */
private const val BACKFACE_FLOOR = 0.15f

/** 亮皮纸背着色上限：折满时最多压到 0.55，保证纸背纹理仍可读。 */
private const val BACKFACE_CEILING_LIGHT = 0.55f

/** 暗皮纸背着色上限：暗底再压深容易糊成一团，封顶 0.40。 */
private const val BACKFACE_CEILING_DARK = 0.40f

/**
 * 纸背随折角增大的渐变透明度。
 *
 * @param foldT 折角进度 0f..1f，越界夹取。
 * @param isDark 是否暗色皮肤；暗皮上限压到 [BACKFACE_CEILING_DARK]，纸背不脏不糊。
 * @return 透明度 0f..1f，线性介于下限与对应上限之间。
 */
fun backfaceAlpha(foldT: Float, isDark: Boolean): Float {
    val t = foldT.coerceIn(0f, 1f)
    val ceiling = if (isDark) BACKFACE_CEILING_DARK else BACKFACE_CEILING_LIGHT
    return (BACKFACE_FLOOR + (ceiling - BACKFACE_FLOOR) * t)
        .coerceIn(BACKFACE_FLOOR, ceiling)
}
