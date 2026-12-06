package io.legado.app.ui2.skin.model

/**
 * 皮肤色板：全部以 0xAARRGGBB 的 [Long] 存放，不依赖 Compose Color，
 * 保证可在纯 JVM 单测里计算、可序列化、可被上层渲染层自由转换。
 *
 * 槽位分组：
 *  - ink1..ink5：墨色五阶（深 → 浅）
 *  - gold1..gold3：描金三阶
 *  - paperBase / paperRaised / paperSunken：纸面底色 / 浮起面 / 凹陷面
 *  - surfaceOverlay：浮层叠色
 *  - strokeHairline / strokeStrong：细线描边 / 粗线描边
 *  - textPrimary / textSecondary / textTertiary：文字三阶
 *  - accent / warn / success / info：状态色
 *  - scrim：遮罩层（自带 alpha）
 *  - glowWarm / glowCool：暖 / 冷辉光
 *  - particleInk / particleGold：粒子墨色 / 金色
 */
data class SkinPalette(
    val ink1: Long,
    val ink2: Long,
    val ink3: Long,
    val ink4: Long,
    val ink5: Long,
    val gold1: Long,
    val gold2: Long,
    val gold3: Long,
    val paperBase: Long,
    val paperRaised: Long,
    val paperSunken: Long,
    val surfaceOverlay: Long,
    val strokeHairline: Long,
    val strokeStrong: Long,
    val textPrimary: Long,
    val textSecondary: Long,
    val textTertiary: Long,
    val accent: Long,
    val warn: Long,
    val success: Long,
    val info: Long,
    val scrim: Long,
    val glowWarm: Long,
    val glowCool: Long,
    val particleInk: Long,
    val particleGold: Long,
) {

    /** 返回 alpha 为 0（未赋值 / 全透明）的槽名，用于上线前核验内置色板不缺槽。 */
    fun missingSlots(): List<String> = slots().filter { (_, argb) ->
        (argb ushr 24) and 0xFFL == 0L
    }.keys.toList()

    private fun slots(): Map<String, Long> = mapOf(
        "ink1" to ink1,
        "ink2" to ink2,
        "ink3" to ink3,
        "ink4" to ink4,
        "ink5" to ink5,
        "gold1" to gold1,
        "gold2" to gold2,
        "gold3" to gold3,
        "paperBase" to paperBase,
        "paperRaised" to paperRaised,
        "paperSunken" to paperSunken,
        "surfaceOverlay" to surfaceOverlay,
        "strokeHairline" to strokeHairline,
        "strokeStrong" to strokeStrong,
        "textPrimary" to textPrimary,
        "textSecondary" to textSecondary,
        "textTertiary" to textTertiary,
        "accent" to accent,
        "warn" to warn,
        "success" to success,
        "info" to info,
        "scrim" to scrim,
        "glowWarm" to glowWarm,
        "glowCool" to glowCool,
        "particleInk" to particleInk,
        "particleGold" to particleGold,
    )

    companion object {
        /** 全部槽名，顺序即字段声明顺序，测试与校验按这份名单核对。 */
        val SLOT_NAMES: List<String> = listOf(
            "ink1", "ink2", "ink3", "ink4", "ink5",
            "gold1", "gold2", "gold3",
            "paperBase", "paperRaised", "paperSunken",
            "surfaceOverlay",
            "strokeHairline", "strokeStrong",
            "textPrimary", "textSecondary", "textTertiary",
            "accent", "warn", "success", "info",
            "scrim",
            "glowWarm", "glowCool",
            "particleInk", "particleGold",
        )
    }
}
