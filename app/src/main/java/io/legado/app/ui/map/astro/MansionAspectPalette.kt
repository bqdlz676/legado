package io.legado.app.ui.map.astro

import androidx.compose.ui.graphics.Color
import io.legado.app.ui.components.EasternTokens

/**
 * 四象色板：四象分组配色只取 [EasternTokens] 契约色，不在屏内写裸色值。
 *
 * 〔色象对照〕
 *  - 东方苍龙（木）→ 石青 [EasternTokens.stone]
 *  - 南方朱雀（火）→ 朱砂 [EasternTokens.accent]
 *  - 西方白虎（金）→ 暖金 [EasternTokens.gold]
 *  - 北方玄武（水）→ 墨色 [EasternTokens.ink]
 *  - 缺考 → 次阶墨 [EasternTokens.muted]
 */
internal object MansionAspectPalette {

    enum class Aspect(val key: String, val label: String) {
        AZURE("azure", "东方苍龙"),
        VERMILION("vermilion", "南方朱雀"),
        WHITE("white", "西方白虎"),
        BLACK("black", "北方玄武"),
        UNKNOWN("unknown", "象属待考");

        val color: Color
            get() = when (this) {
                AZURE -> EasternTokens.stone
                VERMILION -> EasternTokens.accent
                WHITE -> EasternTokens.gold
                BLACK -> EasternTokens.ink
                UNKNOWN -> EasternTokens.muted
            }
    }

    /** 由宿组名（三垣 / 四象七宿）折四象；缺考落 [Aspect.UNKNOWN]。 */
    fun aspectOf(group: String?): Aspect = when {
        group == null -> Aspect.UNKNOWN
        group.contains("苍龙") -> Aspect.AZURE
        group.contains("朱雀") -> Aspect.VERMILION
        group.contains("白虎") -> Aspect.WHITE
        group.contains("玄武") -> Aspect.BLACK
        else -> Aspect.UNKNOWN
    }
}
