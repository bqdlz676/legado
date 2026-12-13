package io.legado.app.ui.map.astro

import androidx.compose.ui.graphics.Color
import io.legado.app.ui.components.ComponentTokens

/**
 * 四象色板：四象分组配色只取 [ComponentTokens] 契约色（组件库静态档，本件非组合期作用域不得读 LocalSkin），不在屏内写裸色值。
 *
 * 〔色象对照〕
 *  - 东方苍龙（木）→ 石青 [ComponentTokens.stoneBlue]
 *  - 南方朱雀（火）→ 朱砂 [ComponentTokens.textAccent]
 *  - 西方白虎（金）→ 暖金 [ComponentTokens.brandGold]
 *  - 北方玄武（水）→ 墨色 [ComponentTokens.textPrimary]
 *  - 缺考 → 次阶墨 [ComponentTokens.textSecondary]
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
                // 为什么全换 ComponentTokens 静态档：本 enum 的 getter 不在组合期，读 CompositionLocal 会编译红；
                // 槽位一一对应旧档（石青/朱砂/暖金/主墨/次墨），四象语义不变。
                AZURE -> ComponentTokens.stoneBlue
                VERMILION -> ComponentTokens.textAccent
                WHITE -> ComponentTokens.brandGold
                BLACK -> ComponentTokens.textPrimary
                UNKNOWN -> ComponentTokens.textSecondary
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
