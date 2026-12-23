package io.legado.app.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.contract.ComponentSystemParams

/**
 * 落文组件库 · Compose 侧 token 收口。
 *
 * 只把 [ComponentPalette] 的纯数值转成 Compose 类型；**不包裹 MaterialTheme、不取 Material
 * colorScheme**，所有组件颜色显式从这里传入。字体契约：正文 / 标题走衬线，编号走等宽兜底，
 * 真正的 Noto Serif SC 子集由字体模块落地。
 */
object ComponentTokens {

    // ── 12 色 + 石青辅助色 ──

    val bgPage: Color = Color(ComponentPalette.BG_PAGE)
    val bgSurface: Color = Color(ComponentPalette.BG_SURFACE)
    val bgOverlay: Color = Color(ComponentPalette.BG_OVERLAY)
    val textPrimary: Color = Color(ComponentPalette.TEXT_PRIMARY)
    val textSecondary: Color = Color(ComponentPalette.TEXT_SECONDARY)
    val textTertiary: Color = Color(ComponentPalette.TEXT_TERTIARY)
    val textAccent: Color = Color(ComponentPalette.TEXT_ACCENT)
    val brandGold: Color = Color(ComponentPalette.BRAND_GOLD)
    val brandCopper: Color = Color(ComponentPalette.BRAND_COPPER)
    val colorLink: Color = Color(ComponentPalette.COLOR_LINK)
    val colorDivider: Color = Color(ComponentPalette.COLOR_DIVIDER)
    val colorGlow: Color = Color(ComponentPalette.COLOR_GLOW)
    val stoneBlue: Color = Color(ComponentPalette.STONE_BLUE)

    /** 夜读暗底页纸：转发 derive 夜纸档（与 [bgPage] 成对的暗色分支，供未接 LocalSkin 的组件兜底取色）。 */
    val bgPageDark: Color = Color(ComponentPalette.BG_PAGE_DARK)

    /** 夜读暗底正文浅墨：转发 derive 夜墨档（与 [textPrimary] 成对的暗色分支）。 */
    val textPrimaryDark: Color = Color(ComponentPalette.TEXT_PRIMARY_DARK)

    /** 墨笔宽度预览条淡墨底（rgba(26,20,16,.20)，与旧壳同值）。 */
    val inkPreviewTrack: Color = Color(ComponentPalette.INK_PREVIEW_TRACK)

    // ── R60 对比度变体（转发 ComponentPalette 加深 / 可读档；主品牌色原值不动） ──

    /** R60 可读三级字色：浅底上真实三级文字取用，转发 [ComponentPalette.TEXT_TERTIARY_READABLE]。 */
    val textTertiaryReadable: Color = Color(ComponentPalette.TEXT_TERTIARY_READABLE)

    /** R60 加深金变体：浅底上金色文字 / 金饰取用，转发 [ComponentPalette.BRAND_GOLD_DEEP]。 */
    val brandGoldDeep: Color = Color(ComponentPalette.BRAND_GOLD_DEEP)

    // ── 派生档位增补色（卡片三态阴影 / 骨架灰） ──

    val shadowGoldHover: Color = Color(ComponentPalette.SHADOW_GOLD_HOVER)
    val shadowAccentPressed: Color = Color(ComponentPalette.SHADOW_ACCENT_PRESSED)
    val skeletonShade: Color = Color(ComponentPalette.SKELETON_SHADE)

    // ── 缓动 ──

    val cardEnterEasing: CubicBezierEasing = CubicBezierEasing(
        ComponentPalette.CARD_ENTER_EASING[0],
        ComponentPalette.CARD_ENTER_EASING[1],
        ComponentPalette.CARD_ENTER_EASING[2],
        ComponentPalette.CARD_ENTER_EASING[3],
    )

    val bubbleEasing: CubicBezierEasing = CubicBezierEasing(
        ComponentPalette.BUBBLE_EASING[0],
        ComponentPalette.BUBBLE_EASING[1],
        ComponentPalette.BUBBLE_EASING[2],
        ComponentPalette.BUBBLE_EASING[3],
    )

    val pageTurnEasing: CubicBezierEasing = CubicBezierEasing(
        ComponentPalette.PAGE_TURN_EASING[0],
        ComponentPalette.PAGE_TURN_EASING[1],
        ComponentPalette.PAGE_TURN_EASING[2],
        ComponentPalette.PAGE_TURN_EASING[3],
    )

    val maskEasing: CubicBezierEasing = CubicBezierEasing(
        ComponentPalette.MASK_EASING[0],
        ComponentPalette.MASK_EASING[1],
        ComponentPalette.MASK_EASING[2],
        ComponentPalette.MASK_EASING[3],
    )

