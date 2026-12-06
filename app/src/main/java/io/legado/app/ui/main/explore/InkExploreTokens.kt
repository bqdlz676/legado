package io.legado.app.ui.main.explore

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.legado.app.ui.components.ComponentPalette

/**
 * 落文 · 发现页 token 表（冻结契约 v1，值不可变）
 *
 * 本子域不引 MaterialTheme，不写 Material ripple；颜色只许从这里取。
 *
 * 单源收口（D23）：12 色语义 token、四条缓动曲线、四档共享时长的唯一真值源是
 * io.legado.app.ui.components.ComponentPalette；本对象只做 Compose 类型转换
 * （Long → [Color]、FloatArray → [CubicBezierEasing]、Int → [Long]），
 * 可对齐项不再持有独立字面量副本。发现页布局间距档（页边距 / 槽距 / 通栏内边距）
 * 源端未单列，保留本地副本。
 */
object InkExploreTokens {

    // —— 12 色语义 Token（值不可变） ——

    /** --bg-page 纸白 */
    val BgPage: Color = Color(ComponentPalette.BG_PAGE)

    /** --bg-surface 卡片 / Sheet 微黄 */
    val BgSurface: Color = Color(ComponentPalette.BG_SURFACE)

    /** --bg-overlay 茶玻遮罩 rgba(26,20,16,.45)，0x73 ≈ .451 */
    val BgOverlay: Color = Color(ComponentPalette.BG_OVERLAY)

    /** --text-primary 正文墨色 */
    val TextPrimary: Color = Color(ComponentPalette.TEXT_PRIMARY)

    /** --text-secondary 副文 */
    val TextSecondary: Color = Color(ComponentPalette.TEXT_SECONDARY)

    /** --text-tertiary 辅助 / 占位 */
    val TextTertiary: Color = Color(ComponentPalette.TEXT_TERTIARY)

    /** --text-accent 朱砂 */
    val TextAccent: Color = Color(ComponentPalette.TEXT_ACCENT)

    /** --brand-gold 暖金 */
    val BrandGold: Color = Color(ComponentPalette.BRAND_GOLD)

    /** --brand-copper 古铜 */
    val BrandCopper: Color = Color(ComponentPalette.BRAND_COPPER)

    /** --color-link 链接（同朱砂） */
    val ColorLink: Color = Color(ComponentPalette.COLOR_LINK)

    /** --color-divider 墨色细线 rgba(26,20,16,.08)，0x14 ≈ .078 */
    val ColorDivider: Color = Color(ComponentPalette.COLOR_DIVIDER)

    /** --color-glow 暖金微光 rgba(212,165,74,.3)，0x4D ≈ .302 */
    val ColorGlow: Color = Color(ComponentPalette.COLOR_GLOW)

    // —— 缓动曲线（值不可变，只许这四条） ——

    /** 卡片浮入 cubic-bezier(.22,.61,.36,1) */
    val CardReveal: CubicBezierEasing = CubicBezierEasing(
        ComponentPalette.CARD_ENTER_EASING[0],
        ComponentPalette.CARD_ENTER_EASING[1],
        ComponentPalette.CARD_ENTER_EASING[2],
        ComponentPalette.CARD_ENTER_EASING[3],
    )

    /** 气泡弹入 cubic-bezier(.34,1.56,.64,1)，允许过冲 */
    val BubbleSpring: CubicBezierEasing = CubicBezierEasing(
        ComponentPalette.BUBBLE_EASING[0],
        ComponentPalette.BUBBLE_EASING[1],
        ComponentPalette.BUBBLE_EASING[2],
        ComponentPalette.BUBBLE_EASING[3],
    )

    /** 翻页掀角 cubic-bezier(.4,0,.2,1) */
    val PageTurn: CubicBezierEasing = CubicBezierEasing(
        ComponentPalette.PAGE_TURN_EASING[0],
        ComponentPalette.PAGE_TURN_EASING[1],
        ComponentPalette.PAGE_TURN_EASING[2],
        ComponentPalette.PAGE_TURN_EASING[3],
    )

    /** 遮罩 cubic-bezier(.4,0,.6,1) */
    val Scrim: CubicBezierEasing = CubicBezierEasing(
        ComponentPalette.MASK_EASING[0],
        ComponentPalette.MASK_EASING[1],
        ComponentPalette.MASK_EASING[2],
        ComponentPalette.MASK_EASING[3],
    )

    // —— 时长（毫秒，值不可变） ——

    /** 微交互：泛色、按下回弹 */
    val MicroMs: Long = ComponentPalette.DURATION_MICRO.toLong()

    /** 卡片 / 气泡 */
    val CardMs: Long = ComponentPalette.DURATION_CARD.toLong()

    /** 页面转场 */
    val PageMs: Long = ComponentPalette.DURATION_PAGE.toLong()

    /** 遮罩 */
    val ScrimMs: Long = ComponentPalette.DURATION_MASK.toLong()

    // —— 布局常数（源端未单列间距档，本地保留） ——

    /** 页面左右边距 */
    val PagePadding = 16.dp

    /** 卡片之间的槽距 */
    val CardGap = 10.dp

    /** 通栏卡片内边距 */
    val BannerPadding = 14.dp
}
