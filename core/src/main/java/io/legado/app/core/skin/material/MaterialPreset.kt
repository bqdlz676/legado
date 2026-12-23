package io.legado.app.core.skin.material

/**
 * 三套皮肤各一套材质预设常量，按皮肤 id 取件；未知 id 回落到默认预设。
 *
 * 为什么 id 用稳定字符串而不是枚举：皮肤 id 是跨层持久化的稳定标识（对齐 ui2 SkinId.value），
 * 新增皮肤只加字符串常量，不动本件取件分支；未知 / 空白 / null id 一律回 [DEFAULT]，不抛、不猜。
 *
 * 三套内部分别对齐既有内置取向：绢帛墨金暖金辉光最盛，青瓷夜雨冷敛收一档，宣纸素白亮面取柔档。
 */
data class MaterialPreset(
    val skinId: String,
    val glass: GlassParams,
    val glow: GlowParams,
) {

    companion object {
        /** 绢帛墨金 id（暗套，暖金主调）。 */
        const val ID_SILK_INK_GOLD: String = "silk-ink-gold"

        /** 青瓷夜雨 id（暗套，冷青灰调）。 */
        const val ID_CELADON_NIGHT_RAIN: String = "celadon-night-rain"

        /** 宣纸素白 id（亮套，暖白调）。 */
        const val ID_RICE_PAPER_PURE: String = "rice-paper-pure"

        /** 绢帛墨金：中档毛玻璃 + 中档暖金辉光。 */
        val SILK_INK_GOLD: MaterialPreset = MaterialPreset(
            skinId = ID_SILK_INK_GOLD,
            glass = GlassParams.TIER_MEDIUM,
            glow = GlowParams.TIER_MEDIUM,
        )

        /** 青瓷夜雨：柔档玻璃 + 柔档辉光，冷敛不抢墨色。 */
        val CELADON_NIGHT_RAIN: MaterialPreset = MaterialPreset(
            skinId = ID_CELADON_NIGHT_RAIN,
            glass = GlassParams.TIER_SOFT,
            glow = GlowParams.TIER_SOFT,
        )

        /** 宣纸素白：柔档玻璃 + 柔档辉光，亮面保持洁净。 */
        val RICE_PAPER_PURE: MaterialPreset = MaterialPreset(
            skinId = ID_RICE_PAPER_PURE,
            glass = GlassParams.TIER_SOFT,
            glow = GlowParams.TIER_SOFT,
        )

        /** 默认预设：未知皮肤 id 回落至此，取绢帛墨金一套。 */
        val DEFAULT: MaterialPreset = SILK_INK_GOLD

        /** 全量内置预设，顺序与三套皮肤声明一致。 */
        val ALL: List<MaterialPreset> = listOf(SILK_INK_GOLD, CELADON_NIGHT_RAIN, RICE_PAPER_PURE)

        /**
         * 按皮肤 id 取材质预设；[id] 为 null、空白或未登记时回 [DEFAULT]。
         * 比较前不做大小写归一：id 是稳定标识，大小写不同视为不同皮肤，未知即回落。
         */
        fun byId(id: String?): MaterialPreset = when (id) {
            ID_SILK_INK_GOLD -> SILK_INK_GOLD
            ID_CELADON_NIGHT_RAIN -> CELADON_NIGHT_RAIN
            ID_RICE_PAPER_PURE -> RICE_PAPER_PURE
            else -> DEFAULT
        }
    }
}
