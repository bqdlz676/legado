package io.legado.app.ui2.skin.model

/**
 * 纸面 / 织物质感参数，全部纯数值，零 Compose 依赖。
 *
 * @property silkWeaveDensity 经纬线密度：0f 无纹理，越大线越密；>0.8 时渲染层会翻倍线距保帧率（不删纹理）。
 * @property silkOpacity 经纬线透明度 0f..1f。
 * @property blurRadius 毛玻璃模糊半径（dp 语义，由渲染层换算）。
 * @property blurEnabled 是否启用模糊；false 时降级为纯 scrim 叠层，不留空白。
 * @property paperGrain 纸张噪点强度 0f..1f。
 * @property terrainRelief 3D 地形隆起强度 0f..1f，供后续隆起层消费。
 */
data class SkinMaterial(
    val silkWeaveDensity: Float,
    val silkOpacity: Float,
    val blurRadius: Float,
    val blurEnabled: Boolean,
    val paperGrain: Float,
    val terrainRelief: Float,
)
