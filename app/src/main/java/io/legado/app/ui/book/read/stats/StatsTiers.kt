package io.legado.app.ui.book.read.stats

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import io.legado.app.ui.book.read.ink.InkTokens

/**
 * 阅读时长分档与文案口径（柱图 / 热力共用，单一取值出处）。
 *
 * 分档依据（按当日有效阅读时长毫秒，挂机剔除后的净时长）：
 * - 0 档：当日 0 ms，无留痕；落绢帛底 [InkTokens.BG_SURFACE]，不暖金。
 * - 1 档：0 < ms ≤ 15 分钟，浅读；金 25% 插值。
 * - 2 档：15 < ms ≤ 45 分钟，常读；金 45% 插值。
 * - 3 档：45 < ms ≤ 90 分钟，深读；金 68% 插值。
 * - 4 档：> 90 分钟，久读；满暖金 [InkTokens.BRAND_GOLD]。
 *
 * 色值只从冻结 token 派生，不另立裸色；阈值集中本件，不散落到图表 Composable。
 */
object StatsTiers {

    /** 1 档上限：15 分钟（毫秒）。 */
    const val TIER_1_MS: Long = 15L * 60_000

    /** 2 档上限：45 分钟（毫秒）。 */
    const val TIER_2_MS: Long = 45L * 60_000

    /** 3 档上限：90 分钟（毫秒）。 */
    const val TIER_3_MS: Long = 90L * 60_000

    /** 当日时长落档：0..4；负数与 0 同落 0 档。 */
    fun tierOf(ms: Long): Int = when {
        ms <= 0L -> 0
        ms <= TIER_1_MS -> 1
        ms <= TIER_2_MS -> 2
        ms <= TIER_3_MS -> 3
        else -> 4
    }

    /** 分档配色：0 档绢帛底，1..3 档绢帛 → 暖金按档插值，4 档满暖金。 */
    fun colorFor(ms: Long): Color = when (tierOf(ms)) {
        0 -> InkTokens.BG_SURFACE
        1 -> lerp(InkTokens.BG_SURFACE, InkTokens.BRAND_GOLD, 0.25f)
        2 -> lerp(InkTokens.BG_SURFACE, InkTokens.BRAND_GOLD, 0.45f)
        3 -> lerp(InkTokens.BG_SURFACE, InkTokens.BRAND_GOLD, 0.68f)
        else -> InkTokens.BRAND_GOLD
    }

    /** 时长可读文案：不足 1 分钟给「不到 1 分钟」；0 落「0 分钟」；整点不出余数。 */
    fun formatDuration(ms: Long): String {
        if (ms <= 0L) return "0 分钟"
        val totalMinutes = ms / 60_000L
        if (totalMinutes < 1L) return "不到 1 分钟"
        val hours = totalMinutes / 60L
        val rest = totalMinutes % 60L
        return when {
            hours <= 0L -> "$totalMinutes 分钟"
            rest == 0L -> "$hours 小时"
            else -> "$hours 小时 ${rest} 分"
        }
    }

    /** 字数可读文案：万级折「X.X 万」，不足万出具体字数；0 落「0 字」。 */
    fun formatChars(chars: Int): String {
        if (chars <= 0) return "0 字"
        if (chars >= 10_000) {
            val wan = chars / 10_000.0
            return String.format("%.1f 万字", wan)
        }
        return "$chars 字"
    }
}
