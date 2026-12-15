package io.legado.app.contrast.design

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.graphics.Color

/**
 * 设计 token 单一真源（对应报告 §5.2「常量有单一真源」）。
 * 12 色逐值抄 GL-027；缓动/时长抄 GL-035 与 assets/ui_tokens.txt；排版常量抄 GL-033。
 * 界面层只许引用这里，禁止再写裸 hex / 裸字号 / 裸时长。
 */
object Tokens {

    // ---------- 12 色（GL-027，不可变） ----------
    // rgba 转 Compose Color：alpha × 255 取整 → .45=0x73、.08=0x14、.30=0x4D
    val BgPage = Color(0xFFF7F1E6)
    val BgSurface = Color(0xFFEFE8D8)
    val BgOverlay = Color(0x731A1410)
    val TextPrimary = Color(0xFF1A1410)
    val TextSecondary = Color(0xFF5C4F3A)
    val TextTertiary = Color(0xFF9B9687)
    val TextAccent = Color(0xFFC23B2E)
    val BrandGold = Color(0xFFD4A54A)
    val BrandCopper = Color(0xFF8B6914)
    val ColorLink = Color(0xFFC23B2E)
    val ColorDivider = Color(0x141A1410)
    val ColorGlow = Color(0x4DD4A54A)

    // ---------- 缓动（ui_tokens.txt） ----------
    val EaseCardOut = CubicBezierEasing(0.22f, 0.61f, 0.36f, 1f)
    val EaseBubble = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
    val EasePageTurn = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
    val EaseMask = CubicBezierEasing(0.4f, 0f, 0.6f, 1f)

    // ---------- 时长（毫秒，GL-035 不可变） ----------
    const val DUR_MICRO = 120
    const val DUR_MASK = 200
    const val DUR_CARD = 250
    const val DUR_PAGE = 350
    const val DUR_SPLASH = 2800

    // ---------- 排版（GL-033） ----------
    const val LINE_SPACING_RATIO = 1.8f
    const val COLUMN_SPACING_RATIO = 2.5f
    const val VERTICAL_FONT_SP = 18f
    const val MODERN_FONT_SP = 16f
    const val MODERN_LINE_RATIO = 1.5f

    // ---------- 间距与圆角（dp，集中单源；禁 iOS 式大圆角） ----------
    const val SPACE_PAGE = 20f
    const val SPACE_CARD = 16f
    const val SPACE_S = 8f
    const val RADIUS_CARD = 10f
    const val RADIUS_CHIP = 6f

    // ---------- 性能预算（GL-019，单位 ms；bench 验收用） ----------
    const val BUDGET_PAGE_MS = 16
    const val BUDGET_BUBBLE_COLD_MS = 300
    const val BUDGET_BUBBLE_WARM_MS = 80
    const val BUDGET_START_TO_SHELF_MS = 1800
}