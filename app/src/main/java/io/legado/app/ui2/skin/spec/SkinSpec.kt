package io.legado.app.ui2.skin.spec

import io.legado.app.ui2.skin.model.SkinGrayFilter
import io.legado.app.ui2.skin.model.SkinId
import io.legado.app.ui2.skin.model.SkinMaterial
import io.legado.app.ui2.skin.model.SkinMotion
import io.legado.app.ui2.skin.model.SkinPalette

/**
 * 一套皮肤的完整契约：色板 / 材质 / 动效 / 字体阶梯。
 * 纯 Kotlin 数据类，零 Compose 依赖，便于单测、序列化与跨层传递。
 */
data class SkinSpec(
    val id: SkinId,
    val name: String,
    val isDark: Boolean,
    val palette: SkinPalette,
    val material: SkinMaterial,
    val motion: SkinMotion,
    val type: SkinType,
) {

    /** 复制一份明暗反转的副本，其余字段不动。 */
    fun withDark(dark: Boolean): SkinSpec = copy(isDark = dark)

    /**
     * 灰度化副本：只替换色板（走 [SkinGrayFilter] Rec.709 亮度映射），
     * id / 名称 / 明暗标记 / 材质 / 动效 / 字体阶梯原样保留。
     */
    fun grayed(): SkinSpec = copy(palette = SkinGrayFilter.gray(palette))

    /**
     * 非法值回落默认区间，返回修正副本，不抛异常：
     * 色板缺槽回落绢帛墨金色板；材质参数夹到合法区间；动效走 [SkinMotion.normalized]；字重字号夹范围。
     */
    fun sanitized(): SkinSpec {
        val safePalette = if (palette.missingSlots().isEmpty()) {
            palette
        } else {
            BuiltinSkins.silkInkGold.palette
        }
        val safeMaterial = material.copy(
            silkWeaveDensity = material.silkWeaveDensity.coerceIn(0f, 1f),
            silkOpacity = material.silkOpacity.coerceIn(0f, 1f),
            blurRadius = material.blurRadius.coerceAtLeast(0f),
            paperGrain = material.paperGrain.coerceIn(0f, 1f),
            terrainRelief = material.terrainRelief.coerceIn(0f, 1f),
        )
        val safeMotion = motion.normalized()
        val safeType = type.copy(
            scale = type.scale.coerceAtLeast(0.1f),
            lineHeight = type.lineHeight.coerceAtLeast(0.8f),
            letterSpacing = type.letterSpacing.coerceIn(-0.1f, 0.3f),
            displayWeight = type.displayWeight.coerceIn(100, 900),
            bodyWeight = type.bodyWeight.coerceIn(100, 900),
        )
        return copy(
            palette = safePalette,
            material = safeMaterial,
            motion = safeMotion,
            type = safeType,
        )
    }
}
