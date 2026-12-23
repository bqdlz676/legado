package io.legado.app.ui.main.explore

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.legado.app.ui.components.ComponentTokens

/**
 * 落文 · 发现页 token 表（冻结契约 v1，值不可变）
 *
 * 12 色语义色 + 四条缓动 + 四档时长，全部与《落文-设计系统-契约.md》一一对应。
 * 本子域不引 MaterialTheme，不写 Material ripple；颜色只许从这里取。
 *
 * D23 单源收口：12 色语义色转发 [ComponentTokens]（真值源为 components 层 ComponentPalette
 * Long → Compose Color 的唯一转换点），本对象只做域内命名转发，不另持裸色值副本。
 * 曲线 / 时长目录保留备查，页内转场已走 spring。
 */
object InkExploreTokens {

    // —— 语义 Token（转发 ComponentTokens 静态 Compose token，色值单源不另造） ——

    /** 绢帛底（契约 COLOR_PAPER）。 */
    // 旧 EasternTokens.paper 收口到 ComponentTokens.bgPage，取静态纸底色槽。
    val BgPage: Color = ComponentTokens.bgPage

    /** 卡片纸面（卡片不另造面色）。 */
    // 旧 EasternTokens.paper 收口到 ComponentTokens.bgSurface，取静态卡面色槽。
    val BgSurface: Color = ComponentTokens.bgSurface

    /** 茶玻遮罩（契约墨 45%）。 */
    // 旧 EasternTokens.scrim 收口到 ComponentTokens.bgOverlay，取静态遮罩色槽。
    val BgOverlay: Color = ComponentTokens.bgOverlay

    /** 正文墨色（契约 COLOR_INK）。 */
    // 旧 EasternTokens.ink 收口到 ComponentTokens.textPrimary，取静态主文字色槽。
    val TextPrimary: Color = ComponentTokens.textPrimary

    /** 次阶墨（契约 COLOR_MUTED）。 */
    // 旧 EasternTokens.muted 收口到 ComponentTokens.textSecondary，取静态次阶文字色槽。
    val TextSecondary: Color = ComponentTokens.textSecondary

    /** 辅助 / 占位（契约次阶柔墨）。 */
    // 旧 EasternTokens.mutedSoft 收口到 ComponentTokens.textTertiary，取静态三级文字色槽。
    val TextTertiary: Color = ComponentTokens.textTertiary

    /** --text-accent 朱砂：辅助强调色。 */
    // 旧 Color(ComponentPalette.TEXT_ACCENT) 收口到 ComponentTokens.textAccent，仍走静态单源。
    val TextAccent: Color = ComponentTokens.textAccent

    /** 暖金（契约 COLOR_GOLD）。 */
    // 旧 EasternTokens.gold 收口到 ComponentTokens.brandGold，取静态品牌金色槽。
    val BrandGold: Color = ComponentTokens.brandGold

    /** --brand-copper 古铜：辅助色。 */
    // 旧 Color(ComponentPalette.BRAND_COPPER) 收口到 ComponentTokens.brandCopper，仍走静态单源。
    val BrandCopper: Color = ComponentTokens.brandCopper

    /** --color-link 链接（同朱砂）：辅助色。 */
    // 旧 Color(ComponentPalette.COLOR_LINK) 收口到 ComponentTokens.colorLink，仍走静态单源。
    val ColorLink: Color = ComponentTokens.colorLink

    /** 细分隔线（契约墨 8%）。 */
    // 旧 EasternTokens.inkDivider 收口到 ComponentTokens.colorDivider，取静态分隔线色槽。
    val ColorDivider: Color = ComponentTokens.colorDivider

    /** 暖金微光（契约金 16%）。 */
    // 旧 EasternTokens.goldGlow 收口到 ComponentTokens.colorGlow，取静态辉光色槽。
    val ColorGlow: Color = ComponentTokens.colorGlow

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
