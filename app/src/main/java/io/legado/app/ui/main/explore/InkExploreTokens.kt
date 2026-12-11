package io.legado.app.ui.main.explore

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.graphics.Color
import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.EasternTokens
import androidx.compose.ui.unit.dp

/**
 * 落文 · 发现页 token 表（冻结契约 v1，值不可变）
 *
 * 12 色语义色 + 四条缓动 + 四档时长，全部与《落文-设计系统-契约.md》一一对应。
 * 本子域不引 MaterialTheme，不写 Material ripple；颜色只许从这里取。
 *
 * X51 收口：契约四色（纸 / 墨 / 金 / 次阶）转发到 [EasternTokens]，真值源为 core/compute 卡片契约；
 * 朱砂 / 古铜 / 链接为契约外辅助色，暂留 [ComponentPalette] 旧值。曲线 / 时长目录保留备查，页内转场已走 spring。
 */
object InkExploreTokens {

    // —— 语义 Token（契约四色收口 EasternTokens；朱砂 / 古铜为契约外辅助色，暂留旧值） ——

    /** 绢帛底（契约 COLOR_PAPER）。 */
    val BgPage = EasternTokens.paper

    /** 卡片纸面（契约绢帛底同色，卡片不另造面色）。 */
    val BgSurface = EasternTokens.paper

    /** 茶玻遮罩（契约墨 45%）。 */
    val BgOverlay = EasternTokens.scrim

    /** 正文墨色（契约 COLOR_INK）。 */
    val TextPrimary = EasternTokens.ink

    /** 次阶墨（契约 COLOR_MUTED）。 */
    val TextSecondary = EasternTokens.muted

    /** 辅助 / 占位（契约次阶柔墨）。 */
    val TextTertiary = EasternTokens.mutedSoft

    /** --text-accent 朱砂：契约外辅助强调色，旧值暂留。 */
    val TextAccent = Color(ComponentPalette.TEXT_ACCENT)

    /** 暖金（契约 COLOR_GOLD）。 */
    val BrandGold = EasternTokens.gold

    /** --brand-copper 古铜：契约外辅助色，旧值暂留。 */
    val BrandCopper = Color(ComponentPalette.BRAND_COPPER)

    /** --color-link 链接（同朱砂）：契约外辅助色，旧值暂留。 */
    val ColorLink = Color(ComponentPalette.COLOR_LINK)

    /** 细分隔线（契约墨 8%）。 */
    val ColorDivider = EasternTokens.inkDivider

    /** 暖金微光（契约金 16%）。 */
    val ColorGlow = EasternTokens.goldGlow

    // —— 缓动曲线（值不可变，只许这四条） ——

    /** 卡片浮入 cubic-bezier(.22,.61,.36,1) */
    val CardReveal = CubicBezierEasing(0.22f, 0.61f, 0.36f, 1f)

    /** 气泡弹入 cubic-bezier(.34,1.56,.64,1)，允许过冲 */
    val BubbleSpring = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

    /** 翻页掀角 cubic-bezier(.4,0,.2,1) */
    val PageTurn = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

    /** 遮罩 cubic-bezier(.4,0,.6,1) */
    val Scrim = CubicBezierEasing(0.4f, 0f, 0.6f, 1f)

    // —— 时长（毫秒，值不可变） ——

    /** 微交互：泛色、按下回弹 */
    const val MicroMs = 120L

    /** 卡片 / 气泡 */
    const val CardMs = 250L

    /** 页面转场 */
    const val PageMs = 350L

    /** 遮罩 */
    const val ScrimMs = 200L

    // —— 布局常数 ——

    /** 页面左右边距 */
    val PagePadding = 16.dp

    /** 卡片之间的槽距 */
    val CardGap = 10.dp

    /** 通栏卡片内边距 */
    val BannerPadding = 14.dp
}