    /** Sheet 弹起默认 ease-out（cubic-bezier(0, 0, 0.58, 1)；第三控制点 0.58 对齐 ComponentPalette.SHEET_EASING；旧注释 0.2 为失准值，勿照抄）。 */
    val sheetEasing: CubicBezierEasing = CubicBezierEasing(
        ComponentPalette.SHEET_EASING[0],
        ComponentPalette.SHEET_EASING[1],
        ComponentPalette.SHEET_EASING[2],
        ComponentPalette.SHEET_EASING[3],
    )

    // ── 弹簧规格 ──

    fun <T> bubbleSpring() = spring<T>(
        dampingRatio = ComponentPalette.BUBBLE_SPRING_DAMPING,
        stiffness = ComponentPalette.BUBBLE_SPRING_STIFFNESS,
    )

    fun <T> sheetSpring() = spring<T>(
        dampingRatio = ComponentPalette.SHEET_SPRING_DAMPING,
        stiffness = ComponentPalette.SHEET_SPRING_STIFFNESS,
    )

    fun <T> revealSpring() = spring<T>(
        dampingRatio = ComponentPalette.REVEAL_SPRING_DAMPING,
        stiffness = ComponentPalette.REVEAL_SPRING_STIFFNESS,
    )

    // ── 尺寸 ──

    val cardRadius: Dp = ComponentPalette.CARD_RADIUS_DP.dp
    val buttonRadius: Dp = ComponentPalette.BUTTON_RADIUS_DP.dp
    val bubbleRadius: Dp = ComponentPalette.BUBBLE_RADIUS_DP.dp
    val sheetRadius: Dp = ComponentPalette.SHEET_RADIUS_DP.dp
    val sheetGrabberWidth: Dp = ComponentPalette.SHEET_GRABBER_WIDTH_DP.dp
    val sheetGrabberHeight: Dp = ComponentPalette.SHEET_GRABBER_HEIGHT_DP.dp
    val bubbleGap: Dp = ComponentPalette.BUBBLE_GAP_DP.dp
    val bubbleArrowWidth: Dp = ComponentPalette.BUBBLE_ARROW_WIDTH_DP.dp
    val bubbleArrowHeight: Dp = ComponentPalette.BUBBLE_ARROW_HEIGHT_DP.dp

    /** 注释条高度 40dp（规格 §8 毛玻璃底窄条；组件库无更窄条高度档，保留语义档）。 */
    val annotationBarHeight: Dp = 40.dp

    /** 注本多选小面板最大宽度 168dp（长注本名不顶破屏心；组件库无窄面板宽度档，保留语义档）。 */
    val annotationPanelMaxWidth: Dp = 168.dp

    /** 阅读壳目录列表内嵌高度 240dp（半屏外滚与列表内滚不互抢；组件库无列表高度档，保留语义档）。 */
    val tocListHeight: Dp = 240.dp

    /** 墨触朱砂覆盖：悬浮 8% / 按下 16% */
    fun accentOverlay(pressed: Boolean, hovered: Boolean): Float = when {
        pressed -> ComponentPalette.PRESS_DOWN_ACCENT_ALPHA
        hovered -> ComponentPalette.PRESS_HOVER_ACCENT_ALPHA
        else -> 0f
    }

    /** 禁用态整体透明度 30% */
    val disabledAlpha: Float = ComponentPalette.DISABLED_OPACITY

    /** 弹簧默认刚度常量（暴露给需要 Spring.StiffnessMedium 对照的场景） */
    val springStiffnessMedium: Float = Spring.StiffnessMedium

    // ── 圆角阶梯（数值全来自 [ComponentPalette]） ──
    val pillRadius: Dp = ComponentPalette.PILL_RADIUS_DP.dp
    val thumbRadius: Dp = ComponentPalette.THUMB_RADIUS_DP.dp
    val tagRadius: Dp = ComponentPalette.TAG_RADIUS_DP.dp
    val toastRadius: Dp = ComponentPalette.TOAST_RADIUS_DP.dp
    val chipRadius: Dp = ComponentPalette.CHIP_RADIUS_DP.dp
    val borderWidth: Dp = ComponentPalette.BORDER_WIDTH_DP.dp

    // ── 间距阶梯 ──
    val spaceXs: Dp = ComponentPalette.SPACE_XS_DP.dp
    val spaceSm: Dp = ComponentPalette.SPACE_SM_DP.dp
    val spaceMd: Dp = ComponentPalette.SPACE_MD_DP.dp
    val spaceLg: Dp = ComponentPalette.SPACE_LG_DP.dp
    val spaceXl: Dp = ComponentPalette.SPACE_XL_DP.dp
    val space2Xl: Dp = ComponentPalette.SPACE_2XL_DP.dp

