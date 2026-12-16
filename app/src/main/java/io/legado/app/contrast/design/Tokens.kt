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

    // ---------- 黑底场景专用色（只用于启动动画 / 绢帛军图，规格显式给定，不参与 12 色体系） ----------
    // 原文-02「0ms·黑底 纯黑 #0A0C14」：启动动画第一帧就是它，不能用 bg-page。
    val SplashBg = Color(0xFF0A0C14)
    // 黑底上墨滴/墨屑的可见色：墨在近黑底上看不见轮廓，按原文-02 的「浓墨」取暖墨雾色 + 金边。
    val SplashInk = Color(0xFFE6DCC6)
    // 设计规格 5.2 绢帛军图：地形底色 #1C1A14、山顶受光 #B8A88A、谷底阴影 #3A4048。
    val TerrainDark = Color(0xFF1C1A14)
    val TerrainPeak = Color(0xFFB8A88A)
    val TerrainValley = Color(0xFF3A4048)
    // 山腰雾（原文-02「半透明白色」）。
    val MistWhite = Color(0x40FFFFFF)
    // 六种可折物料色样（工艺实验屏色卡；出处：旧仓 6 个 ink*Host 的颜料名）。
    val PigmentAlizarin = Color(0xFFC23B2E) // 茜素红
    val PigmentAntimony = Color(0xFFD4A54A) // 锑黄
    val PigmentApricot = Color(0xFFE0A25C)  // 杏黄
    val PigmentAshen = Color(0xFF7A7A72)    // 灰
    val PigmentAsphalt = Color(0xFF1A1410)  // 沥青
    val PigmentAzurite = Color(0xFF3A6B6E)  // 石青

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
    const val DUR_SPLASH_FADE = 600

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
    // 底部胶囊导航高度与为它预留的内容留白（dp）。
    const val NAV_HEIGHT = 64f
    const val NAV_RESERVE = 88f

    // ---------- 性能预算（GL-019，单位 ms；bench 验收用） ----------
    const val BUDGET_PAGE_MS = 16
    const val BUDGET_BUBBLE_COLD_MS = 300
    const val BUDGET_BUBBLE_WARM_MS = 80
    const val BUDGET_START_TO_SHELF_MS = 1800
}