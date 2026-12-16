package io.legado.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.legado.app.core.compute.card.CardCommandBuilder

/**
 * 东方美学视觉体系统一 token（X51）。
 *
 * 色值真值源收口到 core/compute 卡片契约 [CardCommandBuilder]：绢帛底 / 墨 / 暖金 / 次阶四色，
 * 发现页、书籍详情页、设置页三屏只许从这里取色，屏内不再各自写裸色值；派生层次（描边 /
 * 微光 / 遮罩 / 柔墨）的透明度也只在本件派生，屏内不裸写 alpha 色。
 *
 * 动效：三屏页内转场（进入详情 / 开面板 / 切分组）一律 spring 物理驱动，阻尼与刚度在本件立档可调，
 * 不使用固定时长补间（tween）。
 */
object EasternTokens {

    // ── 契约四色（0xAARRGGBB 直取 [CardCommandBuilder]，屏内不抄裸值） ──

    /** 绢帛底（契约 COLOR_PAPER #F7F1E3）。 */
    val paper: Color = Color(CardCommandBuilder.COLOR_PAPER)

    /** 正文墨色（契约 COLOR_INK #2B2620）。 */
    val ink: Color = Color(CardCommandBuilder.COLOR_INK)

    /** 暖金（契约 COLOR_GOLD #B8893B）。 */
    val gold: Color = Color(CardCommandBuilder.COLOR_GOLD)

    /** 次阶墨（契约 COLOR_MUTED #6E6355）。 */
    val muted: Color = Color(CardCommandBuilder.COLOR_MUTED)

    // ── 派生层次（透明度唯一派生点；屏内只引用，不另算 alpha） ──

    /** 柔墨：正文墨 72%，用于次级正文。 */
    val inkSoft: Color = ink.copy(alpha = 0.72f)

    /** 柔次阶：次阶墨 82%，用于占位 / 辅助说明。 */
    val mutedSoft: Color = muted.copy(alpha = 0.82f)

    /** 暖金描边：金 45%，浮层 / 卡片 1dp 金边统一口径。 */
    val goldStroke: Color = gold.copy(alpha = 0.45f)

    /** 暖金微光：金 16%，悬浮态辉光底。 */
    val goldGlow: Color = gold.copy(alpha = 0.16f)

    /** 绢帛磨砂底：纸 72%，毛玻璃面板半透底色（模糊层之外的保底 tint）。 */
    val paperFrost: Color = paper.copy(alpha = 0.72f)

    /** 茶玻遮罩：墨 45%，浮层背后压暗。 */
    val scrim: Color = ink.copy(alpha = 0.45f)

    /** 细分隔线：墨 8%，卡片 / 行内细线统一口径。 */
    val inkDivider: Color = ink.copy(alpha = 0.08f)

    /** 朱砂强调（契约外功能色：按压浸染 / 危险标题；转发旧调色板，屏内不直连 ComponentPalette）。 */
    val accent: Color = Color(ComponentPalette.TEXT_ACCENT)

    /** 石青（辅助功能色，非 12 色主 token：勾选标记 / 提示态、书签、缓存、导入与卡片域等多场景共用；转发旧调色板）。 */
    val stone: Color = Color(ComponentPalette.STONE_BLUE)

    /** 加深金变体（R60）：浅绢帛底上金饰 / 金色前景取用；转发 [ComponentPalette.BRAND_GOLD_DEEP]，契约金 [gold] 原值不动。 */
    val goldDeep: Color = Color(ComponentPalette.BRAND_GOLD_DEEP)

    // ── spring 物理档位（阻尼 / 刚度可调；无固定时长） ──

    /** 面板升起 / 进入详情：中阻尼，轻微回弹。 */
    const val PANEL_DAMPING: Float = 0.72f
    const val PANEL_STIFFNESS: Float = 320f

    /** 浮层 / 对话框弹出：偏软，回弹可见。 */
    const val DIALOG_DAMPING: Float = 0.60f
    const val DIALOG_STIFFNESS: Float = 300f

    /** 分组 / 标签切换：稳落，少过冲。 */
    const val REVEAL_DAMPING: Float = 0.80f
    const val REVEAL_STIFFNESS: Float = Spring.StiffnessMediumLow

    /** 面板升起弹簧（进入详情、半屏面板）。 */
    fun <T> panelSpring() = spring<T>(
        dampingRatio = PANEL_DAMPING,
        stiffness = PANEL_STIFFNESS,
    )

    /** 对话框 / 浮层弹出弹簧。 */
    fun <T> dialogSpring() = spring<T>(
        dampingRatio = DIALOG_DAMPING,
        stiffness = DIALOG_STIFFNESS,
    )

    /** 分组切换 / 错峰浮入弹簧。 */
    fun <T> revealSpring() = spring<T>(
        dampingRatio = REVEAL_DAMPING,
        stiffness = REVEAL_STIFFNESS,
    )

    /** 三屏毛玻璃统一模糊半径（一档；变体不得另传私有半径）。 */
    val FROST_BLUR_RADIUS_DP: Dp = 12.dp
}