    /**
     * 区块间距 sp_24 = 24dp（裁定 2026-12-13 §二.4）：页眉 ↔ 栅格、栅格 ↔ 底栏等区块之间的版式呼吸。
     * 与卡片域 `CardTokens.cardGap`（12dp 双轴卡间距）语义分离：sp_24 不进卡片间隔，cardGap 不当区块间距，
     * 两值不许互相借用。
     */
    val spaceBlock24: Dp = ComponentPalette.SPACE_2XL_DP.dp

    // ── 间距补档（数值与原内联值逐字一致，观感不变；只收录各屏实用到的中间档） ──
    val space6: Dp = 6.dp
    val space10: Dp = 10.dp
    val space14: Dp = 14.dp
    val space22: Dp = 22.dp
    val space28: Dp = 28.dp

    // ── 字号阶梯（sp；档位值与既有内联取值逐一对齐，替换内联字面量不改观感） ──
    val fontSize10: TextUnit = 10.sp
    val fontSize11: TextUnit = 11.sp
    val fontSize12: TextUnit = 12.sp
    val fontSize12_5: TextUnit = 12.5.sp
    val fontSize13: TextUnit = 13.sp
    val fontSize13_5: TextUnit = 13.5.sp
    val fontSize14: TextUnit = 14.sp
    val fontSize14_5: TextUnit = 14.5.sp
    val fontSize15: TextUnit = 15.sp
    val fontSize16: TextUnit = 16.sp
    val fontSize17: TextUnit = 17.sp
    val fontSize18: TextUnit = 18.sp
    val fontSize22: TextUnit = 22.sp
    val fontSize34: TextUnit = 34.sp

    // ── 行高阶梯（sp；档位值与既有内联取值逐一对齐，替换内联字面量不改观感） ──
    val lineHeight16: TextUnit = 16.sp
    val lineHeight18: TextUnit = 18.sp
    val lineHeight19: TextUnit = 19.sp
    val lineHeight22: TextUnit = 22.sp
    val lineHeight26: TextUnit = 26.sp

    /** 磨砂面板保底 tint 透明度：顶栏 / 底栏 / 铬条四处同值收口（0.72）。 */
    val surfaceTintAlpha: Float = 0.72f

    // ── 字重档位（转发 [ComponentSystemParams]，组件内不再写 FontWeight.* 字面量） ──

    /** 标题字重 SemiBold 600。 */
    val weightTitle: FontWeight = FontWeight(ComponentSystemParams.WEIGHT_TITLE)

    /** 正文字重 Regular 400。 */
    val weightBody: FontWeight = FontWeight(ComponentSystemParams.WEIGHT_BODY)

    /** 注音 / 辅助字重 Light 300。 */
    val weightAnnotation: FontWeight = FontWeight(ComponentSystemParams.WEIGHT_ANNOTATION)

    /** 中等字重 Medium 500（按钮标签 / 分区小标题）。 */
    val weightMedium: FontWeight = FontWeight(ComponentSystemParams.WEIGHT_MEDIUM)

    // ── 行高阶梯（sp；与既有内联行高逐值对齐，纯替换不改观感） ──

    val lineHeight20: TextUnit = 20.sp
    val lineHeight24: TextUnit = 24.sp

    // ── 阴影 / 辉光层级（dp 与色档，转发 [ComponentPalette]；不强制挂 Material elevation） ──

    val elevationLevel0: Dp = ComponentPalette.ELEVATION_LEVEL_0_DP.dp
    val elevationLevel1: Dp = ComponentPalette.ELEVATION_LEVEL_1_DP.dp
    val elevationLevel2: Dp = ComponentPalette.ELEVATION_LEVEL_2_DP.dp
    val elevationLevel3: Dp = ComponentPalette.ELEVATION_LEVEL_3_DP.dp

    val shadowRadiusCard: Dp = ComponentPalette.SHADOW_RADIUS_CARD_DP.dp
    val shadowRadiusRaised: Dp = ComponentPalette.SHADOW_RADIUS_RAISED_DP.dp
    val shadowRadiusOverlay: Dp = ComponentPalette.SHADOW_RADIUS_OVERLAY_DP.dp

    /** 暗底辉光兜底：深色背景投影不可见时替代浮起感的暖金弱辉光。 */
    val glowDarkFallback: Color = Color(ComponentPalette.GLOW_DARK_FALLBACK)

}
